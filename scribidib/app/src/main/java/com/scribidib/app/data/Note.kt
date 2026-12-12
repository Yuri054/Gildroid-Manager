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
    /** Handwriting on the note, as [Ink] strokes; empty if there's none. */
    val ink: String = "",
) {
    val isEmpty: Boolean get() = title.isBlank() && body.isBlank() && ink.isBlank()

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

/** The headings notes are grouped under on the notes page, by when they were last edited. */
object NoteGroups {
    /**
     * "This week" (since Monday), "This month", then the month's name for this year's
     * ("November") and the year for older ones ("2025").
     */
    fun label(updatedAt: Long, today: java.time.LocalDate, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val day = java.time.Instant.ofEpochMilli(updatedAt).atZone(zone).toLocalDate()
        val weekStart = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        return when {
            !day.isBefore(weekStart) -> "This week"
            day.year == today.year && day.month == today.month -> "This month"
            day.year == today.year -> day.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
            else -> day.year.toString()
        }
    }

    /** "Dec 7", or "Dec 7, 2025" for another year. */
    fun date(updatedAt: Long, today: java.time.LocalDate, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val day = java.time.Instant.ofEpochMilli(updatedAt).atZone(zone).toLocalDate()
        val pattern = if (day.year == today.year) "MMM d" else "MMM d, yyyy"
        return day.format(java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.getDefault()))
    }
}
