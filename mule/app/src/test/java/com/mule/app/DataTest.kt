package com.mule.app

import com.mule.app.audio.NoteTracker
import com.mule.app.data.KeyFinder
import com.mule.app.data.Riff
import com.mule.app.data.RiffSort
import com.mule.app.data.Stats
import com.mule.app.data.filtered
import com.mule.app.data.parseTags
import com.mule.app.data.videoExtension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DataTest {
    private fun notes(vararg midiAndBeats: Pair<Int, Double>): List<NoteTracker.Note> {
        var t = 0.0
        return midiAndBeats.map { (m, b) -> NoteTracker.Note(m, t, t + b).also { t += b } }
    }

    @Test
    fun findsMajorKeys() {
        val cMajor = notes(60 to 1.0, 62 to 0.5, 64 to 1.0, 65 to 0.5, 67 to 1.0, 69 to 0.5, 71 to 0.5, 72 to 1.0)
        assertEquals("C major", KeyFinder.of(cMajor)!!.label)
        val gMajor = notes(55 to 1.0, 57 to 0.5, 59 to 1.0, 60 to 0.5, 62 to 1.0, 64 to 0.5, 66 to 0.5, 67 to 1.0)
        assertEquals("G major", KeyFinder.of(gMajor)!!.label)
    }

    @Test
    fun findsMinorKeys() {
        // A minor pentatonic, the riff everyone plays first.
        val aMinor = notes(45 to 1.0, 48 to 0.5, 50 to 0.5, 52 to 1.0, 55 to 0.5, 57 to 1.0, 52 to 0.5, 45 to 1.0)
        assertEquals("A minor", KeyFinder.of(aMinor)!!.label)
        val eMinor = notes(40 to 1.5, 43 to 0.5, 45 to 0.5, 47 to 1.0, 50 to 0.5, 52 to 1.0, 40 to 1.0)
        assertEquals("E minor", KeyFinder.of(eMinor)!!.label)
    }

    @Test
    fun needsAFewNotesToGuess() {
        assertNull(KeyFinder.of(notes(40 to 1.0, 45 to 1.0)))
        assertNull(KeyFinder.of(emptyList()))
    }

    @Test
    fun streaks() {
        val today = LocalDate.of(2026, 12, 8)
        val log = mapOf(
            today to 30L, // not a full minute yet: doesn't break the streak
            today.minusDays(1) to 300L,
            today.minusDays(2) to 60L,
            today.minusDays(4) to 900L,
            today.minusDays(5) to 900L,
            today.minusDays(6) to 900L,
        )
        val s = Stats.of(log, today)
        // The day missed in between is forgiven.
        assertEquals(5, s.currentStreak)
        assertEquals(5, s.longestStreak)
        assertEquals(30L, s.todaySeconds)
        assertEquals(1, Stats.of(mapOf(today.minusDays(2) to 600L), today).currentStreak)
        assertEquals(0, Stats.of(mapOf(today.minusDays(4) to 600L), today).currentStreak)
        assertEquals("1 h 5 min", Stats.duration(3900))
        assertEquals("12 min", Stats.duration(720))
        assertEquals("40 s", Stats.duration(40))
    }

    @Test
    fun tags() {
        assertEquals(listOf("metal", "intro"), parseTags(" metal, intro , Metal,,"))
    }

    @Test
    fun filtersAndSortsRiffs() {
        val riffs = listOf(
            Riff(1, "Doom", "a.wav", 9000, created = 1, key = "E minor", tags = listOf("metal")),
            Riff(2, "Blues lick", "b.mp4", 4000, created = 3, key = "A minor", starred = true),
            Riff(3, "Campfire", "c.wav", 20000, created = 2, tags = listOf("song idea"), memo = "the bridge"),
        )
        fun ids(q: String = "", tag: String? = null, starred: Boolean = false, kind: Boolean? = null, sort: RiffSort = RiffSort.NEWEST) =
            riffs.filtered(q, tag, starred, kind, sort).map { it.id }
        assertEquals(listOf(2L, 3L, 1L), ids())
        assertEquals(listOf(1L, 3L, 2L), ids(sort = RiffSort.OLDEST))
        assertEquals(listOf(2L, 3L, 1L), ids(sort = RiffSort.TITLE))
        assertEquals(listOf(2L, 1L, 3L), ids(sort = RiffSort.KEY))
        assertEquals(listOf(3L, 1L, 2L), ids(sort = RiffSort.LONGEST))
        assertEquals(listOf(3L), ids("bridge"))
        assertEquals(listOf(1L), ids("METAL"))
        assertEquals(listOf(1L), ids(tag = "metal"))
        assertEquals(listOf(2L), ids(starred = true))
        assertEquals(listOf(2L), ids(kind = true))
        assertEquals(listOf(3L, 1L), ids(kind = false))
    }

    @Test
    fun importedVideosKeepTheirKind() {
        assertEquals("mp4", videoExtension("video/mp4", "clip.MOV"))
        assertEquals("mov", videoExtension("video/quicktime", null))
        assertEquals("webm", videoExtension(null, "jam.WebM"))
        assertEquals("3gp", videoExtension("video/3gpp2", null))
        assertEquals("mp4", videoExtension(null, "no-ending"))
        assertEquals("mp4", videoExtension("video/avi", "weird.avi"))

        fun riff(file: String) = Riff(1, "x", file, 0, created = 0)
        assertTrue(riff("riff-1.mov").isVideo)
        assertTrue(riff("riff-1.MP4").isVideo)
        assertFalse(riff("riff-1.wav").isVideo)
        assertEquals("video/quicktime", riff("riff-1.mov").mimeType)
        assertEquals("audio/wav", riff("riff-1.wav").mimeType)
    }
}
