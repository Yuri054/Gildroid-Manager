package com.floe.app.data

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.floe.app.BuildConfig
import com.floe.app.FloeApp
import com.floe.app.api.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Download qualities offered, in kbps; 0 is the original file. */
val DOWNLOAD_BITRATES = listOf(0, 320, 256, 192, 128, 96)

/**
 * Songs kept on the phone for good, apart from the songs kept as they play (which make room for
 * new ones). A list you download (Liked songs, a playlist, an album) is remembered by [lists], so
 * its songs stay while any downloaded list holds them, and what joins it later is fetched too.
 * Each song is kept at the quality it was downloaded at, under the same key the player uses for
 * that quality, so the player finds it on the phone instead of streaming it.
 */
@OptIn(UnstableApi::class)
class Downloads(private val app: FloeApp) {
    val cache: SimpleCache by lazy {
        SimpleCache(File(app.filesDir, "downloads"), NoOpCacheEvictor(), StandaloneDatabaseProvider(app))
    }
    private val prefs = app.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    /** Songs on the phone, by id, with the quality each was kept at. */
    private val _songs = MutableStateFlow(readSongs())
    val songs: StateFlow<Map<String, Int>> = _songs.asStateFlow()

    /** Downloaded lists ("liked", "playlist:id", "album:id"), each with its songs' ids. */
    private val _lists = MutableStateFlow(readLists())
    val lists: StateFlow<Map<String, List<String>>> = _lists.asStateFlow()

    /** Songs waiting or downloading, by id: how much of each is done, from 0 to 1. */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    /** What each downloaded song is (title, artist, album, cover…), so Your Library can list them offline. */
    private val _info = MutableStateFlow<Map<String, Song>>(emptyMap())
    val info: StateFlow<Map<String, Song>> = _info.asStateFlow()
    private val infoFile = File(app.filesDir, "downloaded-songs.json")
    private val infoLock = Any()

    /** A downloaded list's name and cover, for Your Library's Downloaded. */
    data class ListName(val title: String, val cover: String?)

    private val _names = MutableStateFlow(readNames())
    /** Downloaded lists' names and covers, by their key ("album:id", "playlist:id"). */
    val names: StateFlow<Map<String, ListName>> = _names.asStateFlow()

    private val queue = Channel<Pair<String, Int>>(Channel.UNLIMITED)
    private var warned = false

    init {
        app.scope.launch(Dispatchers.IO) {
            for ((id, seconds) in queue) fetch(id, seconds)
        }
        // What was still to come when Floe last stopped carries on, and again when the server's back.
        resume()
        dropOpus()
        app.scope.launch {
            com.floe.app.api.Reach.offline.collect { if (!it) resume() }
        }
        // What the downloaded songs are, then what's missing for songs downloaded before Floe
        // kept that: from the server's answers kept on the phone, else from the server.
        app.scope.launch {
            _info.value = kotlinx.coroutines.withContext(Dispatchers.IO) { readInfo() }
            fillIn()
            com.floe.app.api.Reach.offline.collect { if (!it) fillIn() }
        }
    }

    /** Keeps what [songs] are, for Your Library's Downloaded. */
    private fun note(songs: List<Song>) {
        val fresh = songs.filter { _info.value[it.id] != it }
        if (fresh.isEmpty()) return
        _info.update { it + fresh.associateBy { s -> s.id } }
        val all = _info.value
        app.scope.launch(Dispatchers.IO) {
            synchronized(infoLock) {
                runCatching {
                    val o = JSONObject()
                    all.forEach { (id, s) -> o.put(id, s.toJson()) }
                    val tmp = File(infoFile.path + ".tmp")
                    tmp.writeText(o.toString())
                    if (!tmp.renameTo(infoFile)) { infoFile.delete(); tmp.renameTo(infoFile) }
                }
            }
        }
    }

    private fun readInfo(): Map<String, Song> = runCatching {
        val o = JSONObject(infoFile.readText())
        o.keys().asSequence().mapNotNull { k -> runCatching { k to Song.from(o.getJSONObject(k)) }.getOrNull() }.toMap()
    }.getOrDefault(emptyMap())

    private fun nameList(key: String, title: String?, cover: String?) {
        if (title.isNullOrBlank()) return
        val n = ListName(title, cover)
        if (_names.value[key] == n) return
        _names.update { it + (key to n) }
        val o = JSONObject()
        _names.value.forEach { (k, v) -> o.put(k, JSONObject().put("title", v.title).put("cover", v.cover.orEmpty())) }
        prefs.edit().putString("names", o.toString()).apply()
    }

