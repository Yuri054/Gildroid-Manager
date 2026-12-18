package com.floe.app

import com.floe.app.api.Album
import com.floe.app.api.Song
import com.floe.app.api.SplitAlbums
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitAlbumsTest {
    @Test fun mergesSameNameAndArtist() {
        val a = Album("1", "Hail the Apocalypse", "Avatar", songCount = 10, duration = 2400, year = 2014)
        val b = Album("2", "Hail the Apocalypse ", "Avatar", songCount = 1, duration = 240, year = 2014)
        val c = Album("3", "Feathers & Flesh", "Avatar", songCount = 13)
        val merged = SplitAlbums.merge(listOf(a, c, b))
        assertEquals(listOf("1", "3"), merged.map { it.id })
        assertEquals(11, merged[0].songCount)
        assertEquals(listOf(b), SplitAlbums.others(a, listOf(a, b, c)))
    }

    @Test fun keepsDifferentKindsApart() {
        val album = Album("1", "Hail the Apocalypse", "Avatar", releaseTypes = listOf("album"))
        val single = Album("2", "Hail the Apocalypse", "Avatar", releaseTypes = listOf("single"))
        assertEquals(2, SplitAlbums.merge(listOf(album, single)).size)
    }

    @Test fun songsInTrackOrderOnce() {
        val p1 = listOf(Song("a", "One", track = 1, duration = 100), Song("c", "Three", track = 3, duration = 100))
        val p2 = listOf(Song("b", "Two", track = 2, duration = 100), Song("x", "one", track = 1, duration = 101))
        assertEquals(listOf("a", "b", "c"), SplitAlbums.songs(listOf(p1, p2)).map { it.id })
    }
}

class NameTagsTest {
    @Test fun takesOutExplicitTags() {
        assertEquals("Nobody", com.floe.app.api.NameTags.clean("Nobody [Explicit]"))
        assertEquals("Hail the Apocalypse", com.floe.app.api.NameTags.clean("Hail the Apocalypse (Explicit Version)"))
        assertEquals("Song (Live)", com.floe.app.api.NameTags.clean("Song (Live) [Clean]"))
        assertEquals("Explicit", com.floe.app.api.NameTags.clean("Explicit"))
        assertEquals("[Explicit]", com.floe.app.api.NameTags.clean("[Explicit]"))
    }
}
