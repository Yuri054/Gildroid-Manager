package com.floe.app.data

import android.content.Context
import com.floe.app.api.Album
import com.floe.app.api.AlbumDetail
import com.floe.app.api.Artist
import com.floe.app.api.ArtistDetail
import com.floe.app.api.Monochrome
import com.floe.app.api.Song
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Monochrome's albums, artists and songs that have been looked at, kept on the phone while the
 * Monochrome cache setting is on: full release and artist pages for a while, and a catalogue of
 * everything seen so covers can be saved ahead and songs can be found again for playlists.
 * Everything here is local; nothing is sent to a server.
 */
class MonochromeStore(context: Context, private val enabled: () -> Boolean) {
    companion object {
        private const val KEEP_DETAIL_MS = 30L * 24 * 60 * 60 * 1000
        private const val MAX_ALBUMS = 2000
        private const val MAX_ARTISTS = 500
        private const val MAX_SONGS = 3000
    }

    private val dir = File(context.filesDir, "monochrome")
    private val lock = Any()
    private var loaded = false
    private val albums = LinkedHashMap<String, Album>()
    private val artists = LinkedHashMap<String, Artist>()
    private val songs = LinkedHashMap<String, Song>()

    private fun file(name: String) = File(dir, name)

    private fun key(id: String) = id.replace(Regex("[^A-Za-z0-9_.-]"), "_")

    // ---- Full pages, kept for a while ----

    fun release(id: String): AlbumDetail? = synchronized(lock) {
        if (!enabled()) return null
        val o = readDetail("release-${key(id)}.json") ?: return null
        val album = o.optJSONObject("album")?.let { runCatching { Album.from(it) }.getOrNull() } ?: return null
        val list = o.optJSONArray("songs") ?: JSONArray()
        val list2 = (0 until list.length()).mapNotNull { i ->
            list.optJSONObject(i)?.let { runCatching { Song.from(it) }.getOrNull() }
        }
        AlbumDetail(album, list2)
    }

    fun saveRelease(id: String, detail: AlbumDetail) = synchronized(lock) {
        if (!enabled()) return
        val o = JSONObject().put("at", System.currentTimeMillis())
            .put("album", detail.album.toJson())
            .put("songs", JSONArray().apply { detail.songs.forEach { put(it.toJson()) } })
        writeDetail("release-${key(id)}.json", o)
        rememberLocked(listOf(detail.album), emptyList(), detail.songs)
        saveIndexLocked()
    }

    fun artist(id: String): Monochrome.ArtistResult? = synchronized(lock) {
        if (!enabled()) return null
        val o = readDetail("artist-${key(id)}.json") ?: return null
        val a = o.optJSONObject("artist")?.let { runCatching { Artist.from(it) }.getOrNull() } ?: return null
        fun list(key: String): JSONArray = o.optJSONArray(key) ?: JSONArray()
        val albumsList = (0 until list("albums").length()).mapNotNull { i ->
            list("albums").optJSONObject(i)?.let { runCatching { Album.from(it) }.getOrNull() }
        }
        val top = (0 until list("topSongs").length()).mapNotNull { i ->
            list("topSongs").optJSONObject(i)?.let { runCatching { Song.from(it) }.getOrNull() }
        }
        Monochrome.ArtistResult(ArtistDetail(a, albumsList), top, o.optString("bio").ifBlank { null })
    }

    fun saveArtist(id: String, result: Monochrome.ArtistResult) = synchronized(lock) {
        if (!enabled()) return
        val o = JSONObject().put("at", System.currentTimeMillis())
            .put("artist", result.detail.artist.toJson())
            .put("albums", JSONArray().apply { result.detail.albums.forEach { put(it.toJson()) } })
            .put("topSongs", JSONArray().apply { result.topSongs.forEach { put(it.toJson()) } })
            .put("bio", result.bio.orEmpty())
        writeDetail("artist-${key(id)}.json", o)
        rememberLocked(result.detail.albums, listOf(result.detail.artist), result.topSongs)
        saveIndexLocked()
    }

