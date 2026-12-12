package com.scribidib.app

import com.scribidib.app.data.Backup
import com.scribidib.app.data.Entry
import com.scribidib.app.data.EntrySummary
import com.scribidib.app.data.JournalDb
import com.scribidib.app.data.Mood
import com.scribidib.app.data.Note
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
        // The two days missed between are forgiven.
        assertEquals(7, stats.currentStreak)
        assertEquals(7, stats.longestStreak)
        assertEquals(7, stats.entries)
        assertEquals(70, stats.words)
    }

    @Test
    fun streakCountsUpToYesterdayBeforeTodayIsWritten() {
        val today = LocalDate.of(2026, 3, 10)
        val stats = Stats.of(listOf(1L, 2).map { summary(today.minusDays(it)) }, today)
        assertEquals(2, stats.currentStreak)
        assertEquals(1, Stats.of(listOf(summary(today.minusDays(2))), today).currentStreak)
        assertEquals(0, Stats.of(listOf(summary(today.minusDays(4))), today).currentStreak)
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

    @Test
    fun spotsTheWordWithCommonEndings() {
        val used = com.scribidib.app.data.WordNerd::isUsed
        assertTrue(used("The petrichor after the storm.", "petrichor"))
        assertTrue(used("PETRICHOR'S smell", "Petrichor"))
        assertTrue(used("We wandered for hours", "wander"))
        assertTrue(used("They were making bread", "make"))
        assertTrue(used("She smiled happily", "happy"))
        assertTrue(used("Pure serendipity, really", "serendipity"))
        assertTrue(used("a bit of a\nflibbertigibbet today", "a flibbertigibbet"))
        assertFalse(used("unwandered paths", "wander"))
        assertFalse(used("Nothing to see here", "petrichor"))
        assertFalse(used("anything", ""))
    }

    @Test
    fun wordPoolAndRotation() {
        val wn = com.scribidib.app.data.WordNerd
        val today = com.scribidib.app.data.WordToUse("Petrichor", "noun", "Rain smell", saved = false)
        val a = com.scribidib.app.data.WordToUse("Apricity", "noun", "Winter sun", saved = true)
        val b = com.scribidib.app.data.WordToUse("petrichor", "noun", "Rain smell", saved = true)
        val pool = wn.pool(listOf(today, a, b))
        assertEquals(listOf(a, b), pool) // today's word is already saved, so it's not twice
        assertEquals(listOf(today), wn.pool(listOf(today)))
        assertNull(wn.forDay(emptyList(), LocalDate.now()))
        val day = LocalDate.of(2026, 1, 1)
        assertNotEquals(wn.forDay(pool, day), wn.forDay(pool, day.plusDays(1)))
        assertEquals(b, wn.next(pool, a))
        assertEquals(a, wn.next(pool, b))
        assertEquals(a, com.scribidib.app.data.WordToUse.decode(a.encode()))
        assertNull(com.scribidib.app.data.WordToUse.decode("nonsense"))
    }

    @Test
    fun zipBackupKeepsPhotos() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val name = "0b9c2f6e-1d2a-4c3b-9e8f-112233445566.jpg"
        java.io.File(dir, name).writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        val entries = listOf(
            Entry(LocalDate.of(2026, 5, 1), null, "", null, emptyList(), 1, 2, photos = listOf(name)),
            Entry(
                LocalDate.of(2026, 5, 2), "Prompt", "Words", Mood.OKAY, listOf("x"), 3, 4,
                word = com.scribidib.app.data.WordToUse("Apricity", "noun", "The warmth of the sun in winter.", saved = true),
            ),
        )
        val out = java.io.ByteArrayOutputStream()
        Backup.writeZip(entries, out) { java.io.File(dir, it) }
        val restored = HashMap<String, ByteArray>()
        val read = Backup.readAny(out.toByteArray().inputStream()) { n, data -> restored[n] = data.readBytes() }
        assertEquals(entries, read)
        assertTrue(restored[name]!!.contentEquals(byteArrayOf(1, 2, 3, 4, 5)))
        // Version 1.0 backups were plain JSON, and still import.
        assertEquals(entries, Backup.readAny(Backup.write(entries).byteInputStream()) { _, _ -> error("no photos") })
        dir.deleteRecursively()
    }

    @Test
    fun photoNamesCantEscapeTheFolder() {
        assertTrue(com.scribidib.app.data.Photos.isValidName("0b9c2f6e-1d2a-4c3b-9e8f-112233445566.jpg"))
        assertFalse(com.scribidib.app.data.Photos.isValidName("../journal.db"))
        assertFalse(com.scribidib.app.data.Photos.isValidName("0b9c2f6e-1d2a-4c3b-9e8f-112233445566.jpg/../x"))
    }

    @Test
    fun photoSampling() {
        assertEquals(1, com.scribidib.app.data.Photos.sampleSize(2000, 2400))
        assertEquals(1, com.scribidib.app.data.Photos.sampleSize(4000, 2400))
        assertEquals(2, com.scribidib.app.data.Photos.sampleSize(4800, 2400))
        assertEquals(4, com.scribidib.app.data.Photos.sampleSize(12000, 2400))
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
        assertFalse(Entry(LocalDate.MIN, null, "", null, emptyList(), 0, 0, listOf("p.jpg")).isEmpty)
    }

    @Test
    fun notesSearchAndOrder() {
        val n = Note(1, "Shopping list", "Eggs, Bread and coffee")
        assertTrue(n.matches(""))
        assertTrue(n.matches("bread SHOPPING"))
        assertFalse(n.matches("bread milk"))
        assertTrue(Note(2, " ", "\n").isEmpty)
        assertFalse(Note(2, "", "x").isEmpty)
        val old = Note(1, "a", updatedAt = 10)
        val new = Note(2, "b", updatedAt = 20)
        val pinned = Note(3, "c", pinned = true, updatedAt = 5)
        assertEquals(listOf(pinned, new, old), listOf(old, new, pinned).sortedWith(Note.order))
    }

    @Test
    fun backupKeepsNotes() {
        val entries = listOf(Entry(LocalDate.of(2026, 5, 2), null, "Words", null, emptyList(), 3, 4))
        val notes = listOf(
            Note(100, "Ideas", "One\nTwo \"quoted\"", pinned = true, createdAt = 100, updatedAt = 200),
            Note(101, "", "Body only", createdAt = 101, updatedAt = 101),
        )
        val json = Backup.write(entries, notes)
        assertEquals(entries, Backup.read(json))
        assertEquals(notes, Backup.readNotes(json))
        // Older backups have no notes.
        assertEquals(emptyList<Note>(), Backup.readNotes(Backup.write(entries)))

        val out = java.io.ByteArrayOutputStream()
        Backup.writeZip(entries, out, notes) { error("no photos") }
        val all = Backup.readAll(out.toByteArray().inputStream()) { _, _ -> error("no photos") }
        assertEquals(entries, all.entries)
        assertEquals(notes, all.notes)
    }
}
