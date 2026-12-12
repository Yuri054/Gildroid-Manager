package com.lingwah.app

import com.lingwah.app.data.Card
import com.lingwah.app.data.CardState
import com.lingwah.app.data.CourseStats
import com.lingwah.app.data.Courses
import com.lingwah.app.data.Gender
import com.lingwah.app.data.Rating
import com.lingwah.app.data.Scheduler
import com.lingwah.app.data.StudyQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class LingwahTest {
    private val zone = ZoneOffset.UTC
    private val s = Scheduler(zone)
    private val noon = LocalDateTime.of(2026, 3, 10, 12, 0).toInstant(zone).toEpochMilli()
    private val min = Scheduler.MINUTE

    // ---- Courses ----

    private fun course(code: String) = Courses.parse(File("src/main/assets/courses/$code.tsv").readText())

    @Test
    fun coursesAreWellFormed() {
        for (info in Courses.all) {
            val notes = course(info.code)
            assertTrue("${info.code} has ${notes.size} words", notes.size >= 400)
            assertEquals("duplicate words in ${info.code}", notes.size, notes.map { it.key }.toSet().size)
            for (n in notes) {
                assertTrue("blank field in ${info.code}: $n", n.word.isNotBlank() && n.meaning.isNotBlank())
                assertTrue("unknown part of speech in ${info.code}: $n", n.partOfSpeech in PARTS)
                assertEquals("stray spaces in ${info.code}: $n", n.word.trim(), n.word)
            }
        }
    }

    @Test
    fun germanNounsHaveAnArticleAndPlural() {
        val nouns = course("de").filter { it.partOfSpeech == "n" }
        for (n in nouns) {
            assertTrue("no article: ${n.word}", Regex("^(der|die|das) ").containsMatchIn(n.word))
        }
        assertEquals(Gender.MASCULINE, Courses.gender("de", nouns.first { it.word == "der Tag" }))
        assertEquals(Gender.NEUTER, Courses.gender("de", nouns.first { it.word == "das Haus" }))
        assertNull(Courses.gender("de", nouns.first { it.word == "die Leute" }))
    }

    @Test
    fun frenchGenders() {
        val fr = course("fr")
        fun g(w: String) = Courses.gender("fr", fr.first { it.word == w })
        assertEquals(Gender.MASCULINE, g("le jour"))
        assertEquals(Gender.FEMININE, g("la nuit"))
        assertEquals(Gender.FEMININE, g("l'eau"))
        assertEquals(Gender.MASCULINE, g("l'homme"))
        assertNull(g("l'enfant"))
    }

    @Test
    fun parseSkipsCommentsAndBadLines() {
        val notes = Courses.parse("# comment\nund\tand\tconj\t\n\nbroken line\nja\tyes\tintj\tnote\n")
        assertEquals(listOf("und", "ja"), notes.map { it.word })
        assertEquals(listOf(0, 1), notes.map { it.rank })
        assertEquals("note", notes[1].notes)
    }

    // ---- Scheduler ----

    @Test
    fun newCardsGoThroughLearningSteps() {
        val new = Card(1, "de", "a", false)
        assertEquals(1 * min, s.answer(new, Rating.AGAIN, noon).due - noon)
        assertEquals(330_000L, s.answer(new, Rating.HARD, noon).due - noon) // 5.5 minutes
        val step1 = s.answer(new, Rating.GOOD, noon)
        assertEquals(CardState.LEARNING, step1.state)
        assertEquals(10 * min, step1.due - noon)
        val graduated = s.answer(step1, Rating.GOOD, noon + 10 * min)
        assertEquals(CardState.REVIEW, graduated.state)
        assertEquals(1, graduated.interval)
        val easy = s.answer(new, Rating.EASY, noon)
        assertEquals(4, easy.interval)
        assertEquals(CardState.REVIEW, easy.state)
    }

    @Test
    fun reviewIntervalsGrowAndButtonsAreOrdered() {
        val card = Card(7, "de", "a", false, CardState.REVIEW, due = noon, interval = 10, ease = 2500, reps = 5)
        val p = s.preview(card, noon)
        assertTrue(p[Rating.AGAIN]!! < p[Rating.HARD]!!)
        assertTrue(p[Rating.HARD]!! < p[Rating.GOOD]!!)
        assertTrue(p[Rating.GOOD]!! < p[Rating.EASY]!!)
        val good = s.answer(card, Rating.GOOD, noon)
        assertTrue("about 25 days, was ${good.interval}", good.interval in 23..27)
        assertEquals(2500, good.ease)
        assertEquals(2650, s.answer(card, Rating.EASY, noon).ease)
        assertEquals(2350, s.answer(card, Rating.HARD, noon).ease)
        // The preview matches the real answer, fuzz included.
        assertEquals(p[Rating.GOOD]!!, good.due - noon)
    }

    @Test
    fun forgettingRelearnsAndLowersEase() {
        val card = Card(3, "de", "a", false, CardState.REVIEW, due = noon, interval = 30, ease = 1400, reps = 9)
        val lapsed = s.answer(card, Rating.AGAIN, noon)
        assertEquals(CardState.RELEARNING, lapsed.state)
        assertEquals(1, lapsed.lapses)
        assertEquals(Scheduler.MIN_EASE, lapsed.ease)
        assertEquals(10 * min, lapsed.due - noon)
        val back = s.answer(lapsed, Rating.GOOD, noon + 10 * min)
        assertEquals(CardState.REVIEW, back.state)
        assertEquals(1, back.interval)
    }

    @Test
    fun daysStartAt4am() {
        val lateNight = LocalDateTime.of(2026, 3, 11, 2, 0).toInstant(zone).toEpochMilli()
        assertEquals(LocalDate.of(2026, 3, 10), s.day(lateNight))
        assertEquals(LocalDateTime.of(2026, 3, 11, 4, 0).toInstant(zone).toEpochMilli(), s.dayStart(LocalDate.of(2026, 3, 11)))
    }

    @Test
    fun delayLabels() {
        assertEquals("<1m", Scheduler.formatDelay(10_000))
        assertEquals("10m", Scheduler.formatDelay(10 * min))
        assertEquals("3h", Scheduler.formatDelay(3 * 60 * min))
        assertEquals("4d", Scheduler.formatDelay(4 * Scheduler.DAY))
        assertEquals("2mo", Scheduler.formatDelay(60 * Scheduler.DAY))
        assertEquals("1.5y", Scheduler.formatDelay(548 * Scheduler.DAY))
    }

    // ---- Queue ----

    @Test
    fun queueOrderLimitsAndSiblings() {
        val cards = (0 until 30).flatMap { i ->
            listOf(Card(i * 2L + 1, "de", "w$i", false), Card(i * 2L + 2, "de", "w$i", true))
        } + Card(100, "de", "r", false, CardState.REVIEW, due = noon - Scheduler.DAY, interval = 3)
        val q = StudyQueue(cards, { it.removePrefix("w").toIntOrNull() ?: 99 }, noon, s, newLimit = 5, reviewLimit = 10, studiedToday = setOf("w0"))
        val c = q.counts(noon)
        assertEquals(5, c.new) // limited, and one direction per word
        assertEquals(1, c.review)
        // w0 was studied today, so it waits; new cards come in word order.
        val first = q.next(noon)!!
        assertEquals("w1", first.noteKey)
        assertTrue(!first.reverse)
        val updated = s.answer(first, Rating.GOOD, noon)
        q.answered(first, updated)
        assertEquals(1, q.counts(noon).learning)
        assertEquals(4, q.counts(noon).new)
        // The learning card isn't due for 10 minutes; the review comes next.
        assertEquals(100L, q.next(noon)!!.id)
        // In 10 minutes the learning card is due again.
        assertEquals(first.id, q.next(noon + 10 * min)!!.id)
    }

    @Test
    fun learnAheadWhenNothingElseIsLeft() {
        val learning = Card(1, "de", "a", false, CardState.LEARNING, due = noon + 15 * min, step = 1)
        val q = StudyQueue(listOf(learning), { 0 }, noon, s, 20, 200, emptySet())
        assertNotNull(q.next(noon)) // within 20 minutes
        val later = Card(1, "de", "a", false, CardState.LEARNING, due = noon + 40 * min, step = 1)
        val q2 = StudyQueue(listOf(later), { 0 }, noon, s, 20, 200, emptySet())
        assertNull(q2.next(noon))
        assertEquals(noon + 40 * min, q2.nextLearningDue())
    }

    @Test
    fun streaks() {
        val today = LocalDate.of(2026, 3, 10)
        // A missed day is forgiven.
        assertEquals(4, CourseStats.streak(setOf(today, today.minusDays(1), today.minusDays(2), today.minusDays(4)), today))
        assertEquals(0, CourseStats.streak(setOf(today.minusDays(4)), today))
        assertEquals(2, CourseStats.streak(setOf(today.minusDays(1), today.minusDays(2)), today))
        assertEquals(0, CourseStats.streak(emptySet(), today))
    }

    @Test
    fun spokenTextDropsEllipses() {
        assertEquals("ne pas", Speaker.spoken("ne … pas"))
        assertEquals("Ich hätte gern", Speaker.spoken("Ich hätte gern …"))
    }

    private companion object {
        val PARTS = setOf("n", "v", "adj", "adv", "prep", "pron", "conj", "art", "det", "num", "intj", "phr")
    }

    @Test
    fun longestStudyStreak() {
        val d = java.time.LocalDate.of(2026, 12, 1)
        val days = setOf(d, d.plusDays(1), d.plusDays(2), d.plusDays(5), d.plusDays(6))
        // Two missed days between are forgiven.
        assertEquals(5, com.lingwah.app.data.CourseStats.longestStreak(days))
        assertEquals(0, com.lingwah.app.data.CourseStats.longestStreak(emptySet()))
    }
}
