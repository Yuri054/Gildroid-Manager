package com.floe.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How you've arranged Your Library, kept on this phone: the sort you chose, the order you dragged
 * things into, and what you've pinned to the top. Things are named by their library keys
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

    private fun read(name: String) = prefs.getString(name, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
    private fun write(name: String, keys: List<String>) = prefs.edit().putString(name, keys.joinToString("\n")).apply()

    companion object {
        const val LIKED = "starred-songs"
    }
}
