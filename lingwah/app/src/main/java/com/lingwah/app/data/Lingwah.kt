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

/** Today at a glance, across courses. */
@androidx.compose.runtime.Immutable
data class Today(val xp: Int = 0, val streak: Int = 0, val totalXp: Int = 0, val studied: Boolean = false)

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

    private val _today = MutableStateFlow(Today())
    /** XP today, the streak and all-time XP. */
    val today: StateFlow<Today> = _today.asStateFlow()

    private val _version = MutableStateFlow(0)
    /** Goes up whenever anything is studied, so screens reload. */
    val version: StateFlow<Int> = _version.asStateFlow()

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
            val days = (db.studyTimes() + db.xpTimes()).mapTo(HashSet()) { scheduler.day(it) }
            _today.value = Today(
                xp = db.xpSince(scheduler.dayStart(scheduler.day(now))),
                streak = CourseStats.streak(days, scheduler.day(now)),
                totalXp = db.xpSince(0),
                studied = scheduler.day(now) in days,
            )
            _version.value++
        }
    }

    /** All of a course's cards, creating any that are missing (new words, or the reverse direction). */
    suspend fun cards(course: String): List<Card> = withContext(io) { cardsFor(course) }

    private fun cardsFor(course: String): List<Card> {
        val keys = notes(course).map { it.key }
        db.addMissing(course, keys, reverse = false)
        val known = keys.toHashSet()
        // One card per word: the exercises practise both directions. Reverse cards from
        // older versions, and cards for words no longer in the course, are kept (with
        // their history) but not studied.
        return db.cards(course).filter { it.noteKey in known && !it.reverse }
    }

    /** The course's lessons, and which are done. */
    suspend fun path(course: String): List<PathUnit> = withContext(io) {
        val started = cardsFor(course).filter { it.state != CardState.NEW }.mapTo(HashSet()) { it.noteKey }
        Path.build(notes(course), started)
    }

    /**
     * Finishes a lesson: each of its new words starts its Anki learning steps, from
     * the first step if it was got wrong, the second if not. Words already started
     * (a lesson done again) keep their schedule.
     */
    suspend fun finishLesson(course: String, words: List<Note>, missed: Set<String>, xp: Int, took: Long) = withContext(io) {
        val now = System.currentTimeMillis()
        val keys = words.mapTo(HashSet()) { it.key }
        for (card in cardsFor(course).filter { it.noteKey in keys && it.state == CardState.NEW }) {
            val rating = if (card.noteKey in missed) Rating.AGAIN else Rating.GOOD
            db.answer(card, scheduler.answer(card, rating, now), rating, now, took / words.size.coerceAtLeast(1))
        }
        db.addXp(course, xp, now)
        refresh()
    }

    suspend fun addXp(course: String, xp: Int) = withContext(io) {
        if (xp > 0) db.addXp(course, xp, System.currentTimeMillis())
        refresh()
    }

    /** Today's study queue for [course]. */
    suspend fun queue(course: String, now: Long = System.currentTimeMillis()): StudyQueue = withContext(io) {
        queue(course, cardsFor(course), now)
    }

    private fun queue(course: String, cards: List<Card>, now: Long): StudyQueue {
        val today = scheduler.day(now)
        val log = db.log(scheduler.dayStart(today), course)
        val reviewed = log.count { it.stateBefore == CardState.REVIEW }
        val options = settings.options(course)
        val ranks = notes(course).associate { it.key to it.rank }
        return StudyQueue(
            cards = cards,
            rank = { ranks[it] ?: Int.MAX_VALUE },
            now = now,
            scheduler = scheduler,
            // New words come from lessons, not from reviews.
            newLimit = 0,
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
        val start = scheduler.dayStart(scheduler.day(now))
        db.log(start).isNotEmpty() || db.xpSince(start) > 0
    }

    suspend fun reset(course: String) = withContext(io) { db.reset(course) }

    // ---- Backup ---------------------------------------------------------------

    /** Writes every card, answer and XP, and the settings, as JSON. */
    suspend fun writeBackup(out: java.io.OutputStream) = withContext(io) {
        val sql = db.writableDatabase
        val backup = BackupFile(
            format = BACKUP_FORMAT,
            schema = sql.version,
            created = System.currentTimeMillis(),
            tables = BACKUP_TABLES.associateWith { BackupFile.dumpTable(sql, it) },
            prefs = mapOf("settings" to BackupFile.dumpPrefs(context.getSharedPreferences("settings", Context.MODE_PRIVATE)) { true }),
        )
        out.bufferedWriter().use { it.write(backup.toJson()) }
    }

    /**
     * Replaces all progress and settings with a backup from [writeBackup]. Throws
     * IllegalArgumentException for other files. The app needs restarting afterwards.
     */
    suspend fun restoreBackup(input: java.io.InputStream) = withContext(io) {
        val backup = BackupFile.parse(input.bufferedReader().use { it.readText() }, BACKUP_FORMAT, "This file isn't a Lingwah backup.")
        val sql = db.writableDatabase
        require(backup.schema <= sql.version) { "This backup is from a newer Lingwah. Update the app first." }
        BackupFile.restoreTables(sql, BACKUP_TABLES, backup)
        BackupFile.restorePrefs(context.getSharedPreferences("settings", Context.MODE_PRIVATE), backup.prefs["settings"]) { true }
        synchronized(noteCache) { noteCache.clear() }
    }

    companion object {
        const val BACKUP_FORMAT = "lingwah-backup"
        val BACKUP_TABLES = listOf("cards", "revlog", "xp")
    }
}
