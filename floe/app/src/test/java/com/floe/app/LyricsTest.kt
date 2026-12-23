package com.floe.app

import com.floe.app.api.LyricLine
import com.floe.app.api.LyricsSources
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTest {
    @Test fun lrcStampsAndRepeats() {
        val lines = LyricsSources.lrc("[ar:Someone]\n[00:12.34]First\n[01:02.5][00:05]Twice\n[00:20.123] Third \n")
        assertEquals(
            listOf(LyricLine(5_000, "Twice"), LyricLine(12_340, "First"), LyricLine(20_123, "Third"), LyricLine(62_500, "Twice")),
            lines,
        )
    }

    @Test fun openSubsonicPrefersSyncedAndAppliesOffset() {
        val r = JSONObject("""{"lyricsList":{"structuredLyrics":[
            {"lang":"eng","synced":false,"line":[{"value":"plain"}]},
            {"lang":"eng","synced":true,"offset":100,"line":[{"start":1000,"value":"a"},{"start":3000,"value":"b"}]}
        ]}}""")
        val l = LyricsSources.openSubsonic(r)!!
        assertTrue(l.synced)
        assertEquals(listOf(LyricLine(900, "a"), LyricLine(2900, "b")), l.lines)
        assertEquals(-1, l.lineAt(500))
        assertEquals(0, l.lineAt(1000))
        assertEquals(1, l.lineAt(99_000))
        assertNull(LyricsSources.openSubsonic(JSONObject("""{"lyricsList":{}}""")))
    }

    @Test fun classicIsPlain() {
        val l = LyricsSources.classic(JSONObject("""{"lyrics":{"artist":"A","title":"T","value":"one\r\ntwo"}}"""))!!
        assertEquals(listOf("one", "two"), l.lines.map { it.text })
        assertEquals(-1, l.lineAt(10_000))
        assertNull(LyricsSources.classic(JSONObject("""{"lyrics":{}}""")))
    }

    @Test fun lrclibSyncedPlainAndInstrumental() {
        assertTrue(LyricsSources.lrclib("""{"syncedLyrics":"[00:01.00]x","plainLyrics":"x"}""")!!.synced)
        assertEquals("y", LyricsSources.lrclib("""{"syncedLyrics":null,"plainLyrics":"y"}""")!!.lines.single().text)
        assertTrue(LyricsSources.lrclib("""{"instrumental":true,"plainLyrics":null,"syncedLyrics":null}""")!!.instrumental)
        assertNull(LyricsSources.lrclib("""{"syncedLyrics":null,"plainLyrics":null}"""))
    }

    @Test fun anotherVersionsWordsWithoutTheirTimes() {
        fun o(title: String, artist: String, seconds: Int, words: String) =
            JSONObject().put("trackName", title).put("artistName", artist).put("duration", seconds).put("syncedLyrics", "[00:01.00]$words")
        val song = com.floe.app.api.Song(id = "1", title = "Betrayed", artist = "Avenged Sevenfold", duration = 417)
        val l = LyricsSources.otherVersion(
            listOf(
                o("Betrayed", "Someone Else", 418, "not theirs"),
                o("Betrayed Again", "Avenged Sevenfold", 419, "not this"),
                o("Betrayed (Live)", "Avenged Sevenfold", 480, "further"),
                o("Betrayed", "Avenged Sevenfold", 407, "nearest"),
            ),
            song,
        )!!
        assertEquals(listOf(LyricLine(null, "nearest")), l.lines)
        assertNull(LyricsSources.otherVersion(listOf(o("Betrayed", "Someone Else", 407, "x")), song))
    }
}

class LyricsLookupsTest {
    @org.junit.Test fun namesWithoutWhatTaggingAdds() {
        val l = com.floe.app.api.LyricsSources.lookups("Megadeth", "Hangar 18 - 2004 Remix")
        org.junit.Assert.assertTrue(l.contains("Megadeth" to "Hangar 18"))
        val f = com.floe.app.api.LyricsSources.lookups("Avenged Sevenfold, Someone", "Nobody (feat. Someone)")
        org.junit.Assert.assertTrue(f.contains("Avenged Sevenfold" to "Nobody"))
        org.junit.Assert.assertEquals("Song" to "Plain", com.floe.app.api.LyricsSources.lookups("Song", "Plain").first())
    }
}
