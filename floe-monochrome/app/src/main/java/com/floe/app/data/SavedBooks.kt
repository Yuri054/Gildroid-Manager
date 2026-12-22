package com.floe.app.data

import android.content.Context
import com.floe.app.api.Book
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * The audiobooks you've added to Your Library, kept on the phone: the books come from the
 * Internet Archive, not your server, so the server has nowhere to keep them.
 */
class SavedBooks(context: Context) {
    data class Saved(val book: Book, /** When it was added (ms since 1970). */ val at: Long)

    private val prefs = context.getSharedPreferences("saved-books", Context.MODE_PRIVATE)
    private val _books = MutableStateFlow(read())
    /** Every saved book, the latest added first. */
    val books: StateFlow<List<Saved>> = _books.asStateFlow()

    fun has(id: String): Boolean = _books.value.any { it.book.id == id }

    fun add(book: Book) {
        if (has(book.id)) return
        // The description can run long and the book's page loads it fresh, so it isn't kept.
        write(listOf(Saved(book.copy(description = ""), System.currentTimeMillis())) + _books.value)
    }

    /** Books saved (or with null, taken out) on another device, for [Sync]. */
    fun set(changes: Map<String, Saved?>) =
        write((_books.value.filter { it.book.id !in changes } + changes.values.filterNotNull()).sortedByDescending { it.at })

    fun remove(id: String) = write(_books.value.filter { it.book.id != id })

    private fun write(books: List<Saved>) {
        _books.value = books
        prefs.edit().putString("books", JSONArray(books.map { s ->
            JSONObject().put("id", s.book.id).put("title", s.book.title).put("author", s.book.author)
                .put("runtime", s.book.runtime).put("at", s.at)
        }).toString()).apply()
    }

    private fun read(): List<Saved> = runCatching {
        val a = JSONArray(prefs.getString("books", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Saved(Book(o.getString("id"), o.optString("title"), o.optString("author"), o.optString("runtime")), o.optLong("at"))
        }
    }.getOrDefault(emptyList())
}
