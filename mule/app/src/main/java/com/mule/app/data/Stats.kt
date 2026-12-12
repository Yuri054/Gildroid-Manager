package com.mule.app.data

import java.time.LocalDate

/** Practice streaks: a day counts once you've practised for [MIN_SECONDS]. */
data class Stats(val currentStreak: Int, val longestStreak: Int, val todaySeconds: Long) {
    companion object {
        const val MIN_SECONDS = 60L

        fun of(log: Map<LocalDate, Long>, today: LocalDate): Stats {
            val days = log.filterValues { it >= MIN_SECONDS }.keys
            // Forgiving (see Streaks): a missed day or two in a week doesn't end it, and today
            // not done yet isn't missed until the day is over.
            return Stats(Streaks.current(days, today), Streaks.longest(days), log[today] ?: 0L)
        }

        /** "1 h 5 min", "12 min", "40 s". */
        fun duration(seconds: Long): String = when {
            seconds >= 3600 -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
            seconds >= 60 -> "${seconds / 60} min"
            else -> "$seconds s"
        }
    }
}
