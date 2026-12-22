package com.floe.app.data

import android.content.Context
import com.floe.app.api.Album
import com.floe.app.api.Artist
import com.floe.app.api.Song
import com.floe.app.api.Starred
import org.json.JSONObject

/**
 * Likes kept on the phone, for music that isn't on a server that can keep them: Bandcamp's
 * Subsonic server (it answers getStarred2 with an error, so its liked songs never come back)
 * and Monochrome's. Each like is kept by the song, album or artist id as Floe knows it, on or
 * off, with enough of the thing itself to list it again. A local like wins over what a server
 * says, and the phone's likes are put in with the server's in [applyTo].
 */
class LocalLikes(context: Context) {
    private val songPrefs = context.getSharedPreferences("local_likes", Context.MODE_PRIVATE)
    private val albumPrefs = context.getSharedPreferences("local_album_likes", Context.MODE_PRIVATE)
    private val artistPrefs = context.getSharedPreferences("local_artist_likes", Context.MODE_PRIVATE)
    private val lock = Any()

    private fun read(prefs: android.content.SharedPreferences): JSONObject =
        runCatching { JSONObject(prefs.getString("likes", null) ?: "{}") }.getOrDefault(JSONObject())

    private fun write(prefs: android.content.SharedPreferences, all: JSONObject) {
        prefs.edit().putString("likes", all.toString()).apply()
    }

    /** Each song's, album's or artist's like as last set here: these win over what a server says. */
    fun overrides(): Map<String, Boolean> = synchronized(lock) {
        val out = HashMap<String, Boolean>()
        listOf(songPrefs, albumPrefs, artistPrefs).forEach { prefs ->
            val all = read(prefs)
            all.keys().asSequence().forEach { id -> out[id] = all.optJSONObject(id)?.optBoolean("on") ?: false }
        }
        out
    }

    /** Likes ([on]) or unlikes the song [id]; [song], where known, is kept to list it. */
    fun set(id: String, on: Boolean, song: Song?) = synchronized(lock) {
        val all = read(songPrefs)
        val kept = all.optJSONObject(id)?.optJSONObject("song")
        all.put(id, entry(on, song?.toJson() ?: kept, "song"))
        write(songPrefs, all)
    }

    /** Likes ([on]) or unlikes the album [id]; [album], where known, is kept to list it. */
    fun setAlbum(id: String, on: Boolean, album: Album?) = synchronized(lock) {
        val all = read(albumPrefs)
        val kept = all.optJSONObject(id)?.optJSONObject("album")
        all.put(id, entry(on, album?.toJson() ?: kept, "album"))
        write(albumPrefs, all)
    }

    /** Likes ([on]) or unlikes the artist [id]; [artist], where known, is kept to list it. */
    fun setArtist(id: String, on: Boolean, artist: Artist?) = synchronized(lock) {
        val all = read(artistPrefs)
        val kept = all.optJSONObject(id)?.optJSONObject("artist")
        all.put(id, entry(on, artist?.toJson() ?: kept, "artist"))
        write(artistPrefs, all)
    }

    private fun entry(on: Boolean, thing: JSONObject?, key: String) = JSONObject().apply {
        put("on", on)
        put("at", System.currentTimeMillis())
        thing?.let { put(key, it) }
    }

    /** What can be liked here, for [Sync]: each like holds the thing itself under its kind. */
    val kinds = listOf("song", "album", "artist")

    private fun prefsOf(kind: String) = when (kind) { "album" -> albumPrefs; "artist" -> artistPrefs; else -> songPrefs }

    /** Every like of [kind] as it's kept, by id, for [Sync]. */
    fun entries(kind: String): Map<String, JSONObject> = synchronized(lock) {
        val all = read(prefsOf(kind))
        all.keys().asSequence().mapNotNull { id -> all.optJSONObject(id)?.let { id to it } }.toMap()
    }

    /** Puts a like from another device, or with null takes it away, for [Sync]. */
    fun put(kind: String, id: String, like: JSONObject?) = synchronized(lock) {
        val all = read(prefsOf(kind))
        if (like == null) all.remove(id) else all.put(id, like)
        write(prefsOf(kind), all)
    }

    /** The albums liked here, newest first. */
    fun likedAlbums(): List<Album> = synchronized(lock) { applyAlbums(read(albumPrefs), emptyList()) }

    /** [s] with the songs, albums and artists liked here added and those unliked here taken out. */
    fun applyTo(s: Starred): Starred = Starred(
        applyArtists(read(artistPrefs), s.artists),
        applyAlbums(read(albumPrefs), s.albums),
        applySongs(read(songPrefs), s.songs),
    )

    private fun applySongs(all: JSONObject, server: List<Song>): List<Song> {
        if (all.length() == 0) return server
        val entries = all.keys().asSequence().mapNotNull { id -> all.optJSONObject(id)?.let { id to it } }.toList()
        val off = entries.filter { !it.second.optBoolean("on") }.mapTo(HashSet()) { it.first }
        val shown = server.filter { it.id !in off }
        val have = shown.mapTo(HashSet()) { it.id }
        val liked = entries
            .filter { it.second.optBoolean("on") && it.first !in have }
            .sortedByDescending { it.second.optLong("at") }
            .mapNotNull { (_, e) ->
                e.optJSONObject("song")?.let { o ->
                    runCatching { Song.from(o).copy(starred = true, starredAt = iso(e.optLong("at"))) }.getOrNull()
                }
            }
        // In with the server's likes by when each was liked, newest first; a like with no date
        // stays where its server put it.
        return (liked + shown).sortedByDescending { it.starredAt }
    }

    private fun applyAlbums(all: JSONObject, server: List<Album>): List<Album> {
        if (all.length() == 0) return server
        val entries = all.keys().asSequence().mapNotNull { id -> all.optJSONObject(id)?.let { id to it } }.toList()
        val off = entries.filter { !it.second.optBoolean("on") }.mapTo(HashSet()) { it.first }
        val shown = server.filter { it.id !in off }
        val have = shown.mapTo(HashSet()) { it.id }
        val liked = entries
            .filter { it.second.optBoolean("on") && it.first !in have }
            .sortedByDescending { it.second.optLong("at") }
            .mapNotNull { (_, e) ->
                e.optJSONObject("album")?.let { o ->
                    runCatching { Album.from(o).copy(starred = true, starredAt = iso(e.optLong("at"))) }.getOrNull()
                }
            }
        return (liked + shown).sortedByDescending { it.starredAt }
    }

    private fun applyArtists(all: JSONObject, server: List<Artist>): List<Artist> {
        if (all.length() == 0) return server
        val entries = all.keys().asSequence().mapNotNull { id -> all.optJSONObject(id)?.let { id to it } }.toList()
        val off = entries.filter { !it.second.optBoolean("on") }.mapTo(HashSet()) { it.first }
        val shown = server.filter { it.id !in off }
        val have = shown.mapTo(HashSet()) { it.id }
        val liked = entries
            .filter { it.second.optBoolean("on") && it.first !in have }
            .sortedByDescending { it.second.optLong("at") }
            .mapNotNull { (_, e) ->
                e.optJSONObject("artist")?.let { o ->
                    runCatching { Artist.from(o).copy(starred = true, starredAt = iso(e.optLong("at"))) }.getOrNull()
                }
            }
        return (liked + shown).sortedByDescending { it.starredAt }
    }

    private fun iso(at: Long): String = if (at > 0) java.time.Instant.ofEpochMilli(at).toString() else ""
}
