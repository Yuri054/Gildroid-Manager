package com.floe.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Folders for your playlists, as Spotify's: kept on the phone (your server has none), so other
 * devices don't see them. A folder can hold playlists and other folders; a playlist is in at most
 * one folder, and one that's in none shows in Your Library itself.
 */
class PlaylistFolders(context: Context) {
    data class Folder(val id: String, val name: String, val parent: String?, /** When it was made (ms since 1970). */ val at: Long)
    data class State(val folders: List<Folder> = emptyList(), /** Playlist id → the folder it's in. */ val placed: Map<String, String> = emptyMap()) {
        fun folder(id: String?) = folders.firstOrNull { it.id == id }
        fun children(parent: String?) = folders.filter { it.parent == parent }
        fun playlistsIn(folder: String) = placed.filterValues { it == folder }.keys

        /** [folder] and every folder inside it, however deep. */
        fun within(folder: String): Set<String> {
            val out = LinkedHashSet<String>()
            fun walk(id: String) { if (out.add(id)) children(id).forEach { walk(it.id) } }
            walk(folder)
            return out
        }

        /** How many playlists [folder] holds, its folders' included. */
        fun count(folder: String): Int {
            val all = within(folder)
            return placed.values.count { it in all }
        }
    }

    private val prefs = context.getSharedPreferences("playlist_folders", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Makes a folder named [name] in [parent] (null: Your Library itself), and gives its id. */
    fun create(name: String, parent: String?): String {
        val id = UUID.randomUUID().toString()
        write(_state.value.copy(folders = _state.value.folders + Folder(id, name.trim().ifEmpty { "New Folder" }, parent, System.currentTimeMillis())))
        return id
    }

    fun rename(id: String, name: String) {
        val n = name.trim().ifEmpty { return }
        write(_state.value.copy(folders = _state.value.folders.map { if (it.id == id) it.copy(name = n) else it }))
    }

    /** Takes the folder away; what was in it moves up to where the folder was. */
    fun delete(id: String) {
        val s = _state.value
        val up = s.folder(id)?.parent
        write(
            State(
                folders = s.folders.filter { it.id != id }.map { if (it.parent == id) it.copy(parent = up) else it },
                placed = s.placed.mapNotNull { (p, f) -> if (f != id) p to f else up?.let { p to it } }.toMap(),
            ),
        )
    }

    /** Puts [playlist] in [folder] (null: back in Your Library itself). */
    fun movePlaylist(playlist: String, folder: String?) {
        val s = _state.value
        write(s.copy(placed = if (folder == null) s.placed - playlist else s.placed + (playlist to folder)))
    }

    /** Puts folder [id] in [parent] (null: Your Library itself); never inside itself. */
    fun moveFolder(id: String, parent: String?) {
        val s = _state.value
        if (parent != null && parent in s.within(id)) return
        write(s.copy(folders = s.folders.map { if (it.id == id) it.copy(parent = parent) else it }))
    }

    /** Forgets playlists that are no longer on the server, so a deleted one doesn't linger in a count. */
    fun keepOnly(playlists: Set<String>) {
        val s = _state.value
        val kept = s.placed.filterKeys { it in playlists }
        if (kept.size != s.placed.size) write(s.copy(placed = kept))
    }

    /** Everything at once, for [Sync]. A folder whose parent is gone goes to the top, and so do its playlists. */
    fun replace(s: State) {
        val ids = s.folders.mapTo(HashSet()) { it.id }
        write(State(s.folders.map { if (it.parent != null && it.parent !in ids) it.copy(parent = null) else it }, s.placed.filterValues { it in ids }))
    }

    private fun write(s: State) {
        _state.value = s
        val o = JSONObject()
            .put("folders", JSONArray(s.folders.map { f -> JSONObject().put("id", f.id).put("name", f.name).put("parent", f.parent ?: "").put("at", f.at) }))
            .put("placed", JSONObject(s.placed))
        prefs.edit().putString("state", o.toString()).apply()
    }

    private fun read(): State = runCatching {
        val o = JSONObject(prefs.getString("state", null) ?: return State())
        val fs = o.optJSONArray("folders") ?: JSONArray()
        val placed = o.optJSONObject("placed") ?: JSONObject()
        State(
            (0 until fs.length()).mapNotNull { i ->
                val f = fs.optJSONObject(i) ?: return@mapNotNull null
                Folder(f.optString("id"), f.optString("name"), f.optString("parent").ifEmpty { null }, f.optLong("at"))
            },
            placed.keys().asSequence().associateWith { placed.optString(it) },
        )
    }.getOrDefault(State())
}
