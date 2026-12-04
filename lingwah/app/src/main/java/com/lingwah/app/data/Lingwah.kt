package com.lingwah.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the home screen shows for a course. */
data class CourseSummary(val info: CourseInfo, val counts: Counts, val stats: CourseStats)

/**
 * The app's data: course word lists (from assets), cards and answers (SQLite).
 * Database work runs one job at a time off the main thread.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Lingwah(private val context: Context, val settings: Settings) {
    private val db = LingwahDb(context)
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + io)
    val scheduler = Scheduler()

    private val noteCache = HashMap<String, List<Note>>()

    private val _summaries = MutableStateFlow<List<CourseSummary>?>(null)
    val summaries: StateFlow<List<CourseSummary>?> = _summaries.asStateFlow()

    private val _streak = MutableStateFlow(0)
    val streak: StateFlow<Int> = _streak.asStateFlow()

    fun notes(course: String): List<Note> = synchronized(noteCache) {
        noteCache.getOrPut(course) {
            context.assets.open("courses/$course.tsv").use { Courses.parse(it.readBytes().decodeToString()) }
        }
    }

    /** Recomputes the home screen's numbers. */
    fun refresh() {
        scope.launch {
            val now = System.currentTimeMillis()
            _summaries.value = Courses.all.map { info ->
                val cards = cardsFor(info.code)
                CourseSummary(info, queue(info.code, cards, now).counts(now), stats(info.code, cards, now))
            }
            val days = db.studyTimes().mapTo(HashSet()) { scheduler.day(it) }
            _streak.value = CourseStats.streak(days, scheduler.day(now))
        }
    }

    /** All of a course's cards, creating any that are missing (new words, or the reverse direction). */
    suspend fun cards(course: String): List<Card> = withContext(io) { cardsFor(course) }

    private fun cardsFor(course: String): List<Card> {
        val keys = notes(course).map { it.key }
        db.addMissing(course, keys, reverse = false)
        if (settings.options(course).both) db.addMissing(course, keys, reverse = true)
        val known = keys.toHashSet()
        val both = settings.options(course).both
        // Cards for words no longer in the course, or for the reverse direction when
        // it's off, are kept (with their history) but not studied.
        return db.cards(course).filter { it.noteKey in known && (both || !it.reverse) }
    }

    /** Today's study queue for [course]. */
    suspend fun queue(course: String, now: Long = System.currentTimeMillis()): StudyQueue = withContext(io) {
        queue(course, cardsFor(course), now)
    }

    private fun queue(course: String, cards: List<Card>, now: Long): StudyQueue {
        val today = scheduler.day(now)
        val log = db.log(scheduler.dayStart(today), course)
        val introduced = log.count { it.stateBefore == CardState.NEW }
        val reviewed = log.count { it.stateBefore == CardState.REVIEW }
        val options = settings.options(course)
        val ranks = notes(course).associate { it.key to it.rank }
        return StudyQueue(
            cards = cards,
            rank = { ranks[it] ?: Int.MAX_VALUE },
            now = now,
            scheduler = scheduler,
            newLimit = options.newPerDay + settings.extraNew(course, today) - introduced,
            reviewLimit = options.reviewsPerDay - reviewed,
            studiedToday = log.filter { it.stateBefore != CardState.LEARNING && it.stateBefore != CardState.RELEARNING }
                .mapTo(HashSet()) { it.noteKey },
        )
    }

    private fun stats(course: String, cards: List<Card>, now: Long): CourseStats {
        val today = scheduler.dayStart(scheduler.day(now))
        return CourseStats.of(notes(course), cards, db.log(now - 30 * Scheduler.DAY, course), today)
    }

    suspend fun stats(course: String): CourseStats = withContext(io) {
        stats(course, cardsFor(course), System.currentTimeMillis())
    }

    /** Saves an answer. Returns the log entry's id, for undo. */
    suspend fun answer(before: Card, after: Card, rating: Rating, now: Long, took: Long): Long = withContext(io) {
        db.answer(before, after, rating, now, took)
    }

    suspend fun undo(before: Card, logId: Long) = withContext(io) { db.undo(before, logId) }

    suspend fun setSuspended(card: Card, suspended: Boolean) = withContext(io) { db.update(card.copy(suspended = suspended)) }

    /** Makes a card new again, as if never studied. */
    suspend fun forget(card: Card) = withContext(io) {
        db.update(Card(card.id, card.course, card.noteKey, card.reverse))
    }

    /** Whether anything was studied today. */
    suspend fun studiedToday(now: Long): Boolean = withContext(io) {
        db.log(scheduler.dayStart(scheduler.day(now))).isNotEmpty()
    }

    suspend fun reset(course: String) = withContext(io) { db.reset(course) }
}
