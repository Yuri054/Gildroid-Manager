package com.floe.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How you've arranged Your Library, kept on this phone: the sort you chose, the order you dragged
 * things into, what you've pinned to the top, and the albums you've hidden. Things are named by their library keys
 * ("p-<id>", "al-<id>", "ar-<id>", [LIKED]).
 */
class LibraryOrder(context: Context) {
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    private val _sort = MutableStateFlow(prefs.getString("sort", null) ?: "RECENTS")
    val sort: StateFlow<String> = _sort.asStateFlow()

    private val _order = MutableStateFlow(read("order"))
    /** The order you dragged things into, for "Custom order". */
    val order: StateFlow<List<String>> = _order.asStateFlow()

    // Liked songs starts pinned, as it always sat at the top before pins.
    private val _pins = MutableStateFlow(if (prefs.contains("pins")) read("pins") else listOf(LIKED))
    /** What's pinned, in the order it shows at the top. */
    val pins: StateFlow<List<String>> = _pins.asStateFlow()

    fun setSort(sort: String) {
        _sort.value = sort
        prefs.edit().putString("sort", sort).apply()
    }

    fun setOrder(keys: List<String>) {
        _order.value = keys
        write("order", keys)
    }

    fun setPins(keys: List<String>) {
        _pins.value = keys
        write("pins", keys)
    }

    fun pin(key: String, pinned: Boolean) =
        setPins(if (pinned) listOf(key) + (_pins.value - key) else _pins.value - key)

    /** An album you've hidden: enough of it to list and open it without asking the server. */
    data class HiddenAlbum(val id: String, val name: String, val artist: String, val coverArt: String?)

    private val _hidden = MutableStateFlow(readHidden())
    /**
     * Albums you've hidden, by id: they and their songs are left out of everything (see
     * [com.floe.app.api.HidingSubsonic]) and listed only under Your Library's Hidden filter.
     */
    val hidden: StateFlow<Map<String, HiddenAlbum>> = _hidden.asStateFlow()

    fun hide(album: HiddenAlbum) = saveHidden(_hidden.value + (album.id to album))

    fun unhide(id: String) = saveHidden(_hidden.value - id)

    /** All the hidden albums at once, for [Sync]. */
    fun setHidden(hidden: Map<String, HiddenAlbum>) = saveHidden(hidden)

    private fun readHidden(): Map<String, HiddenAlbum> = runCatching {
        val array = org.json.JSONArray(prefs.getString("hidden_albums", "[]"))
        (0 until array.length()).associate { i ->
            val o = array.getJSONObject(i)
            val id = o.getString("id")
            id to HiddenAlbum(id, o.optString("name"), o.optString("artist"), o.optString("cover").ifEmpty { null })
        }
    }.getOrDefault(emptyMap())

    private fun saveHidden(hidden: Map<String, HiddenAlbum>) {
        val array = org.json.JSONArray()
        hidden.values.forEach { a ->
            array.put(org.json.JSONObject().put("id", a.id).put("name", a.name).put("artist", a.artist).put("cover", a.coverArt.orEmpty()))
        }
        prefs.edit().putString("hidden_albums", array.toString()).apply()
        _hidden.value = hidden
    }

    private fun read(name: String) = prefs.getString(name, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
    private fun write(name: String, keys: List<String>) = prefs.edit().putString(name, keys.joinToString("\n")).apply()

    companion object {
        const val LIKED = "starred-songs"
    }
}
