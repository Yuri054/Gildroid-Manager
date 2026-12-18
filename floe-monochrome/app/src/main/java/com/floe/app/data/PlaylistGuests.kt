package com.floe.app.data

import android.content.Context
import com.floe.app.api.Song
import org.json.JSONArray
import org.json.JSONObject

/**
 * Songs from another server in one of your playlists. A playlist lives on one server and holds only
 * that server's songs, so a song from elsewhere (Bandcamp's, say) that the playlist's server doesn't
 * have is kept here, on the phone, and shown after the playlist's own songs. Kept by the playlist's
 * id as Floe knows it.
 */
class PlaylistGuests(context: Context) {
    private val prefs = context.getSharedPreferences("playlist_guests", Context.MODE_PRIVATE)
    private val lock = Any()

    private fun read(): JSONObject = runCatching { JSONObject(prefs.getString("guests", null) ?: "{}") }.getOrDefault(JSONObject())

    /** The songs from elsewhere in [playlistId], in order. */
    fun songs(playlistId: String): List<Song> = synchronized(lock) {
        val list = read().optJSONArray(playlistId) ?: return emptyList()
        (0 until list.length()).mapNotNull { i -> list.optJSONObject(i)?.let { runCatching { Song.from(it) }.getOrNull() } }
    }

    /** Puts [songs] in [playlistId] in place of what was there. */
    fun set(playlistId: String, songs: List<Song>) = synchronized(lock) {
        val all = read()
        if (songs.isEmpty()) all.remove(playlistId)
        else all.put(playlistId, JSONArray().apply { songs.forEach { put(it.toJson()) } })
        prefs.edit().putString("guests", all.toString()).apply()
    }

    /** Adds [songs] at the end of [playlistId]. */
    fun add(playlistId: String, songs: List<Song>) = set(playlistId, songs(playlistId) + songs)
}
