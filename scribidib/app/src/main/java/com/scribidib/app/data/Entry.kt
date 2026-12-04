package com.scribidib.app.data

import androidx.compose.runtime.Immutable
import java.time.LocalDate

/** How the day felt, from 1 (awful) to 5 (great). */
enum class Mood(val value: Int, val label: String) {
    AWFUL(1, "Awful"), BAD(2, "Bad"), OKAY(3, "Okay"), GOOD(4, "Good"), GREAT(5, "Great");

    companion object {
        fun of(value: Int?): Mood? = entries.firstOrNull { it.value == value }
    }
}

/** One day's journal entry. There is at most one per day. */
@Immutable
data class Entry(
    val day: LocalDate,
    /** The prompt this entry answers, or null when written freely. */
    val prompt: String?,
    val body: String,
    val mood: Mood?,
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long,
    /** File names in [Photos], in the order they were added: pages of a paper journal, or any picture. */
    val photos: List<String> = emptyList(),
    /** The Word Nerd word suggested for this day, kept so it stays the same. */
    val word: WordToUse? = null,
) {
    /** An entry with nothing in it is deleted rather than saved. */
    val isEmpty: Boolean get() = body.isBlank() && mood == null && tags.isEmpty() && photos.isEmpty()
    val words: Int get() = countWords(body)
}

/** What lists and the calendar need, without the full text. */
@Immutable
data class EntrySummary(
    val day: LocalDate,
    val prompt: String?,
    val preview: String,
    val mood: Mood?,
    val tags: List<String>,
    val words: Int,
    val photos: List<String> = emptyList(),
)

fun countWords(text: String): Int {
    var count = 0
    var inWord = false
    for (c in text) {
        if (c.isLetterOrDigit() || c == '\'' || c == '’') {
            if (!inWord) count++
            inWord = true
        } else {
            inWord = false
        }
    }
    return count
}

/** Tags are kept trimmed, without a leading '#', and unique ignoring case. */
fun normalizeTags(tags: List<String>): List<String> {
    val seen = HashSet<String>()
    return tags.map { it.trim().removePrefix("#").trim() }
        .filter { it.isNotEmpty() && seen.add(it.lowercase()) }
}
