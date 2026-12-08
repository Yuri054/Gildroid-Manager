package com.scribidib.app.data

/** A note: anything worth keeping that isn't a day's entry. */
data class Note(
    /** Stable and unique: when it was first made (ms), nudged along if two share a moment. */
    val id: Long,
    val title: String = "",
    val body: String = "",
    val pinned: Boolean = false,
    val createdAt: Long = id,
    val updatedAt: Long = id,
) {
    val isEmpty: Boolean get() = title.isBlank() && body.isBlank()

    /** Whether every word of [query] is in the title or text, ignoring case. */
    fun matches(query: String): Boolean {
        val words = query.lowercase().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val text = (title + "\n" + body).lowercase()
        return words.all { it in text }
    }

    companion object {
        /** Pinned first, then the most recently edited. */
        val order: Comparator<Note> = compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt }
    }
}