    private fun readNames(): Map<String, ListName> = runCatching {
        val o = JSONObject(prefs.getString("names", "{}")!!)
        o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { ListName(it.getString("title"), it.optString("cover").ifEmpty { null }) } }
    }.getOrDefault(emptyMap())

    private var filling = false

    /**
     * Finds out what downloaded songs are when Floe doesn't know yet (songs downloaded before it
     * kept that): a list's songs from the server's answers kept on the phone, else from the
     * server; a song downloaded on its own from the server, when it can be reached.
     */
    private suspend fun fillIn() {
        if (filling) return
        val api = app.api ?: return
        filling = true
        try {
            for ((key, ids) in _lists.value) {
                if (ids.all { it in _info.value } && (key in _names.value || !(key.startsWith("album:") || key.startsWith("playlist:")))) continue
                suspend fun ask(): Pair<List<Song>, ListName?>? = when {
                    key == "liked" -> api.starred().songs to null
                    key.startsWith("album:") -> api.album(key.removePrefix("album:")).let { it.songs to ListName(it.album.name, it.album.coverArt) }
                    key.startsWith("playlist:") -> api.playlist(key.removePrefix("playlist:")).let { it.songs to ListName(it.playlist.name, it.playlist.coverArt) }
                    else -> null
                }
                val got = runCatching { kotlinx.coroutines.withContext(com.floe.app.api.FromPhoneOnly) { ask() } }.getOrNull()
                    ?: if (com.floe.app.api.Reach.offline.value) null else runCatching { ask() }.getOrNull()
                got ?: continue
                note(got.first.filter { it.id in ids })
                got.second?.let { nameList(key, it.title, it.cover) }
            }
            if (com.floe.app.api.Reach.offline.value) return
            val alone = _lists.value.filterKeys { it.startsWith("song:") }.values.flatten()
                .filter { it !in _info.value && !com.floe.app.api.Audiobooks.isBook(it) && !com.floe.app.api.Podcasts.isEpisode(it) }
            for (id in alone) runCatching { api.song(id) }.getOrNull()?.let { note(listOf(it)) }
        } finally {
            filling = false
        }
    }

    private fun resume() {
        val lengths = readLengths()
        _lists.value.values.flatten().distinct().filter { it !in _songs.value }.forEach { enqueue(it, lengths[it] ?: 0) }
    }

    /**
     * Floe 1.7.1 had converted songs sent as Opus with a guessed length, and the player misjudged
     * how long those were (a six-minute song ending at a minute), so songs downloaded that way
     * are fetched again. Looked for once.
     */
    private fun dropOpus() {
        if (prefs.getBoolean("opus_checked", false)) return
        app.scope.launch(Dispatchers.IO) {
            val lengths = readLengths()
            val bad = _songs.value.filter { (id, kbps) ->
                kbps > 0 && runCatching {
                    val span = cache.getCachedSpans(key(id, kbps)).firstOrNull { it.position == 0L && it.isCached }
                    val head = ByteArray(4)
                    span?.file?.inputStream()?.use { it.read(head) } == 4 && String(head, Charsets.ISO_8859_1) == "OggS"
                }.getOrDefault(false)
            }
            if (bad.isNotEmpty()) {
                bad.forEach { (id, kbps) -> runCatching { cache.removeResource(key(id, kbps)) } }
                _songs.update { it - bad.keys }
                saveSongs()
                bad.keys.forEach { enqueue(it, lengths[it] ?: 0) }
            }
            prefs.edit().putBoolean("opus_checked", true).apply()
        }
    }

    /**
     * Throws away what came of converted songs still downloading, when what the server converts
     * to changes, so a song isn't finished in another format; they start again.
     */
    fun dropUnfinished() {
        val done = _songs.value
        runCatching {
            cache.keys.toList().filter { k -> k.substringAfterLast('@') != "0" && k.substringBeforeLast('@') !in done }
                .forEach { cache.removeResource(it) }
        }
    }

    /** The quality [id] is kept at, or null when it isn't downloaded. */
    fun bitrateOf(id: String): Int? = _songs.value[id]

    /** Downloads [songs] as the list [key], or brings a downloaded list up to date with them. */
    fun download(key: String, songs: List<Song>, title: String? = null, cover: String? = null) {
        if (songs.isEmpty()) return
        note(songs)
        nameList(key, title, cover)
        val ids = songs.map { it.id }.distinct()
        if (_lists.value[key] == ids && ids.all { it in _songs.value || it in _progress.value }) return
        _lists.update { it + (key to ids) }
        saveLists()
        saveLengths(songs)
        songs.distinctBy { it.id }.forEach { if (it.id !in _songs.value) enqueue(it.id, it.duration) }
        dropOrphans()
    }

    /**
     * Adds what [songs] have that the downloaded list [key] hasn't, for [AutoDownloads]. Nothing is
     * taken out: a server that's down or answers with half a list mustn't cost you downloads.
     * Opening the list's page tidies it.
     */
    fun add(key: String, songs: List<Song>, title: String? = null, cover: String? = null) {
        val had = _lists.value[key] ?: return
        val ids = songs.map { it.id }.distinct()
        if (had.containsAll(ids)) return
        note(songs)
        nameList(key, title, cover)
        _lists.update { it + (key to (ids + had).distinct()) }
        saveLists()
        saveLengths(songs)
        songs.distinctBy { it.id }.forEach { if (it.id !in _songs.value) enqueue(it.id, it.duration) }
    }

    /** Downloads [songs] one by one, each kept for itself ("song:id") rather than as part of a list. */
    fun downloadSongs(songs: List<Song>) {
        val one = songs.distinctBy { it.id }.filter { !com.floe.app.api.Stations.isStation(it.id) }
        if (one.isEmpty()) return
        note(one)
        _lists.update { l -> l + one.associate { "song:${it.id}" to listOf(it.id) } }
        saveLists()
        saveLengths(one)
        one.forEach { if (it.id !in _songs.value) enqueue(it.id, it.duration) }
    }

    /**
     * Takes songs downloaded one by one out of downloads; true when some stay all the same,
     * because a downloaded list holds them.
     */
    fun removeSongs(ids: List<String>): Boolean {
        _lists.update { l -> l - ids.map { "song:$it" }.toSet() }
        saveLists()
        dropOrphans()
        return ids.any { it in _songs.value }
    }

    /** Takes [key] out of downloads, and with it its songs that no other downloaded list holds. */
    fun remove(key: String) {
        _lists.update { it - key }
        saveLists()
        dropOrphans()
    }

    private fun dropOrphans() {
        val wanted = _lists.value.values.flatten().toSet()
        val gone = _songs.value.filterKeys { it !in wanted }
        if (gone.isNotEmpty()) {
            _songs.update { it - gone.keys }
            saveSongs()
        }
        // Their files go too, and what came of downloads that didn't finish.
        app.scope.launch(Dispatchers.IO) {
            runCatching { cache.keys.filter { it.substringBeforeLast('@') !in wanted }.forEach { cache.removeResource(it) } }
        }
        _progress.update { p -> p.filterKeys { it in wanted } }
    }

    private fun enqueue(id: String, seconds: Int) {
        if (id in _progress.value) return
        _progress.update { it + (id to 0f) }
        queue.trySend(id to seconds)
    }

    private suspend fun fetch(id: String, seconds: Int) {
        val wanted = _lists.value.values.any { id in it }
        if (!wanted || id in _songs.value) { _progress.update { it - id }; return }
        val pod = com.floe.app.api.Podcasts.isEpisode(id)
        val book = com.floe.app.api.Audiobooks.isBook(id) || pod
        val mono = com.floe.app.api.Monochrome.isTrack(id)
        val server = app.settings.server.value
        if (server == null && !book && !mono) { _progress.update { it - id }; return }
        // An audiobook's chapter comes from the Internet Archive as it is, near 64 kbps. A
        // Monochrome song is kept at its original (lossless) quality under the key the player
        // uses for Monochrome, so a downloaded one plays without asking for a stream again.
        val kbps = if (book || mono) 0 else app.settings.downloadBitrate.value
        val k = key(id, kbps)
        // The other Floe app may have it downloaded already: copied from there, it needs no network.
        if (fromSibling(id, sameServer = !book && !mono)) { _progress.update { it - id }; return }
        val upstream = DefaultHttpDataSource.Factory()
            .setUserAgent(if (mono) com.floe.app.api.Monochrome.BROWSER_UA else "Floe/${BuildConfig.VERSION_NAME}")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        // With Monochrome's API, its link is asked for as the download opens, and how it went is
        // reported (see MonochromeApiSource).
        val api = mono && com.floe.app.api.Monochrome.useApi()
        val source = CacheDataSource.Factory().setCache(cache)
            .setUpstreamDataSourceFactory(if (api) com.floe.app.player.MonochromeApiSource.Factory(upstream) else upstream)
            .createDataSource()
        val url = when {
            pod -> com.floe.app.api.Podcasts.streamUrl(id)
            book -> com.floe.app.api.Audiobooks.streamUrl(id)
            api -> com.floe.app.api.Monochrome.unresolvedStreamUrl(id, 0)
            mono -> com.floe.app.api.Monochrome.resolveStream(id, 0)
                ?: throw java.io.IOException("Monochrome didn't stream that song")
            else -> server!!.streamUrl(id, kbps)
        }
        val spec = DataSpec.Builder().setUri(url).setKey(k).build()
        // A converted song may not say how long it is; its length and quality tell near enough.
        val guess = if (book && seconds > 0) seconds * 64 * 125L else if (kbps > 0 && seconds > 0) seconds * kbps * 125L else 0L
        var last = 0f
        try {
            // A converted song is sent with its size guessed ahead, so the server often ends it
            // short of what it said, and the download stops with an error though every byte came.
            // Asking again from where it got to finds nothing more and finishes it, so it's asked
            // again straight away (and a dropped connection gets another go) before calling it a failure.
            var tries = 0
            while (true) {
                try {
                    CacheWriter(source, spec, null) { length, cached, _ ->
                        val total = if (length > 0) length else guess
                        if (total > 0) {
                            val p = (cached.toFloat() / total).coerceIn(0f, 0.99f)
                            if (p - last >= 0.02f) { last = p; _progress.update { if (id in it) it + (id to p) else it } }
                        }
                    }.cache()
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (++tries >= 3) throw e
                    Thread.sleep(500L * tries)
                }
            }
            if (_lists.value.values.any { id in it }) {
                _songs.update { it + (id to kbps) }
                saveSongs()
            } else runCatching { cache.removeResource(k) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // What came is kept, so the next try carries on from there. Offline, it's tried again next time without a word.
            val offline = generateSequence<Throwable>(e) { it.cause }.any {
                it is java.net.UnknownHostException || it is java.net.ConnectException || it is java.net.SocketTimeoutException
            }
            if (offline) com.floe.app.api.Reach.lost()
            else if (!warned) { warned = true; app.scope.launch { app.say("Couldn't download some songs. They'll be tried again next time.") } }
        } finally {
            _progress.update { it - id }
        }
    }

    /**
     * Copies song [id] from the other Floe app's downloads, if it has it (see
     * [SharedDownloadsProvider]), at the quality it was kept at there; true if it's here now.
     */
    private fun fromSibling(id: String, sameServer: Boolean): Boolean {
        val kbps = SharedCache.siblingDownload(id, sameServer) ?: return false
        val k = key(id, kbps)
        return try {
            val source = CacheDataSource.Factory().setCache(cache)
                .setUpstreamDataSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(app))
                .createDataSource()
            CacheWriter(source, DataSpec.Builder().setUri(SharedCache.siblingDownloadUri(id, kbps)).setKey(k).build(), null, null).cache()
            if (_lists.value.values.any { id in it }) {
                _songs.update { it + (id to kbps) }
                saveSongs()
            } else runCatching { cache.removeResource(k) }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private fun key(id: String, kbps: Int) = "$id@$kbps"

    private fun readSongs(): Map<String, Int> = runCatching {
        val o = JSONObject(prefs.getString("songs", "{}")!!)
        o.keys().asSequence().associateWith { o.getInt(it) }
    }.getOrDefault(emptyMap())

    private fun saveSongs() = prefs.edit().putString("songs", JSONObject(_songs.value.mapValues { it.value }).toString()).apply()

    private fun readLists(): Map<String, List<String>> = runCatching {
        val o = JSONObject(prefs.getString("lists", "{}")!!)
        o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } } }
    }.getOrDefault(emptyMap())

    private fun saveLists() {
        val o = JSONObject()
        _lists.value.forEach { (k, ids) -> o.put(k, JSONArray(ids)) }
        prefs.edit().putString("lists", o.toString()).apply()
    }

    private fun readLengths(): Map<String, Int> = runCatching {
        val o = JSONObject(prefs.getString("lengths", "{}")!!)
        o.keys().asSequence().associateWith { o.getInt(it) }
    }.getOrDefault(emptyMap())

    private fun saveLengths(songs: List<Song>) {
        val o = JSONObject(prefs.getString("lengths", "{}")!!)
        songs.forEach { if (it.duration > 0) o.put(it.id, it.duration) }
        prefs.edit().putString("lengths", o.toString()).apply()
    }

    companion object {
        /** About how big a song of [seconds] is at [kbps], in MB. */
        fun sizeMb(kbps: Int, seconds: Int): Double = kbps * seconds / 8.0 / 1000.0
    }
}
