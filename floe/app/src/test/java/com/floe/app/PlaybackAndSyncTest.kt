package com.floe.app

import com.floe.app.api.Chapters
import com.floe.app.api.ReplayGain
import com.floe.app.api.Song
import com.floe.app.api.Stations
import com.floe.app.data.SyncDoc
import com.floe.app.player.Loudness
import com.floe.app.player.loudnessVolume
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackAndSyncTest {
    // Volume levelling. ReplayGain as Navidrome 0.58 sends it.

    @Test fun readsReplayGain() {
        val s = Song.from(JSONObject("""{"id":"1","title":"A","replayGain":{"trackGain":-9.5,"albumGain":-6,"trackPeak":0.98,"albumPeak":0.99}}"""))
        assertEquals(ReplayGain(-9.5f, -6f), s.replayGain)
        assertEquals(s.replayGain, Song.from(s.toJson()).replayGain)
        assertNull(Song.from(JSONObject("""{"id":"1","title":"A","replayGain":{}}""")).replayGain)
        assertEquals(ReplayGain(0f, null), Song.from(JSONObject("""{"id":"1","title":"A","replayGain":{"trackGain":0}}""")).replayGain)
    }

    @Test fun turnsDownButNeverUp() {
        // -10 dB of gain at Normal (4 dB louder than ReplayGain's level) is 6 dB down: about half.
        assertEquals(0.501f, loudnessVolume(-10f, Loudness.NORMAL), 0.002f)
        assertEquals(1f, loudnessVolume(3f, Loudness.NORMAL), 0f)
        assertEquals(1f, loudnessVolume(null, Loudness.QUIET), 0f)
        assertEquals(1f, loudnessVolume(-10f, Loudness.OFF), 0f)
        assertTrue(loudnessVolume(-10f, Loudness.QUIET) < loudnessVolume(-10f, Loudness.NORMAL))
        assertTrue(loudnessVolume(-10f, Loudness.NORMAL) < loudnessVolume(-10f, Loudness.LOUD))
    }

    // Syncing.

    private fun items(vararg p: Pair<String, String>) = p.associate { it.first to SyncDoc.Item(it.second) }
    private fun SyncDoc.live() = entries.filterValues { it.value != null }.mapValues { it.value.value }

    @Test fun twoDevicesJoinWithoutLosingEither() {
        val phone = SyncDoc().changedBy(items("hidden/a" to "A", "pins" to "phone"), emptyMap(), 100, first = true)
        val tablet = SyncDoc().changedBy(items("hidden/b" to "B", "pins" to "tablet"), emptyMap(), 200, first = true)
        // The phone syncs first; the tablet takes its pins, and both hidden albums stand.
        val both = tablet.with(phone)
        assertEquals(mapOf("hidden/a" to "A", "hidden/b" to "B", "pins" to "phone"), both.live())
        assertEquals(both.entries, phone.with(both).entries)
    }

    @Test fun aDeviceThatJoinsKeepsItsPins() {
        val first = SyncDoc().changedBy(items("pins" to """["a","b"]"""), emptyMap(), 100, first = true)
        val here = items("pins" to """["b","c"]""")
        val mine = SyncDoc().changedBy(here, emptyMap(), 200, first = true)
        assertEquals("""["a","b","c"]""", mine.with(first).joined(listOf(first), here, listOf("pins", "order"), 200).entries.getValue("pins").value)
        // Nobody else has pinned anything: its own stand.
        assertEquals("""["b","c"]""", mine.with(SyncDoc()).joined(listOf(SyncDoc()), here, listOf("pins"), 200).entries.getValue("pins").value)
    }

    @Test fun laterChangeWinsAndRemovalsTravel() {
        val start = SyncDoc().changedBy(items("show/x" to "X", "pins" to "1"), emptyMap(), 100, first = true)
        val seen = mapOf("show/x" to "X", "pins" to "1")
        val a = start.changedBy(items("pins" to "2"), seen, 300, first = false)
        val b = start.changedBy(items("show/x" to "X", "pins" to "3"), seen, 400, first = false)
        assertEquals(mapOf("pins" to "3"), a.with(b).live())
        assertEquals(a.with(b).entries, b.with(a).entries)
        // Gone stays gone: a device that hasn't heard doesn't bring it back.
        assertNull(b.with(a).entries.getValue("show/x").value)
        assertNull(start.with(a).entries.getValue("show/x").value)
    }

    @Test fun whatThisPhoneCannotShowIsKept() {
        // Something of a server this phone doesn't have: never seen here, so not taken as removed.
        val doc = SyncDoc(mapOf("hidden/@abc::1" to SyncDoc.Entry("Z", 50)))
        assertEquals("Z", doc.changedBy(emptyMap(), emptyMap(), 100, first = false).entries.getValue("hidden/@abc::1").value)
    }

    @Test fun docSurvivesJsonAndForgetsOldRemovals() {
        val day = 24 * 60 * 60_000L
        val doc = SyncDoc(mapOf("a" to SyncDoc.Entry("{\"q\":\"“\"}", 5), "b" to SyncDoc.Entry(null, 6)))
        assertEquals(doc.entries, SyncDoc.from(doc.toJson()).entries)
        assertEquals(setOf("a"), doc.tidied(200 * day).entries.keys)
        assertEquals(setOf("a", "b"), doc.tidied(10 * day).entries.keys)
    }

    // Podcast chapters.

    @Test fun readsChapters() {
        val c = Chapters.fromJson("""{"version":"1.2.0","chapters":[{"startTime":0,"title":"Intro"},{"startTime":62.5,"title":"Ad","toc":false},{"startTime":90.25,"title":"Talk"}]}""")
        assertEquals(listOf(0L to "Intro", 90_250L to "Talk"), c.map { it.startMs to it.title })
        assertEquals(3_723_500L, Chapters.time("01:02:03.500"))
        assertEquals(90_000L, Chapters.time("90"))
    }

    @Test fun chaptersFromNotesNeedAFewInOrder() {
        val notes = "This week we talk to Ann.\n\n00:00 Intro\n(12:30) The interview\n1:02:03 - Goodbye\nMore at 5:00 on our site"
        assertEquals(listOf(0L, 750_000L, 3_723_000L), Chapters.inNotes(notes).map { it.startMs })
        assertEquals("The interview", Chapters.inNotes(notes)[1].title)
        assertTrue(Chapters.inNotes("10:00 The news\n12:00 Lunch").isEmpty())
        assertTrue(Chapters.inNotes("3:00 c\n2:00 b\n1:00 a").isEmpty())
    }

    // Radio stations.

    @Test fun findsTheStreamInAPlaylistFile() {
        assertEquals("http://a.example/live", Stations.firstAddress("#EXTM3U\n#EXTINF:-1,http://no.example\nhttp://a.example/live\nhttp://b.example"))
        assertEquals("https://a.example/s?x=1", Stations.firstAddress("[playlist]\nNumberOfEntries=1\nFile1=https://a.example/s?x=1\nTitle1=A"))
        assertNull(Stations.firstAddress("nothing here"))
    }
}
