package com.floe.app

import com.floe.app.api.GlobalCounts
import com.floe.app.api.PlayCounts
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayCountsTest {
    @Test fun titlesMatchWithoutTaggingExtras() {
        assertEquals(PlayCounts.key("Holy Diver"), PlayCounts.key("Holy Diver - 2005 Remaster"))
        assertEquals(PlayCounts.key("Rainbow in the Dark"), PlayCounts.key("Rainbow In The Dark [Explicit]"))
        assertEquals("welcometothejungle", PlayCounts.key("Welcome to the Jungle"))
    }

    @Test fun keptCountsReadBack() {
        val c = GlobalCounts(2_800_000, 90_000_000, mapOf("s1" to 315_441_475L), PlayCounts.LASTFM)
        assertEquals(c, GlobalCounts.from(c.toJson()))
    }
}
