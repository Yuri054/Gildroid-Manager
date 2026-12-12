package com.scribidib.app.data

import java.time.LocalDate

/**
 * Forgiving streaks: a streak only ends when you miss more than [ALLOWED_MISSES] days in any
 * seven, so a missed day or a weekend off doesn't reset it. Only the days you did something
 * count towards it, and a day not done yet doesn't count as missed until it's over.
 */
object Streaks {
    const val ALLOWED_MISSES = 2
    private const val WINDOW = 7L

    /** The streak running up to [today] (epoch days), or 0 if it has ended. */
    fun current(days: Set<Long>, today: Long): Int {
        if (days.isEmpty()) return 0
        val end = if (today in days) today else today - 1
        return runTo(days, end, days.min())
    }

    /** The longest streak ever. */
    fun longest(days: Set<Long>): Int {
        if (days.isEmpty()) return 0
        val first = days.min()
        return days.maxOf { runTo(days, it, first) }
    }

    fun current(days: Collection<LocalDate>, today: LocalDate): Int =
        current(days.mapTo(HashSet()) { it.toEpochDay() }, today.toEpochDay())

    fun longest(days: Collection<LocalDate>): Int = longest(days.mapTo(HashSet()) { it.toEpochDay() })

    /** The days done in the streak that ends on [end], walking back until it breaks. */
    private fun runTo(days: Set<Long>, end: Long, first: Long): Int {
        var n = 0
        val misses = ArrayDeque<Long>()
        var d = end
        while (d >= first) {
            if (d in days) {
                n++
            } else {
                misses.addLast(d)
                while (misses.first() > d + WINDOW - 1) misses.removeFirst()
                if (misses.size > ALLOWED_MISSES) break
            }
            d--
        }
        return n
    }
}
