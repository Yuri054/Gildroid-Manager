package com.floe.app.data

import android.content.Context
import android.util.Base64
import com.floe.app.FloeApp
import com.floe.app.api.Server
import com.floe.app.api.ServerLinks
import com.floe.app.api.Show
import com.floe.app.api.Song
import com.floe.app.api.Subsonic
import com.floe.app.api.Book
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Keeps what Floe has no place for on the server the same on all your devices: pins and your
 * custom order, hidden albums, imported themes, likes kept on the phone, playlist folders, songs
 * hidden in playlists, podcasts and audiobooks and where you are in them ([SyncDoc]), and your
 * listening history.
 *
 * It's kept on your own server as the note of a bookmark. Bookmarks are each person's own, are
 * only sent when asked for (a playlist's note comes with every list of playlists), and Floe
 * doesn't otherwise use them. The two bookmarks sit at the start of a song each.
 *
 * Ids from your other servers carry a key that's this phone's own ([ServerLinks]); on the server
 * they carry a hash of that server's address and your name there instead, and what belongs to a
 * server this phone doesn't have waits until it does.
 *
 * The same file in Floe and Floe Monochrome, so they can sync with each other.
 */
class Sync(private val app: FloeApp) {
    data class Status(val running: Boolean = false, val at: Long = 0, val problem: String? = null)

    private val _status = MutableStateFlow(Status(at = app.getSharedPreferences("sync", Context.MODE_PRIVATE).getLong("at", 0)))
    val status: StateFlow<Status> = _status.asStateFlow()

    private val gate = Mutex()

    /** Syncs unless it did in the last [maxAgeMs]. */
    fun start(maxAgeMs: Long = 0) {
        if (!app.settings.sync.value || app.settings.server.value == null) return
        if (System.currentTimeMillis() - _status.value.at < maxAgeMs || _status.value.running) return
        app.scope.launch { now() }
    }

    suspend fun now() = gate.withLock {
        val server = app.settings.server.value ?: return@withLock
        _status.value = _status.value.copy(running = true, problem = null)
        try {
            sync(server)
            val at = System.currentTimeMillis()
            app.getSharedPreferences("sync", Context.MODE_PRIVATE).edit().putLong("at", at).apply()
            _status.value = Status(at = at)
        } catch (e: CancellationException) {
            _status.value = _status.value.copy(running = false)
            throw e
        } catch (e: Exception) {
            _status.value = _status.value.copy(running = false, problem = e.message ?: "Couldn't sync.")
        }
    }

    private suspend fun sync(server: Server) = withContext(Dispatchers.IO) {
        val api = Subsonic(server)
        val marks = api.call("getBookmarks").optJSONObject("bookmarks")?.optJSONArray("bookmark")
            .let { a -> (0 until (a?.length() ?: 0)).mapNotNull { a?.optJSONObject(it) } }
            .mapNotNull { m -> m.optJSONObject("entry")?.optString("id")?.ifEmpty { null }?.let { it to m.optString("comment") } }

        // The things: what's there, what's here, and both together.
        val theirs = marks.filter { it.second.startsWith(THINGS) }.map { SyncDoc.from(unpack(it.second, THINGS)) }
        val file = File(app.filesDir, "sync/${hash(server)}.json")
        val kept = runCatching { JSONObject(file.readText()) }.getOrNull()
        val ours = kept?.let { SyncDoc.from(it.getString("doc")) } ?: SyncDoc()
        val seen = kept?.optJSONObject("seen")?.let { s -> s.keys().asSequence().associateWith { s.getString(it) } }.orEmpty()
        // On the main thread, all in one go, so nothing changes between looking and changing.
        val (doc, after) = withContext(Dispatchers.Main.immediate) {
            val time = System.currentTimeMillis()
            val here = snapshot()
            // An episode that's only too old to be among the latest here hasn't been taken away.
            val had = seen.filterKeys { it in here || !it.startsWith("episode/") }
            val mine = ours.changedBy(here, had, time, first = kept == null)
            val both = theirs.fold(mine) { a, b -> a.with(b) }.tidied(time)
                .let { if (kept == null) it.joined(theirs, here, LISTS, time) else it }
            apply(both.entries.filter { (k, e) -> mine.entries[k] != e || (e.value != null && k !in here) })
            both to snapshot()
        }
        if (theirs.size != 1 || theirs[0].entries != doc.entries) put(api, THINGS, doc.toJson(), marks)
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(JSONObject().put("doc", doc.toJson()).put("seen", JSONObject(after.mapValues { it.value.value })).toString())
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }

        if (app.settings.syncHistory.value && app.settings.keepStats.value) history(api, marks)
    }

    /** Your listening history: every device's listens of the last [HISTORY_DAYS] days, joined. */
    private suspend fun history(api: Subsonic, marks: List<Pair<String, String>>) {
        val theirs = marks.filter { it.second.startsWith(HISTORY) }.map { JSONObject(unpack(it.second, HISTORY)) }
        val cleared = theirs.maxOfOrNull { it.optLong("cleared") } ?: 0L
        // Cleared on another device since it was cleared here: clear here too.
        if (cleared > app.plays.clearedAt) app.plays.clearBefore(cleared)
        val since = maxOf(app.plays.clearedAt, System.currentTimeMillis() - HISTORY_DAYS * 24 * 60 * 60_000L)
        val there = theirs.flatMap { PlayBackup.read(it.getJSONObject("history").toString()) }.filter { it.startedAt >= since }
        val here = app.plays.since(since)
        val have = here.associate { (it.songId to it.startedAt) to it.listenedMs }
        val fresh = there.mapNotNull { p -> p.withIds(::local) }.filter { (have[it.songId to it.startedAt] ?: -1L) < it.listenedMs }
        if (fresh.isNotEmpty()) app.plays.merge(fresh)
        val all = LinkedHashMap<Pair<String, Long>, Play>()
        (there + here.mapNotNull { p -> p.withIds(::shared) }).forEach { p ->
            val k = p.songId to p.startedAt
            if ((all[k]?.listenedMs ?: -1L) < p.listenedMs) all[k] = p
        }
        val before = there.associate { (it.songId to it.startedAt) to it.listenedMs }
        if (theirs.size == 1 && cleared >= app.plays.clearedAt && all.size == before.size && all.all { before[it.key] == it.value.listenedMs }) return
        val body = JSONObject().put("cleared", app.plays.clearedAt)
            .put("history", JSONObject(PlayBackup.write(all.values.sortedBy { it.startedAt })))
        put(api, HISTORY, body.toString(), marks)
    }

    private fun Play.withIds(to: (String) -> String?): Play? {
        return copy(
            songId = to(songId) ?: return null,
            artistId = artistId?.let(to), albumId = albumId?.let(to), coverArt = coverArt?.let(to),
        )
    }

    // The bookmarks.

    private suspend fun put(api: Subsonic, kind: String, text: String, marks: List<Pair<String, String>>) {
        val old = marks.filter { it.second.startsWith(kind) }.map { it.first }.sorted()
        // The same song every time once there is one; else one with no bookmark of yours.
        val taken = marks.mapTo(HashSet()) { it.first }
        val song = old.firstOrNull() ?: free(api, taken)
        api.post("createBookmark", listOf("id" to song, "position" to 0, "comment" to kind + pack(text)))
        // Two devices that began at once made one each: their contents are in this one now.
        old.drop(1).forEach { id -> runCatching { api.call("deleteBookmark", "id" to id) } }
        written += song
    }

    /** Songs given a bookmark in this run, so the second doesn't take the first's. */
    private val written = HashSet<String>()

    private suspend fun free(api: Subsonic, taken: Set<String>): String {
        val songs = runCatching { api.searchSongs("", count = 100) }.getOrDefault(emptyList()).ifEmpty { api.randomSongs(100) }
        return songs.firstOrNull { it.id !in taken && it.id !in written }?.id ?: error("Your server has no song to keep the synced data with.")
    }

    /** Takes what's synced off the server; every device keeps what it has. */
    suspend fun removeFromServer() = gate.withLock {
        val api = Subsonic(app.settings.server.value ?: return@withLock)
        val marks = api.call("getBookmarks").optJSONObject("bookmarks")?.optJSONArray("bookmark")
        for (i in 0 until (marks?.length() ?: 0)) {
            val m = marks?.optJSONObject(i) ?: continue
            val note = m.optString("comment")
            if (note.startsWith(THINGS) || note.startsWith(HISTORY)) m.optJSONObject("entry")?.optString("id")?.let { api.call("deleteBookmark", "id" to it) }
        }
        written.clear()
    }

    private fun pack(text: String): String {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray()) }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun unpack(note: String, kind: String): String =
        GZIPInputStream(Base64.decode(note.removePrefix(kind), Base64.DEFAULT).inputStream()).use { it.readBytes().toString(Charsets.UTF_8) }

    // Ids, as every device can read them.

    private fun hash(s: Server) = Server.md5(s.url.trimEnd('/').lowercase() + "\n" + s.user.lowercase()).take(12)

    /** [id] as it's written on the server; null for a server that's gone. */
    private fun shared(id: String): String? {
        val key = ServerLinks.keyOf(id).ifEmpty { return id }
        val server = ServerLinks.others[key] ?: return null
        return "@" + hash(server) + ServerLinks.SEP + ServerLinks.raw(id)
    }

    /** [id] from the server as this phone knows it; null when it's of a server this phone doesn't have. */
    private fun local(id: String): String? {
        if (!id.startsWith("@") || ServerLinks.SEP !in id) return id
        val h = id.substring(1).substringBefore(ServerLinks.SEP)
        val key = ServerLinks.others.entries.firstOrNull { hash(it.value) == h }?.key ?: return null
        return ServerLinks.tag(key, id.substringAfter(ServerLinks.SEP))
    }

    /** A library key ("al-<id>") with its id turned by [to]. */
    private fun libraryKey(key: String, to: (String) -> String?): String? {
        val kind = listOf("p-", "al-", "ar-").firstOrNull { key.startsWith(it) } ?: return key
        return to(key.removePrefix(kind))?.let { kind + it }
    }

    /** A song, album or artist as kept in JSON, its ids turned by [to]; null when its own can't be. */
    private fun thing(o: JSONObject, to: (String) -> String?): JSONObject? {
        val out = JSONObject(o.toString())
        out.put("id", to(o.optString("id")) ?: return null)
        for (k in listOf("artistId", "albumId", "coverArt", "parent")) {
            if (o.has(k)) to(o.optString(k)).let { if (it != null) out.put(k, it) else out.remove(k) }
        }
        return out
    }

    // What's on this phone, and putting changes to it.

    private fun list(items: List<String>, to: (String) -> String?) = JSONArray(items.mapNotNull { libraryKey(it, to) }).toString()
    private fun unlist(s: String) = JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } }

    private fun snapshot(): Map<String, SyncDoc.Item> {
        val out = LinkedHashMap<String, SyncDoc.Item>()
        fun add(key: String, value: String, at: Long? = null) { out[key] = SyncDoc.Item(value, at) }
        app.library.pins.value.takeIf { it.isNotEmpty() }?.let { add("pins", list(it, ::shared)) }
        app.library.order.value.takeIf { it.isNotEmpty() }?.let { add("order", list(it, ::shared)) }
        app.library.hidden.value.values.forEach { a ->
            val id = shared(a.id) ?: return@forEach
            add("hidden/$id", JSONObject().put("name", a.name).put("artist", a.artist).put("cover", a.coverArt?.let(::shared).orEmpty()).toString())
        }
        app.themes.imported.value.forEach { add("theme/${it.id}", com.floe.app.data.ThemeStore.text(it)) }
        for (kind in app.localLikes.kinds) for ((id, like) in app.localLikes.entries(kind)) {
            val key = shared(id) ?: continue
            val o = JSONObject().put("on", like.optBoolean("on"))
            like.optJSONObject(kind)?.let { thing(it, ::shared) }?.let { o.put(kind, it) }
            add("like/$kind/$key", o.toString(), like.optLong("at").takeIf { it > 0 })
        }
        app.folders.state.value.let { s ->
            s.folders.forEach { f -> add("folder/${f.id}", JSONObject().put("name", f.name).put("parent", f.parent.orEmpty()).put("at", f.at).toString()) }
            s.placed.forEach { (p, f) -> shared(p)?.let { add("placed/$it", f) } }
        }
        app.playlistPrefs.hidden.value.forEach { (p, songs) ->
            val list = shared(p) ?: return@forEach
            songs.forEach { s -> shared(s)?.let { add("hiddenin/$list/$it", "yes") } }
        }
        app.playlistPrefs.untasted.value.forEach { p -> shared(p)?.let { add("untasted/$it", "yes") } }
        app.podcasts.followed.value.forEach { f ->
            // Without what the feed says of it, which changes by itself and each device reads anew.
            val s = f.show
            add("show/${s.id}", JSONObject().put("feed", s.feed).put("title", s.title).put("author", s.author).put("artwork", s.artwork.orEmpty()).toString())
        }
        app.podcasts.progress.value.values.take(MOST_EPISODES).forEach { p ->
            add(
                "episode/${p.song.id}",
                JSONObject().put("song", p.song.toJson()).put("ms", p.positionMs).put("length", p.durationMs).put("played", p.played).toString(),
                p.at,
            )
        }
        app.books.places.value.forEach { p ->
            add(
                "book/${p.bookId}",
                JSONObject().put("title", p.title).put("author", p.author).put("chapter", p.chapter).put("song", p.songId)
                    .put("ms", p.positionMs).put("finished", p.finished).toString(),
                p.at,
            )
        }
        app.savedBooks.books.value.forEach { s ->
            add("saved/${s.book.id}", JSONObject().put("title", s.book.title).put("author", s.book.author).put("runtime", s.book.runtime).toString(), s.at)
        }
        return out
    }

    /** Puts [changes] from other devices on this phone. One this phone can't use is left for later. */
    private fun apply(changes: Map<String, SyncDoc.Entry>) {
        if (changes.isEmpty()) return
        /** The changes under "[kind]/", by the rest of their name. */
        fun of(kind: String) = changes.filterKeys { it.startsWith("$kind/") }.mapKeys { it.key.substringAfter('/') }
        fun SyncDoc.Entry.json() = value?.let { runCatching { JSONObject(it) }.getOrNull() }

        changes["pins"]?.let { app.library.setPins(unlist(it.value ?: "[]").mapNotNull { k -> libraryKey(k, ::local) }) }
        changes["order"]?.let { app.library.setOrder(unlist(it.value ?: "[]").mapNotNull { k -> libraryKey(k, ::local) }) }

        of("hidden").takeIf { it.isNotEmpty() }?.let { c ->
            val hidden = LinkedHashMap(app.library.hidden.value)
            for ((k, e) in c) {
                val id = local(k) ?: continue
                val o = e.json()
                if (o == null) hidden.remove(id)
                else hidden[id] = LibraryOrder.HiddenAlbum(id, o.optString("name"), o.optString("artist"), o.optString("cover").ifEmpty { null }?.let(::local))
            }
            app.library.setHidden(hidden)
        }
        for ((id, e) in of("theme")) runCatching { if (e.value == null) app.themes.delete(id) else app.themes.add(e.value) }
        for ((k, e) in of("like")) {
            val kind = k.substringBefore('/')
            if (kind !in app.localLikes.kinds) continue
            val id = local(k.substringAfter('/')) ?: continue
            val o = e.json()
            app.localLikes.put(kind, id, o?.let {
                JSONObject().put("on", it.optBoolean("on")).put("at", e.at).apply { it.optJSONObject(kind)?.let { t -> thing(t, ::local) }?.let { t -> put(kind, t) } }
            })
        }

        if (of("like").isNotEmpty()) app.likesChanged()

        val folders = of("folder")
        val placed = of("placed")
        if (folders.isNotEmpty() || placed.isNotEmpty()) {
            val s = app.folders.state.value
            val list = LinkedHashMap(s.folders.associateBy { it.id })
            for ((id, e) in folders) {
                val o = e.json()
                if (o == null) list.remove(id)
                else list[id] = PlaylistFolders.Folder(id, o.optString("name"), o.optString("parent").ifEmpty { null }, o.optLong("at"))
            }
            val where = LinkedHashMap(s.placed)
            for ((p, e) in placed) local(p)?.let { if (e.value == null) where.remove(it) else where[it] = e.value }
            app.folders.replace(PlaylistFolders.State(list.values.toList(), where))
        }
        for ((k, e) in of("hiddenin")) {
            val p = local(k.substringBefore('/')) ?: continue
            val song = local(k.substringAfter('/')) ?: continue
            app.playlistPrefs.setHidden(p, song, e.value != null)
        }
        for ((k, e) in of("untasted")) local(k)?.let { app.playlistPrefs.setUntasted(it, e.value != null) }

        of("show").takeIf { it.isNotEmpty() }?.let { c ->
            app.podcasts.setFollowed(c.mapValues { (id, e) ->
                e.json()?.let { o ->
                    val known = app.podcasts.show(id)
                    PodcastStore.Followed(
                        Show(id, o.optString("feed"), o.optString("title"), o.optString("author"), o.optString("artwork").ifEmpty { null }, known?.description.orEmpty()),
                        if (e.at > SyncDoc.OLD) e.at else System.currentTimeMillis(),
                    )
                }
            })
        }
        of("episode").takeIf { it.isNotEmpty() }?.let { c ->
            app.podcasts.setProgress(c.mapValues { (_, e) ->
                e.json()?.let { o ->
                    o.optJSONObject("song")?.let { s ->
                        PodcastStore.Progress(Song.from(s), o.optLong("ms"), o.optLong("length"), o.optBoolean("played"), e.at)
                    }
                }
            })
        }
        of("book").takeIf { it.isNotEmpty() }?.let { c ->
            app.books.set(c.mapValues { (id, e) ->
                e.json()?.let { o ->
                    BookProgress.Place(
                        id, o.optString("title"), o.optString("author"), o.optInt("chapter"), o.optString("song"), o.optLong("ms"), e.at, o.optBoolean("finished"),
                    )
                }
            })
        }
        of("saved").takeIf { it.isNotEmpty() }?.let { c ->
            app.savedBooks.set(c.mapValues { (id, e) ->
                e.json()?.let { o -> SavedBooks.Saved(Book(id, o.optString("title"), o.optString("author"), o.optString("runtime")), e.at) }
            })
        }
    }

    private companion object {
        const val THINGS = "floe-sync:1:"
        const val HISTORY = "floe-history:1:"
        /** Things that are whole lists: a device joining adds its own to them. */
        val LISTS = listOf("pins", "order")
        const val HISTORY_DAYS = 400L
        const val MOST_EPISODES = 300
    }
}
