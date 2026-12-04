package com.scribidib.app.data

import androidx.compose.runtime.Immutable
import java.time.LocalDate

@Immutable
data class Stats(
    /** Days in a row up to today, or up to yesterday if today isn't written yet. */
    val currentStreak: Int,
    val longestStreak: Int,
    val entries: Int,
    val words: Int,
    val entriesThisYear: Int,
) {
    companion object {
        /** [days] in any order, without duplicates. */
        fun of(summaries: List<EntrySummary>, today: LocalDate): Stats {
            val days = summaries.map { it.day.toEpochDay() }.toSortedSet()
            var longest = 0
            var run = 0
            var previous: Long? = null
            for (d in days) {
                run = if (previous != null && d == previous + 1) run + 1 else 1
                longest = maxOf(longest, run)
                previous = d
            }
            val t = today.toEpochDay()
            var current = 0
            var cursor = if (t in days) t else t - 1
            while (cursor in days) {
                current++
                cursor--
            }
            return Stats(
                currentStreak = current,
                longestStreak = longest,
                entries = days.size,
                words = summaries.sumOf { it.words },
                entriesThisYear = summaries.count { it.day.year == today.year },
            )
        }
    }
}
