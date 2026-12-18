package com.floe.app.data

import android.content.Context
import com.floe.app.api.Song
import com.floe.app.player.PlaySource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * What you've played from lately, as Spotify's Recents shelf: albums, playlists, artists and Liked songs,
 * the latest first, each once. Kept on the phone.
 */
class RecentlyPlayed(context: Context) {
    /** [kind] is "album", "playlist", "artist" or "liked"; [cover] a cover art id, if known. */
    data class Entry(val kind: String, val id: String, val title: String, val subtitle: String, val cover: String?, val at: Long) {
        val key get() = "$kind:$id"
    }

    private val prefs = context.getSharedPreferences("recently_played", Context.MODE_PRIVATE)
    private val _items = MutableStateFlow(read())
    val items: StateFlow<List<Entry>> = _items.asStateFlow()

    /** Notes that the queue now comes from [source], starting with [song]. */
    fun note(source: PlaySource?, song: Song?) {
        source ?: return
        val now = System.currentTimeMillis()
        val entry = when {
            source.kind == "Your library" && source.name.equals("Liked songs", ignoreCase = true) ->
                Entry("liked", "liked", "Liked Songs", "Playlist", null, now)
            source.kind == "Playlist" && source.id != null ->
                Entry("playlist", source.id, source.name, "Playlist", song?.coverArt, now)
            source.kind == "Album" && song?.albumId != null ->
                Entry("album", song.albumId, source.name, listOf("Album", song.artist).filter { it.isNotEmpty() }.joinToString(" • "), song.coverArt, now)
            source.kind == "Artist" && song?.artistId != null ->
                Entry("artist", song.artistId, source.name, "Artist", com.floe.app.api.ServerLinks.artistCover(song.artistId), now)
            else -> null
        } ?: return
        val list = listOf(entry) + _items.value.filter { it.key != entry.key }
        _items.value = list.take(MAX)
        write()
    }

    /** Takes [key] off the shelf, as when its playlist is deleted. */
    fun forget(key: String) {
        _items.value = _items.value.filter { it.key != key }
        write()
    }

    private fun write() {
        val a = JSONArray()
        _items.value.forEach { e ->
            a.put(JSONObject().put("kind", e.kind).put("id", e.id).put("title", e.title).put("subtitle", e.subtitle).put("cover", e.cover ?: "").put("at", e.at))
        }
        prefs.edit().putString("items", a.toString()).apply()
    }

    private fun read(): List<Entry> = runCatching {
        val a = JSONArray(prefs.getString("items", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Entry(o.getString("kind"), o.getString("id"), o.getString("title"), o.optString("subtitle"), o.optString("cover").ifEmpty { null }, o.optLong("at"))
        }
    }.getOrDefault(emptyList())

    companion object {
        private const val MAX = 20
    }
}
