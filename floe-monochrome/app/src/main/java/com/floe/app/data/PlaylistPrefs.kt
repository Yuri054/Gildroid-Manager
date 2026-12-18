package com.floe.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * What Floe keeps on the phone about playlists that the server has no place for: songs hidden in
 * each (greyed and skipped, still in the playlist), and playlists left out of your taste (their
 * plays don't go into your stats, Rewind or the mixes made from them).
 */
class PlaylistPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("playlist-prefs", Context.MODE_PRIVATE)

    private val _hidden = MutableStateFlow(loadHidden())
    /** Playlist id to the ids of the songs hidden in it. */
    val hidden: StateFlow<Map<String, Set<String>>> = _hidden.asStateFlow()

    private val _untasted = MutableStateFlow(prefs.getStringSet("untasted", emptySet()).orEmpty().toSet())
    /** Playlists left out of your taste. */
    val untasted: StateFlow<Set<String>> = _untasted.asStateFlow()

    private fun loadHidden(): Map<String, Set<String>> = runCatching {
        val o = JSONObject(prefs.getString("hidden", "{}").orEmpty())
        o.keys().asSequence().associateWith { k ->
            val a = o.getJSONArray(k)
            (0 until a.length()).mapTo(HashSet()) { a.getString(it) }
        }
    }.getOrDefault(emptyMap())

    fun hiddenIn(playlistId: String): Set<String> = _hidden.value[playlistId].orEmpty()

    /** Hides [songId] in [playlistId], or shows it again. */
    fun setHidden(playlistId: String, songId: String, hide: Boolean) {
        val now = hiddenIn(playlistId).let { if (hide) it + songId else it - songId }
        val all = (_hidden.value - playlistId).let { if (now.isEmpty()) it else it + (playlistId to now) }
        _hidden.value = all
        prefs.edit().putString("hidden", JSONObject(all.mapValues { org.json.JSONArray(it.value.toList()) }).toString()).apply()
    }

    fun setUntasted(playlistId: String, leaveOut: Boolean) {
        val now = if (leaveOut) _untasted.value + playlistId else _untasted.value - playlistId
        _untasted.value = now
        prefs.edit().putStringSet("untasted", now).apply()
    }
}
