package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.AlbumList
import com.floe.app.api.FloeGenres
import com.floe.app.api.Gemini
import com.floe.app.api.MusicBrainz
import com.floe.app.api.PlayCounts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Sets Floe's genres for your albums: what Last.fm (with your key) and Deezer say each album is,
 * put by Gemini onto one fixed list of genres, so one genre is always spelt one way. Where neither
 * knows the album, Gemini may name one itself, marked as a guess. Only artists' and albums' names
 * leave the phone. Everything is kept in [FloeGenres], never on the server.
 */
class GenreTagger(private val app: FloeApp) {
    class Progress(val step: String, val done: Int, val total: Int)

    private val _progress = MutableStateFlow<Progress?>(null)
    /** What's happening while it runs; null when it isn't. */
    val progress: StateFlow<Progress?> = _progress
    private var job: Job? = null

    fun stop() { job?.cancel(); job = null; _progress.value = null }

    /** Looks at the albums Floe hasn't yet (all of them with [again]). */
    fun start(again: Boolean = false) {
        if (job?.isActive == true) return
        job = app.scope.launch {
            try {
                val tagged = run(again)
                app.say(if (tagged == 0) "No new albums to give genres" else "Floe genres set for ${tagged} album${if (tagged == 1) "" else "s"}")
            } catch (e: kotlinx.coroutines.CancellationException) {
                app.say("Stopped. The genres set so far are kept")
                throw e
            } catch (e: Exception) {
                app.say(e.message ?: "Couldn't set genres.")
            } finally {
                _progress.value = null
            }
        }
    }

    private suspend fun run(again: Boolean): Int {
        val api = app.api ?: error("Not signed in.")
        val key = app.settings.geminiKey.value.ifBlank { error("Add a Gemini API key in Settings first.") }
        _progress.value = Progress("Reading your albums", 0, 0)
        val albums = ArrayList<Album>()
        var offset = 0
        while (true) {
            val page = api.albumList(AlbumList.BY_NAME, 500, offset)
            albums += page
            _progress.value = Progress("Reading your albums", albums.size, 0)
            if (page.size < 500) break
            offset += 500
        }
        // Monochrome ships no genres with its releases; its albums that have been seen join the
        // same Last.fm and Deezer look-ups, so "Set genres for new albums" covers them too.
        if (app.settings.monochrome.value) {
            runCatching { com.floe.app.api.Monochrome.cachedAlbums() }.getOrDefault(emptyList()).let { albums += it }
        }
        val todo = albums.distinctBy { it.id }.filter { again || !FloeGenres.has(it.id) }
        if (todo.isEmpty()) return 0

        val lastfm = app.settings.lastfmKey.value
        var done = 0
        var tagged = 0
        for (batch in todo.chunked(40)) {
            _progress.value = Progress("Looking up genres", done, todo.size)
            val gate = Semaphore(4)
            val hints = coroutineScope {
                batch.map { a -> async { gate.withPermit { a to lookUp(a, lastfm) } } }.awaitAll()
            }
            _progress.value = Progress("Sorting genres", done, todo.size)
            val chosen = ask(key, hints)
            val entries = hints.map { (a, found) ->
                val pick = chosen[a.id]
                FloeGenres.Entry(
                    a.id, a.name, a.artist, a.artistId, a.coverArt, a.year, a.songCount, a.tagGenre,
                    pick?.first, if (pick?.second == true || found.isEmpty()) "guess" else "found",
                )
            }
            FloeGenres.put(entries)
            tagged += entries.count { it.floe != null }
            done += batch.size
        }
        app.refreshApi()
        return tagged
    }

