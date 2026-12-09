package com.mule.app.data

import java.time.LocalDate

/** Practice streaks: a day counts once you've practised for [MIN_SECONDS]. */
data class Stats(val currentStreak: Int, val longestStreak: Int, val todaySeconds: Long) {
    companion object {
        const val MIN_SECONDS = 60L

        fun of(log: Map<LocalDate, Long>, today: LocalDate): Stats {
            val days = log.filterValues { it >= MIN_SECONDS }.keys
            // Today not done yet doesn't break the streak until the day is over.
            var day = if (today in days) today else today.minusDays(1)
            var current = 0
            while (day in days) {
                current++
                day = day.minusDays(1)
            }
            var longest = 0
            var run = 0
            var previous: LocalDate? = null
            for (d in days.sorted()) {
                run = if (previous != null && d == previous.plusDays(1)) run + 1 else 1
                longest = maxOf(longest, run)
                previous = d
            }
            return Stats(current, longest, log[today] ?: 0L)
        }

        /** "1 h 5 min", "12 min", "40 s". */
        fun duration(seconds: Long): String = when {
            seconds >= 3600 -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
            seconds >= 60 -> "${seconds / 60} min"
            else -> "$seconds s"
        }
    }
}
