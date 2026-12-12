package com.scribidib.app.data

import androidx.compose.runtime.Immutable
import java.time.LocalDate

@Immutable
data class Stats(
    /** Days written in the streak running up to today: forgiving, see [Streaks]. */
    val currentStreak: Int,
    val longestStreak: Int,
    val entries: Int,
    val words: Int,
    val entriesThisYear: Int,
) {
    companion object {
        /** [days] in any order, without duplicates. */
        fun of(summaries: List<EntrySummary>, today: LocalDate): Stats {
            val days = summaries.mapTo(HashSet()) { it.day.toEpochDay() }
            return Stats(
                currentStreak = Streaks.current(days, today.toEpochDay()),
                longestStreak = Streaks.longest(days),
                entries = days.size,
                words = summaries.sumOf { it.words },
                entriesThisYear = summaries.count { it.day.year == today.year },
            )
        }
    }
}