    /**
     * Gives a Monochrome album a Floe genre when Floe genres are on, from its own tags if
     * Monochrome gave any, else from Last.fm and Deezer (and Gemini when there's a key), and
     * keeps it in [FloeGenres]. Returns null if there's nothing to go on.
     */
    suspend fun tag(album: Album): String? {
        if (FloeGenres.set(album.id)) return FloeGenres.of(album.id, album.tagGenre)
        val key = app.settings.geminiKey.value
        val own = album.tagGenre?.split(';', ',', '/')?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }
        val hints = if (own != null) emptyList() else runCatching { lookUp(album, app.settings.lastfmKey.value) }.getOrDefault(emptyList())
        val raw = own ?: hints.firstOrNull()
        val chosen = if (key.isNotBlank() && raw != null) {
            runCatching { ask(key, listOf(album to hints.ifEmpty { listOfNotNull(raw) }))[album.id] }.getOrNull()
        } else null
        val pick = chosen?.first ?: raw?.let(::canonical)
        if (pick == null) return null
        FloeGenres.put(listOf(FloeGenres.Entry(
            album.id, album.name, album.artist, album.artistId, album.coverArt, album.year, album.songCount,
            album.tagGenre, pick, if (own != null || chosen?.second != true) "found" else "guess",
        )))
        return pick
    }

    /** A genre from Last.fm or Deezer in the one list's spelling, where it's on it. */
    private fun canonical(raw: String): String {
        val trimmed = raw.trim()
        return GENRES.firstOrNull { it.equals(trimmed, ignoreCase = true) } ?: SongGenres.pretty(trimmed)
    }

    /** What Last.fm and Deezer call [album], most telling first. */
    private suspend fun lookUp(album: Album, lastfm: String): List<String> {
        val out = LinkedHashSet<String>()
        if (lastfm.isNotBlank()) runCatching {
            val body = get(
                "https://ws.audioscrobbler.com/2.0/?method=album.gettoptags&format=json&autocorrect=1&api_key=" + enc(lastfm) +
                    "&artist=" + enc(album.artist) + "&album=" + enc(album.name),
            )
            val tags = body?.let { JSONObject(it).optJSONObject("toptags")?.optJSONArray("tag") }
            if (tags != null) for (i in 0 until minOf(tags.length(), 8)) {
                val t = tags.optJSONObject(i) ?: continue
                if (t.optInt("count") >= 5) out += t.optString("name").trim()
            }
        }
        runCatching {
            val q = "artist:\"${album.artist}\" album:\"${album.name}\""
            val data = get("https://api.deezer.com/search/album?limit=10&q=" + enc(q))?.let { JSONObject(it).optJSONArray("data") }
            if (data != null) {
                val who = MusicBrainz.plain(album.artist)
                val what = PlayCounts.key(album.name)
                val all = (0 until data.length()).mapNotNull { data.optJSONObject(it) }
                    .filter { MusicBrainz.plain(it.optJSONObject("artist")?.optString("name").orEmpty()) == who }
                val best = all.firstOrNull { PlayCounts.key(it.optString("title")) == what } ?: all.firstOrNull()
                val id = best?.optLong("id") ?: 0L
                if (id > 0) {
                    val genres = get("https://api.deezer.com/album/$id")?.let { JSONObject(it).optJSONObject("genres")?.optJSONArray("data") }
                    if (genres != null) for (i in 0 until genres.length()) genres.optJSONObject(i)?.optString("name")?.trim()?.let { if (it.isNotEmpty()) out += it }
                }
            }
        }
        return out.filter { it.isNotEmpty() }
    }

    /** Gemini's genre from [GENRES] for each album, and whether it had to guess; by album id. */
    private suspend fun ask(key: String, hints: List<Pair<Album, List<String>>>): Map<String, Pair<String, Boolean>> {
        val lines = hints.mapIndexed { i, (a, found) ->
            listOf("$i", clean(a.artist), clean(a.name), a.year?.toString().orEmpty(), clean(a.tagGenre.orEmpty()), found.joinToString(", ") { clean(it) }).joinToString("|")
        }
        val system = """
            You give music albums one genre each, chosen only from this list:
            ${GENRES.joinToString(", ")}.
            Each line is: number|artist|album|year|genre its file is tagged with|tags listeners and stores give it.
            Go by the listener and store tags first, then the file's tag. Pick the closest genre on the list.
            If neither says anything useful and you know the artist well, choose from what you know and set guessed to true.
            If you don't know, leave the album out. Never invent artists' styles you aren't sure of.
        """.trimIndent()
        val schema = JSONObject().put("type", "OBJECT").put("properties", JSONObject().put("albums", JSONObject()
            .put("type", "ARRAY").put("items", JSONObject().put("type", "OBJECT")
                .put("properties", JSONObject()
                    .put("number", JSONObject().put("type", "INTEGER"))
                    .put("genre", JSONObject().put("type", "STRING").put("enum", JSONArray(GENRES)))
                    .put("guessed", JSONObject().put("type", "BOOLEAN")))
                .put("required", JSONArray(listOf("number", "genre", "guessed"))))))
            .put("required", JSONArray(listOf("albums")))
        val text = Gemini.generate(key, app.settings.geminiModel.value, Gemini.request(system, lines.joinToString("\n"), schema))
        val list = JSONObject(text).optJSONArray("albums") ?: return emptyMap()
        val out = HashMap<String, Pair<String, Boolean>>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val a = hints.getOrNull(o.optInt("number", -1))?.first ?: continue
            val g = o.optString("genre").takeIf { it in GENRES } ?: continue
            out[a.id] = g to o.optBoolean("guessed")
        }
        return out
    }

    private fun clean(s: String) = s.replace('|', '/').replace('\n', ' ').take(80)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun get(address: String): String? = withContext(Dispatchers.IO) {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** The one list Floe's genres come from, so each is always spelt the same way. */
        val GENRES = listOf(
            "Rock", "Alternative Rock", "Indie Rock", "Hard Rock", "Classic Rock", "Punk", "Pop Punk", "Post-Hardcore",
            "Emo", "Grunge", "Metal", "Heavy Metal", "Thrash Metal", "Death Metal", "Black Metal", "Doom Metal",
            "Metalcore", "Nu Metal", "Progressive Metal", "Power Metal", "Symphonic Metal", "Industrial", "Progressive Rock",
            "Psychedelic", "Shoegaze", "Post-Rock", "Indie", "Pop", "Indie Pop", "Synth-pop", "K-Pop", "Hip-Hop", "R&B",
            "Soul", "Funk", "Disco", "Electronic", "House", "Techno", "Drum and Bass", "Dubstep", "Ambient", "Synthwave",
            "Lo-fi", "Jazz", "Blues", "Country", "Folk", "Singer-Songwriter", "Reggae", "Latin", "Classical",
            "Soundtrack", "Video Game Music", "World", "Gospel", "Experimental", "Comedy", "Children's",
        )
    }
}
