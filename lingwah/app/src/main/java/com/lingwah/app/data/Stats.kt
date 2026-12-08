package com.lingwah.app.data

import androidx.compose.runtime.Immutable
import java.time.LocalDate

@Immutable
data class CourseStats(
    val total: Int,
    /** Words started (any direction seen at least once). */
    val learned: Int,
    /** Words whose cards are all at 21 days or more. */
    val mature: Int,
    val reviewsToday: Int,
    /** Share of reviews in the last 30 days answered without "Again". */
    val retention: Double?,
) {
    companion object {
        fun of(notes: List<Note>, cards: List<Card>, log30: List<LogEntry>, today: Long): CourseStats {
            val byNote = cards.groupBy { it.noteKey }
            val keys = notes.map { it.key }
            val started = keys.count { k -> byNote[k].orEmpty().any { it.state != CardState.NEW } }
            val mature = keys.count { k ->
                val cs = byNote[k].orEmpty().filter { !it.suspended }
                cs.isNotEmpty() && cs.all { it.isMature }
            }
            val reviews = log30.filter { it.stateBefore == CardState.REVIEW }
            return CourseStats(
                total = notes.size,
                learned = started,
                mature = mature,
                reviewsToday = log30.count { it.time >= today },
                retention = if (reviews.size < 10) null else reviews.count { it.rating != Rating.AGAIN } / reviews.size.toDouble(),
            )
        }

        /** The most days in a row ever studied. */
        fun longestStreak(studyDays: Set<LocalDate>): Int {
            var longest = 0
            for (day in studyDays) {
                if (day.minusDays(1) in studyDays) continue // not the start of a run
                var n = 0
                var d = day
                while (d in studyDays) { n++; d = d.plusDays(1) }
                longest = maxOf(longest, n)
            }
            return longest
        }

        /** Days in a row with any study, up to today (or yesterday, if not yet today). */
        fun streak(studyDays: Set<LocalDate>, today: LocalDate): Int {
            var day = if (today in studyDays) today else today.minusDays(1)
            var n = 0
            while (day in studyDays) {
                n++
                day = day.minusDays(1)
            }
            return n
        }
    }
}