    // ---- What has been seen, for cover saving, genres and playlists ----

    fun albums(): List<Album> = synchronized(lock) {
        if (!enabled()) return emptyList()
        ensureLoadedLocked()
        albums.values.toList()
    }

    fun artists(): List<Artist> = synchronized(lock) {
        if (!enabled()) return emptyList()
        ensureLoadedLocked()
        artists.values.toList()
    }

    fun song(id: String): Song? = synchronized(lock) {
        if (!enabled()) return null
        ensureLoadedLocked()
        songs[id]
    }

    /** Remembers what Monochrome has shown, without keeping a full page of it. */
    fun remember(albums: List<Album> = emptyList(), artists: List<Artist> = emptyList(), songs: List<Song> = emptyList()) = synchronized(lock) {
        if (!enabled() || (albums.isEmpty() && artists.isEmpty() && songs.isEmpty())) return
        ensureLoadedLocked()
        rememberLocked(albums, artists, songs)
        saveIndexLocked()
    }

    fun clear() = synchronized(lock) {
        runCatching { dir.deleteRecursively() }
        albums.clear(); artists.clear(); songs.clear()
        loaded = false
    }

    private fun rememberLocked(albumsToAdd: List<Album>, artistsToAdd: List<Artist>, songsToAdd: List<Song>) {
        albumsToAdd.forEach { a -> albums.remove(a.id); albums[a.id] = a }
        artistsToAdd.forEach { a -> artists.remove(a.id); artists[a.id] = a }
        songsToAdd.forEach { s -> songs.remove(s.id); songs[s.id] = s }
        trim(albums, MAX_ALBUMS); trim(artists, MAX_ARTISTS); trim(songs, MAX_SONGS)
    }

    private fun <T> trim(map: LinkedHashMap<String, T>, max: Int) {
        while (map.size > max) map.remove(map.keys.first())
    }

    private fun ensureLoadedLocked() {
        if (!enabled() || loaded) return
        loaded = true
        runCatching {
            val a = JSONObject(file("albums.json").readText())
            a.keys().forEach { id -> a.optJSONObject(id)?.let { runCatching { Album.from(it) }.getOrNull()?.let { albums[id] = it } } }
        }
        runCatching {
            val a = JSONObject(file("artists.json").readText())
            a.keys().forEach { id -> a.optJSONObject(id)?.let { runCatching { Artist.from(it) }.getOrNull()?.let { artists[id] = it } } }
        }
        runCatching {
            val a = JSONObject(file("songs.json").readText())
            a.keys().forEach { id -> a.optJSONObject(id)?.let { runCatching { Song.from(it) }.getOrNull()?.let { songs[id] = it } } }
        }
    }

    private fun saveIndexLocked() {
        runCatching {
            write("albums.json", JSONObject().apply { albums.forEach { (id, a) -> put(id, a.toJson()) } })
            write("artists.json", JSONObject().apply { artists.forEach { (id, a) -> put(id, a.toJson()) } })
            write("songs.json", JSONObject().apply { songs.forEach { (id, s) -> put(id, s.toJson()) } })
        }
    }

    // ---- Files ----

    private fun readDetail(name: String): JSONObject? = runCatching {
        val f = file(name)
        if (!f.isFile) return null
        val o = JSONObject(f.readText())
        if (System.currentTimeMillis() - o.optLong("at") > KEEP_DETAIL_MS) return null
        o
    }.getOrNull()

    private fun writeDetail(name: String, o: JSONObject) {
        runCatching { write(name, o) }
    }

    private fun write(name: String, o: JSONObject) {
        dir.mkdirs()
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(o.toString())
        val out = file(name)
        if (!tmp.renameTo(out)) {
            out.delete()
            tmp.renameTo(out)
        }
    }
}
