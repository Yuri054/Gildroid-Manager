package com.floe.app

import com.floe.app.data.Play
import com.floe.app.data.PlayBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlayBackupTest {
    private val a = Play("s1", "One", "Abba", "ar-1", "LP", "al-1", "al-1_7", "Pop", 200, 1_700_000_000_000, 180_000, true)
    private val b = Play("s2", "Two | \"quoted\"", "Beck", null, "", null, null, null, 0, 1_700_000_500_000, 4_000, false)

    @Test fun roundTrip() {
        assertEquals(listOf(a, b), PlayBackup.read(PlayBackup.write(listOf(a, b))))
    }

    @Test fun restoreSkipsListensAlreadyThere() {
        val c = a.copy(startedAt = a.startedAt + 1)
        assertEquals(listOf(b, c), PlayBackup.newOnes(listOf(a), listOf(a, b, c, b)))
    }

    @Test fun otherFilesAreRefused() {
        val e = assertThrows(IllegalArgumentException::class.java) { PlayBackup.read("""{"hello":1}""") }
        assertEquals("That file isn't a Floe listening history backup.", e.message)
        assertThrows(IllegalArgumentException::class.java) { PlayBackup.read("not json") }
        assertThrows(IllegalArgumentException::class.java) { PlayBackup.read("""{"format":"floe-listening-history","version":9,"plays":[]}""") }
    }
}
