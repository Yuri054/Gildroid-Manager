package com.floe.app.data

import android.content.Context
import com.floe.app.api.WorldAlbum
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/** Releases you don't have yet and want, newest wanted first: a list to buy from. Kept on the phone. */
class Wanted(context: Context) {
    private val prefs = context.getSharedPreferences("wanted", Context.MODE_PRIVATE)
    private val _albums = MutableStateFlow(read())
    val albums: StateFlow<List<WorldAlbum>> = _albums.asStateFlow()

    fun has(id: String) = _albums.value.any { it.id == id }

    fun toggle(album: WorldAlbum) = save(if (has(album.id)) _albums.value.filter { it.id != album.id } else listOf(album) + _albums.value)

    private fun read(): List<WorldAlbum> = runCatching {
        val a = JSONArray(prefs.getString("albums", "[]"))
        (0 until a.length()).map { WorldAlbum.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun save(list: List<WorldAlbum>) {
        prefs.edit().putString("albums", JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()).apply()
        _albums.value = list
    }
}
