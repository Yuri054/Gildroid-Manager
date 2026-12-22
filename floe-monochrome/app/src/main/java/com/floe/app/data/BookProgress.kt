package com.floe.app.data

import android.content.Context
import com.floe.app.api.Audiobooks
import com.floe.app.api.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Where you are in each audiobook, kept on the phone: the chapter and how far into it, so a
 * book carries on where you stopped, and Home's Audiobooks can list what you're listening to.
 */
class BookProgress(context: Context) {
    data class Place(
        val bookId: String,
        val title: String,
        val author: String,
        /** The chapter's place in the book, from 0. */
        val chapter: Int,
        /** The chapter's song id. */
        val songId: String,
        val positionMs: Long,
        /** When you last listened (ms since 1970). */
        val at: Long,
        /** Whether you've heard it to the end. */
        val finished: Boolean = false,
    )

    private val prefs = context.getSharedPreferences("books", Context.MODE_PRIVATE)
    private val _places = MutableStateFlow(read())
    /** Every book you've started, the latest listened to first. */
    val places: StateFlow<List<Place>> = _places.asStateFlow()

    fun of(bookId: String): Place? = _places.value.firstOrNull { it.bookId == bookId }

    /** Notes that [song], a chapter, is at [positionMs]; [ended] when the book's last chapter is done. */
    fun note(song: Song, positionMs: Long, ended: Boolean = false) {
        if (!Audiobooks.isBook(song.id)) return
        val place = Place(
            bookId = Audiobooks.bookOf(song.id),
            title = song.album,
            author = song.artist,
            chapter = ((song.track ?: 1) - 1).coerceAtLeast(0),
            songId = song.id,
            positionMs = positionMs.coerceAtLeast(0),
            at = System.currentTimeMillis(),
            finished = ended,
        )
        write(listOf(place) + _places.value.filter { it.bookId != place.bookId })
    }

    /** Places from another device (null: forgotten there), by book, for [Sync]. */
    fun set(changes: Map<String, Place?>) =
        write((_places.value.filter { it.bookId !in changes } + changes.values.filterNotNull()).sortedByDescending { it.at })

    /** Forgets [bookId]: it starts again from the beginning. */
    fun forget(bookId: String) = write(_places.value.filter { it.bookId != bookId })

    private fun write(places: List<Place>) {
        val kept = places.take(50)
        _places.value = kept
        prefs.edit().putString("places", org.json.JSONArray(kept.map { p ->
            JSONObject().put("book", p.bookId).put("title", p.title).put("author", p.author).put("chapter", p.chapter)
                .put("song", p.songId).put("ms", p.positionMs).put("at", p.at).put("finished", p.finished)
        }).toString()).apply()
    }

    private fun read(): List<Place> = runCatching {
        val a = org.json.JSONArray(prefs.getString("places", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Place(o.getString("book"), o.optString("title"), o.optString("author"), o.optInt("chapter"), o.optString("song"), o.optLong("ms"), o.optLong("at"), o.optBoolean("finished"))
        }
    }.getOrDefault(emptyList())
}
