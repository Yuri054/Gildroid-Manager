package com.lingwah.app.data

import androidx.compose.runtime.Immutable

@Immutable
data class Counts(val new: Int, val learning: Int, val review: Int) {
    val total get() = new + learning + review
}

/**
 * Today's cards for one course, in the order to study them, as Anki does:
 * learning cards as soon as they're due, then reviews with new cards mixed in
 * evenly, then learning cards due within the next [learnAheadMillis] if nothing
 * else is left. A word's two directions are never both studied on the same day.
 */
class StudyQueue(
    cards: List<Card>,
    rank: (String) -> Int,
    now: Long,
    private val scheduler: Scheduler,
    newLimit: Int,
    reviewLimit: Int,
    /** Notes already studied today, so their other direction waits until tomorrow. */
    studiedToday: Set<String>,
    private val learnAheadMillis: Long = 20 * Scheduler.MINUTE,
) {
    private val endOfToday = scheduler.dayStart(scheduler.day(now).plusDays(1))
    private val learning = cards.filter { it.isLearning && !it.suspended }.sortedBy { it.due }.toMutableList()
    private val reviews = cards
        .filter { it.state == CardState.REVIEW && !it.suspended && it.due < endOfToday && it.noteKey !in studiedToday }
        .sortedWith(compareBy({ it.due }, { it.id }))
        .distinctBy { it.noteKey }
        .take(reviewLimit.coerceAtLeast(0))
        .toMutableList()
    private val news = cards
        .filter { it.state == CardState.NEW && !it.suspended && it.noteKey !in studiedToday }
        .filter { c -> reviews.none { it.noteKey == c.noteKey } }
        .sortedWith(compareBy({ rank(it.noteKey) }, { it.reverse }))
        .distinctBy { it.noteKey }
        .take(newLimit.coerceAtLeast(0))
        .toMutableList()

    /** Show a new card after about this many reviews, to spread them through the session. */
    private val newEvery = if (news.isEmpty()) Int.MAX_VALUE else maxOf(1, reviews.size / news.size)
    private var sinceNew = newEvery

    fun counts(now: Long): Counts = Counts(
        new = news.size,
        learning = learning.count { it.due < endOfToday },
        review = reviews.size,
    )

    /** The next card to study at [now], or null when there's nothing left right now. */
    fun next(now: Long): Card? {
        learning.firstOrNull { it.due <= now }?.let { return it }
        val pickNew = news.isNotEmpty() && (reviews.isEmpty() || sinceNew >= newEvery)
        if (pickNew) return news.first()
        reviews.firstOrNull()?.let { return it }
        return learning.firstOrNull { it.due <= now + learnAheadMillis }
    }

    /** When the next learning card is due later today, if one is. */
    fun nextLearningDue(): Long? = learning.firstOrNull { it.due < endOfToday }?.due

    /** Updates the queue after [old] was answered and became [updated]. */
    fun answered(old: Card, updated: Card) {
        val wasNew = news.removeAll { it.id == old.id }
        if (wasNew) sinceNew = 0 else if (reviews.removeAll { it.id == old.id }) sinceNew++
        learning.removeAll { it.id == old.id }
        // Its other direction waits for another day.
        news.removeAll { it.noteKey == old.noteKey }
        reviews.removeAll { it.noteKey == old.noteKey }
        if (updated.isLearning && updated.due < endOfToday) {
            val i = learning.indexOfFirst { it.due > updated.due }
            if (i < 0) learning.add(updated) else learning.add(i, updated)
        }
    }

    fun isEmpty() = learning.none { it.due < endOfToday } && news.isEmpty() && reviews.isEmpty()
}
