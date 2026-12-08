package com.lingwah.app.ui.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import com.lingwah.app.data.Card
import com.lingwah.app.data.Check
import com.lingwah.app.data.Exercise
import com.lingwah.app.data.Exercises
import com.lingwah.app.data.Lingwah
import com.lingwah.app.data.Note
import com.lingwah.app.data.Path
import com.lingwah.app.data.StudyQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class SessionKind { LESSON, REVIEW, PRACTICE }

/** How a session went, for the results screen. */
data class SessionResult(val kind: SessionKind, val xp: Int, val accuracy: Int, val millis: Long, val perfect: Boolean)

/**
 * One lesson, review or practice round, from first exercise to results. It lives
 * outside the screen (see [com.lingwah.app.LingwahApp.session]) so turning the phone
 * doesn't lose it.
 *
 * A lesson teaches new words and, at the end, starts each one's Anki schedule. A
 * review asks about the words Anki says are due, turning each answer into a rating
 * (wrong is Again, slow or nearly right is Hard, and so on). Practice changes nothing.
 */
@Stable
class Session private constructor(
    val route: String,
    val kind: SessionKind,
    val course: String,
    private val lingwah: Lingwah,
    private val words: List<Note>,
    private val pool: List<Note>,
    private var canListen: Boolean,
    private val queue: StudyQueue?,
    private val byKey: Map<String, Note>,
    planned: List<Exercise>,
    private val reviewTotal: Int,
) {
    private val random = Random(System.nanoTime())
    // Not tied to the screen: saving must finish even if the session is closed at once.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val started = System.currentTimeMillis()

    private val exercises = mutableStateListOf<Exercise>().apply { addAll(planned) }
    private val plannedCount = planned.size

    var index by mutableIntStateOf(0)
        private set

    /** The review card being asked about. */
    private var card: Card? = null
    private var reviewExercise by mutableStateOf<Exercise?>(null)

    val current: Exercise?
        get() = if (kind == SessionKind.REVIEW) reviewExercise else exercises.getOrNull(index)

    /** Bumps for each new exercise, so the screen can reset per-exercise things (focus, timers). */
    var step by mutableIntStateOf(0)
        private set

    var selected by mutableStateOf<String?>(null)
    var typed by mutableStateOf(TextFieldValue(""))

    /** Set once the answer is checked; null while answering. */
    var checked by mutableStateOf<Check?>(null)
        private set

    // Match: which words are paired off, and the word or meaning picked first.
    val matched = mutableStateListOf<String>()
    var pickedWord by mutableStateOf<String?>(null)
    var pickedMeaning by mutableStateOf<String?>(null)
    var mismatch by mutableStateOf<Pair<String, String>?>(null)
    private var matchMistakes = 0

    private var passed by mutableIntStateOf(0)
    private var attempts = 0
    private var rightAnswers = 0
    private val missed = HashSet<String>()
    private var shownAt = System.currentTimeMillis()

    var result by mutableStateOf<SessionResult?>(null)
        private set

    val progress: Float
        get() = when {
            result != null -> 1f
            kind == SessionKind.REVIEW -> passed / reviewTotal.coerceAtLeast(1).toFloat()
            else -> passed / plannedCount.coerceAtLeast(1).toFloat()
        }

    /** In a row, right first time: shown as encouragement. */
    var combo by mutableIntStateOf(0)
        private set

    val canCheck: Boolean
        get() = when (val ex = current) {
            null -> false
            is Exercise.Intro -> true
            is Exercise.Type -> typed.text.isNotBlank()
            is Exercise.Match -> matched.size == ex.notes.size
            else -> selected != null
        }

    init {
        if (kind == SessionKind.REVIEW) nextReview() else fixListen()
    }

    /** Checks the answer, or moves on after an intro. */
    fun check() {
        val ex = current ?: return
        if (checked != null) return
        if (ex is Exercise.Intro) {
            passed++
            advance()
            return
        }
        val took = System.currentTimeMillis() - shownAt
        val check = when (ex) {
            is Exercise.ChooseMeaning -> if (selected == ex.note.meaning) Check.RIGHT else Check.WRONG
            is Exercise.ChooseWord -> if (selected == ex.note.word) Check.RIGHT else Check.WRONG
            is Exercise.Listen -> if (selected == ex.note.word) Check.RIGHT else Check.WRONG
            is Exercise.Type -> Exercises.check(typed.text, ex.note)
            is Exercise.Match -> if (matchMistakes == 0) Check.RIGHT else Check.ALMOST
            is Exercise.Intro -> Check.RIGHT
        }
        checked = check
        attempts++
        if (check != Check.WRONG) {
            rightAnswers++
            passed++
            combo++
        } else {
            combo = 0
            missed += ex.note.key
        }
        when (kind) {
            SessionKind.REVIEW -> {
                val before = card ?: return
                val rating = Exercises.rating(ex, check, took, before)
                val now = System.currentTimeMillis()
                val after = lingwah.scheduler.answer(before, rating, now)
                queue?.answered(before, after)
                scope.launch { lingwah.answer(before, after, rating, now, took) }
            }
            else -> if (check == Check.WRONG) again(ex)?.let { exercises += it }
        }
    }

    /** After the feedback: on to the next exercise, or the results. */
    fun next() {
        if (checked == null) return
        advance()
    }

    /** The phone can't speak this language: listening exercises become reading ones. */
    fun cantListen() {
        if (!canListen) return
        canListen = false
        if (kind == SessionKind.REVIEW) {
            (reviewExercise as? Exercise.Listen)?.let { reviewExercise = Exercises.chooseWord(it.note, pool, random) }
        } else {
            fixListen()
        }
        selected = null
        // A new exercise on screen.
        step++
        shownAt = System.currentTimeMillis()
    }

    fun tapWord(key: String) {
        if (key in matched) return
        pickedWord = key
        tryMatch()
    }

    fun tapMeaning(meaning: String) {
        val ex = current as? Exercise.Match ?: return
        if (ex.notes.any { it.meaning == meaning && it.key in matched }) return
        pickedMeaning = meaning
        tryMatch()
    }

    fun clearMismatch() {
        mismatch = null
    }

    private fun tryMatch() {
        val ex = current as? Exercise.Match ?: return
        val w = pickedWord ?: return
        val m = pickedMeaning ?: return
        val note = ex.notes.first { it.key == w }
        if (note.meaning == m) {
            matched += w
        } else {
            matchMistakes++
            missed += w
            mismatch = w to m
        }
        pickedWord = null
        pickedMeaning = null
    }

    private fun advance() {
        checked = null
        selected = null
        typed = TextFieldValue("")
        matched.clear()
        pickedWord = null
        pickedMeaning = null
        mismatch = null
        matchMistakes = 0
        if (kind == SessionKind.REVIEW) {
            nextReview()
        } else {
            index++
            fixListen()
            if (index >= exercises.size) finish()
        }
        step++
        shownAt = System.currentTimeMillis()
    }

    private fun nextReview() {
        val now = System.currentTimeMillis()
        val next = if (attempts >= REVIEW_CAP) null else queue?.next(now)
        val note = next?.let { byKey[it.noteKey] }
        if (next == null || note == null) {
            card = null
            reviewExercise = null
            finish()
            return
        }
        card = next
        reviewExercise = Exercises.review(note, next, pool, random, canListen)
    }

    private fun fixListen() {
        val ex = exercises.getOrNull(index)
        if (!canListen && ex is Exercise.Listen) exercises[index] = Exercises.chooseWord(ex.note, pool, random)
    }

    /** The same kind of question about the same word, with the options shuffled, for later. */
    private fun again(ex: Exercise): Exercise? = when (ex) {
        is Exercise.ChooseMeaning -> Exercises.chooseMeaning(ex.note, pool, random)
        is Exercise.ChooseWord -> Exercises.chooseWord(ex.note, pool, random)
        is Exercise.Listen -> Exercises.listen(ex.note, pool, random)
        is Exercise.Type -> Exercise.Type(ex.note)
        is Exercise.Match, is Exercise.Intro -> null
    }

    private fun finish() {
        if (result != null) return
        val took = System.currentTimeMillis() - started
        val perfect = missed.isEmpty() && attempts > 0
        val xp = when (kind) {
            SessionKind.LESSON -> LESSON_XP + if (perfect) PERFECT_BONUS else 0
            SessionKind.PRACTICE -> PRACTICE_XP
            SessionKind.REVIEW -> rightAnswers
        }
        result = SessionResult(
            kind = kind,
            xp = xp,
            accuracy = if (attempts == 0) 100 else rightAnswers * 100 / attempts,
            millis = took,
            perfect = perfect,
        )
        scope.launch {
            when (kind) {
                SessionKind.LESSON -> lingwah.finishLesson(course, words, missed, xp, took)
                else -> lingwah.addXp(course, xp)
            }
        }
    }

    /** Leaving early: the answers already given are kept, so the home screen updates. */
    fun quit() {
        if (result == null) lingwah.refresh()
    }

    companion object {
        const val LESSON_XP = 10
        const val PERFECT_BONUS = 5
        const val PRACTICE_XP = 5
        const val REVIEW_CAP = 20

        /** A session for [route]: "lesson/de/3", "practice/de/3" or "review/de". */
        suspend fun start(route: String, lingwah: Lingwah, canListen: Boolean): Session? {
            val parts = route.split('/')
            val kind = when (parts.getOrNull(0)) {
                "lesson" -> SessionKind.LESSON
                "practice" -> SessionKind.PRACTICE
                "review" -> SessionKind.REVIEW
                else -> return null
            }
            val course = parts.getOrNull(1) ?: return null
            val notes = lingwah.notes(course)
            val random = Random(System.nanoTime())
            val byKey = notes.associateBy { it.key }
            if (kind == SessionKind.REVIEW) {
                val queue = lingwah.queue(course)
                val counts = queue.counts(System.currentTimeMillis())
                val known = lingwah.cards(course).filter { it.state != com.lingwah.app.data.CardState.NEW }
                    .mapNotNull { byKey[it.noteKey] }
                return Session(
                    route, kind, course, lingwah,
                    words = emptyList(),
                    pool = known.takeIf { it.size >= 12 } ?: notes.take(60),
                    canListen = canListen,
                    queue = queue,
                    byKey = byKey,
                    planned = emptyList(),
                    reviewTotal = minOf(REVIEW_CAP, (counts.learning + counts.review).coerceAtLeast(1)),
                )
            }
            val lesson = parts.getOrNull(2)?.toIntOrNull() ?: return null
            val words = notes.chunked(Path.WORDS_PER_LESSON).getOrNull(lesson) ?: return null
            // Wrong options come from words met so far, with some company early on.
            val pool = notes.take(maxOf((lesson + 1) * Path.WORDS_PER_LESSON, 30))
            val planned = if (kind == SessionKind.LESSON) {
                Exercises.lesson(words, pool, random, canListen)
            } else {
                Exercises.practice(words, pool, random, canListen)
            }
            return Session(route, kind, course, lingwah, words, pool, canListen, null, byKey, planned, 0)
        }
    }
}
