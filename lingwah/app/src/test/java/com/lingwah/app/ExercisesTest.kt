package com.lingwah.app

import com.lingwah.app.data.Card
import com.lingwah.app.data.CardState
import com.lingwah.app.data.Check
import com.lingwah.app.data.Courses
import com.lingwah.app.data.Exercise
import com.lingwah.app.data.Exercises
import com.lingwah.app.data.LessonState
import com.lingwah.app.data.Note
import com.lingwah.app.data.Path
import com.lingwah.app.data.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class ExercisesTest {
    private fun course(code: String) = Courses.parse(File("src/main/assets/courses/$code.tsv").readText())
    private fun note(word: String, meaning: String, pos: String = "n") = Note(0, word, meaning, pos, "")

    // ---- The path ----

    @Test
    fun pathMarksDoneCurrentAndLocked() {
        val notes = course("de")
        val first = notes.take(Path.WORDS_PER_LESSON).map { it.key }.toSet()
        val units = Path.build(notes, first)
        val lessons = units.flatMap { it.lessons }
        assertEquals((notes.size + Path.WORDS_PER_LESSON - 1) / Path.WORDS_PER_LESSON, lessons.size)
        assertEquals(LessonState.DONE, lessons[0].state)
        assertEquals(LessonState.CURRENT, lessons[1].state)
        assertTrue(lessons.drop(2).all { it.state == LessonState.LOCKED })
        assertEquals(1, lessons.count { it.state == LessonState.CURRENT })
        assertTrue(units.all { it.lessons.size <= Path.LESSONS_PER_UNIT })
        assertEquals(notes, lessons.flatMap { it.notes })
    }

    @Test
    fun pathStartsAtTheFirstLesson() {
        val lessons = Path.build(course("fr"), emptySet()).flatMap { it.lessons }
        assertEquals(LessonState.CURRENT, lessons[0].state)
        assertTrue(lessons.drop(1).all { it.state == LessonState.LOCKED })
    }

    @Test
    fun bareWords() {
        assertEquals("Tisch", Path.bare("der Tisch"))
        assertEquals("eau", Path.bare("l'eau"))
        assertEquals("gehen", Path.bare("gehen"))
    }

    // ---- Exercises ----

    @Test
    fun everyOptionSetHasExactlyOneRightAnswer() {
        for (code in listOf("de", "fr")) {
            val notes = course(code)
            for (seed in 0 until 5) {
                val random = Random(seed)
                for ((i, words) in notes.chunked(Path.WORDS_PER_LESSON).withIndex()) {
                    val pool = notes.take(maxOf((i + 1) * Path.WORDS_PER_LESSON, 30))
                    for (ex in Exercises.lesson(words, pool, random, canListen = true)) {
                        when (ex) {
                            is Exercise.ChooseMeaning ->
                                checkOptions(ex.options, ex.note.meaning, pool.filter { it.word == ex.note.word }.map { it.meaning })
                            is Exercise.ChooseWord ->
                                checkOptions(ex.options, ex.note.word, pool.filter { it.meaning == ex.note.meaning }.map { it.word })
                            is Exercise.Listen ->
                                checkOptions(ex.options, ex.note.word, pool.filter { it.meaning == ex.note.meaning }.map { it.word })
                            is Exercise.Match -> {
                                assertEquals(ex.notes.size, ex.notes.map { it.word }.toSet().size)
                                assertEquals(ex.notes.map { it.meaning }.toSet(), ex.meanings.toSet())
                                assertEquals(ex.meanings.size, ex.meanings.toSet().size)
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }

    /** Four different options, one right, and none that would also be right ([alsoRight]). */
    private fun checkOptions(options: List<String>, right: String, alsoRight: List<String>) {
        assertEquals(4, options.size)
        assertEquals(options.toString(), 4, options.toSet().size)
        assertEquals(1, options.count { it == right })
        assertTrue(options.toString(), options.none { it != right && it in alsoRight })
    }

    @Test
    fun aLessonIntroducesEveryWordBeforeAskingAboutIt() {
        val notes = course("de")
        val words = notes.take(6)
        val ex = Exercises.lesson(words, notes.take(30), Random(1), canListen = false)
        for (w in words) {
            val intro = ex.indexOfFirst { it is Exercise.Intro && it.note == w }
            val asked = ex.indexOfFirst { it.isQuestion && (it.note == w || (it is Exercise.Match && w in it.notes)) }
            assertTrue(intro in 0 until asked)
            // Recalled at least once after the match.
            assertTrue(ex.any { (it is Exercise.ChooseWord || it is Exercise.Type) && it.note == w })
        }
        assertTrue(ex.none { it is Exercise.Listen })
        assertNotNull(ex.firstOrNull { it is Exercise.Match })
    }

    @Test
    fun matchNeedsThreeDistinctPairs() {
        val a = note("der Hund", "dog")
        assertNull(Exercises.match(listOf(a, a.copy(word = "der Köter"), note("die Katze", "cat")), Random(0)))
        assertNotNull(Exercises.match(listOf(a, note("die Katze", "cat"), note("das Haus", "house")), Random(0)))
    }

    @Test
    fun typedAnswers() {
        val tisch = note("der Tisch", "table")
        assertEquals(Check.RIGHT, Exercises.check("der Tisch", tisch))
        assertEquals(Check.RIGHT, Exercises.check("  der   Tisch. ", tisch))
        assertEquals(Check.ALMOST, Exercises.check("der tisch", tisch))
        assertEquals(Check.ALMOST, Exercises.check("Tisch", tisch))
        assertEquals(Check.ALMOST, Exercises.check("die Tisch", tisch))
        assertEquals(Check.WRONG, Exercises.check("der Stuhl", tisch))
        assertEquals(Check.WRONG, Exercises.check("", tisch))

        val uber = note("über", "over", "prep")
        assertEquals(Check.RIGHT, Exercises.check("Über", uber))
        assertEquals(Check.ALMOST, Exercises.check("uber", uber))

        val ete = note("l'été", "summer")
        assertEquals(Check.RIGHT, Exercises.check("l’été", ete))
        assertEquals(Check.ALMOST, Exercises.check("l'ete", ete))
        assertEquals(Check.ALMOST, Exercises.check("été", ete))
        assertEquals(Check.WRONG, Exercises.check("hiver", ete))
    }

    @Test
    fun ratings() {
        val learning = Card(1, "de", "k", false, state = CardState.LEARNING)
        val mature = Card(1, "de", "k", false, state = CardState.REVIEW, interval = 30)
        val type = Exercise.Type(note("der Tisch", "table"))
        val pick = Exercise.ChooseWord(type.note, emptyList())
        assertEquals(Rating.AGAIN, Exercises.rating(type, Check.WRONG, 3_000, mature))
        assertEquals(Rating.HARD, Exercises.rating(type, Check.ALMOST, 3_000, mature))
        assertEquals(Rating.HARD, Exercises.rating(pick, Check.RIGHT, 20_000, learning))
        assertEquals(Rating.GOOD, Exercises.rating(pick, Check.RIGHT, 3_000, mature))
        assertEquals(Rating.GOOD, Exercises.rating(type, Check.RIGHT, 3_000, learning))
        assertEquals(Rating.EASY, Exercises.rating(type, Check.RIGHT, 3_000, mature))
    }

    @Test
    fun reviewsGetHarderAsWordsMature() {
        val notes = course("de")
        val n = notes[10]
        val random = Random(3)
        val learning = Card(1, "de", n.key, false, state = CardState.LEARNING)
        val mature = Card(1, "de", n.key, false, state = CardState.REVIEW, interval = 40)
        repeat(50) {
            val e = Exercises.review(n, learning, notes, random, canListen = true)
            assertTrue(e is Exercise.ChooseMeaning || e is Exercise.ChooseWord || e is Exercise.Listen)
            val m = Exercises.review(n, mature, notes, random, canListen = false)
            assertTrue(m is Exercise.Type)
        }
    }
}
