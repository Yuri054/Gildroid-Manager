package com.scribidib.app

import com.scribidib.app.data.Backup
import com.scribidib.app.data.Entry
import com.scribidib.app.data.EntrySummary
import com.scribidib.app.data.JournalDb
import com.scribidib.app.data.Mood
import com.scribidib.app.data.Prompts
import com.scribidib.app.data.Reminder
import com.scribidib.app.data.Stats
import com.scribidib.app.data.countWords
import com.scribidib.app.data.normalizeTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random

class JournalTest {
    private fun summary(day: LocalDate, words: Int = 10) =
        EntrySummary(day, prompt = null, preview = "", mood = null, tags = emptyList(), words = words)

    @Test
    fun streaks() {
        val today = LocalDate.of(2026, 3, 10)
        val days = listOf(0L, 1, 2, 5, 6, 7, 8).map { today.minusDays(it) }
        val stats = Stats.of(days.map { summary(it) }, today)
        assertEquals(3, stats.currentStreak)
        assertEquals(4, stats.longestStreak)
        assertEquals(7, stats.entries)
        assertEquals(70, stats.words)
    }

    @Test
    fun streakCountsUpToYesterdayBeforeTodayIsWritten() {
        val today = LocalDate.of(2026, 3, 10)
        val stats = Stats.of(listOf(1L, 2).map { summary(today.minusDays(it)) }, today)
        assertEquals(2, stats.currentStreak)
        assertEquals(0, Stats.of(listOf(summary(today.minusDays(2))), today).currentStreak)
        assertEquals(0, Stats.of(emptyList(), today).longestStreak)
    }

    @Test
    fun promptsAreUniqueAndNotBlank() {
        val texts = Prompts.all.map { it.text }
        assertTrue(texts.size >= 100)
        assertTrue(texts.all { it.isNotBlank() && it.trim() == it })
        assertEquals(texts.size, texts.toSet().size)
    }

    @Test
    fun dailyPromptsDontRepeatUntilAllAreUsed() {
        val n = Prompts.all.size
        val start = LocalDate.of(2026, 1, 1).toEpochDay()
        val seen = (start until start + n).map { Prompts.indexForDay(it) }.toSet()
        assertEquals(n, seen.size)
        // Consecutive days also work across the epoch and negative days.
        assertEquals(n, (-5L until n - 5L).map { Prompts.indexForDay(it) }.toSet().size)
    }

    @Test
    fun shuffleNeverReturnsTheSamePrompt() {
        val random = Random(1)
        val current = Prompts.all.first().text
        repeat(500) { assertNotEquals(current, Prompts.shuffle(current, random).text) }
    }

    @Test
    fun backupRoundTrip() {
        val entries = listOf(
            Entry(LocalDate.of(2026, 2, 1), "What made you laugh today?", "A dog in a hat.\nTwo lines.", Mood.GREAT, listOf("dogs", "fun"), 1, 2),
            Entry(LocalDate.of(2026, 2, 2), null, "Free writing", null, emptyList(), 3, 4),
        )
        assertEquals(entries, Backup.read(Backup.write(entries)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsOtherFiles() {
        Backup.read("""{"hello": "world"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsNonJson() {
        Backup.read("not json at all")
    }

    @Test
    fun wordCount() {
        assertEquals(0, countWords("  \n "))
        assertEquals(4, countWords("It's a lovely-day!"))
        assertEquals(3, countWords("one\ntwo\tthree"))
        assertEquals(2, countWords("café naïve"))
    }

    @Test
    fun tagsAreTrimmedAndUnique() {
        assertEquals(listOf("Work", "family"), normalizeTags(listOf(" #Work", "family", "work", "", "#")))
    }

    @Test
    fun searchQueries() {
        assertNull(JournalDb.ftsQuery("  ,.  "))
        assertEquals("dog* hat*", JournalDb.ftsQuery("Dog, hat!"))
        assertEquals("don* t* or*", JournalDb.ftsQuery("don't OR"))
        assertNull(JournalDb.ftsQuery("\"*-"))
    }

    @Test
    fun reminderTime() {
        val eight = LocalTime.of(20, 0)
        assertEquals(LocalDateTime.of(2026, 3, 10, 20, 0), Reminder.nextTime(LocalDateTime.of(2026, 3, 10, 9, 0), eight))
        assertEquals(LocalDateTime.of(2026, 3, 11, 20, 0), Reminder.nextTime(LocalDateTime.of(2026, 3, 10, 20, 0), eight))
        assertEquals(LocalDateTime.of(2027, 1, 1, 20, 0), Reminder.nextTime(LocalDateTime.of(2026, 12, 31, 21, 0), eight))
    }

    @Test
    fun emptyEntriesAreDeleted() {
        assertTrue(Entry(LocalDate.MIN, "prompt", "  ", null, emptyList(), 0, 0).isEmpty)
        assertFalse(Entry(LocalDate.MIN, null, "", Mood.OKAY, emptyList(), 0, 0).isEmpty)
    }
}
