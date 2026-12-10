package com.floe.app

import com.floe.app.ai.Vibe
import com.floe.app.api.Song
import com.floe.app.data.Period
import com.floe.app.data.Play
import com.floe.app.data.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class VibeTasteTest {
    private val zone = ZoneId.of("UTC")
    private fun plays(n: Int, song: String, artist: String, genre: String) = (1..n).map {
        Play(song, "Song $song", artist, "ar-$artist", "LP", "al-$artist", null, genre, 200, it * 1000L, 180_000L, true)
    }

    @Test fun tooFewListensGiveNoTaste() {
        assertNull(Vibe.taste(Stats.of(plays(3, "a", "Abba", "Pop"), Period.ALL, zone)))
    }

    @Test fun tasteListsTopArtistsSongsAndGenres() {
        val s = Stats.of(plays(12, "a", "Abba", "Pop") + plays(8, "b", "Beck", "Alternative"), Period.ALL, zone)
        val taste = Vibe.taste(s)!!
        assertTrue(taste, taste.contains("Top artists: Abba (12); Beck (8)"))
        assertTrue(taste, taste.contains("Song a by Abba (12)"))
        assertTrue(taste, taste.contains("Top genres: Pop (12); Alternative (8)"))
        val catalogue = Vibe.catalogue(listOf(Song("x", "Other")), first = emptySet())
        val prompt = Vibe.tastePrompt("", 20, taste, catalogue)
        assertTrue(!prompt.contains("They also asked for"))
        assertTrue(Vibe.tastePrompt("rainy day", 20, taste, catalogue).contains("They also asked for: rainy day"))
    }

    @Test fun mostPlayedGoFirstWhenTheLibraryIsTooBig() {
        val library = (1..500).map { Song("s$it", "Song number $it", "Artist $it", album = "Album $it") }
        val catalogue = Vibe.catalogue(library, budget = 2_000, first = setOf("s500", "s499"))
        val ids = catalogue.songs.map { it.id }
        assertTrue("s500" in ids && "s499" in ids)
        assertEquals(500, catalogue.total)
    }
}
