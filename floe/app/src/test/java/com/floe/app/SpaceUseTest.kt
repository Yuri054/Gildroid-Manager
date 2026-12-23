package com.floe.app

import com.floe.app.data.KeptBy
import com.floe.app.data.KeptSong
import com.floe.app.data.SpaceUse
import org.junit.Assert.assertEquals
import org.junit.Test

class SpaceUseTest {
    private fun known(id: String, title: String, artist: String, album: String) = id to KeptSong(id, title, artist, album, "al-$album", null, 0, 0)
    private val known = mapOf(known("a", "One", "Ann", "First"), known("b", "Two", "Ann", "First"), known("c", "Three", "Bob", "Second"))
    private val songs = listOf("a@0" to 10L, "a@320" to 5L, "b@0" to 20L, "c@0" to 30L, "x@y@128" to 100L).map { (k, n) -> SpaceUse.song(k, n, known) }

    @Test fun readsTheKey() {
        assertEquals("x@y", songs.last().id)
        assertEquals(128, songs.last().kbps)
        assertEquals("One", songs.first().title)
    }

    @Test fun addsUpBySongWithUnknownOnesLast() {
        val g = SpaceUse.grouped(songs, KeptBy.SONG)
        assertEquals(listOf("Three", "Two", "One", "Other songs"), g.map { it.title })
        assertEquals(listOf(30L, 20L, 15L, 100L), g.map { it.bytes })
        assertEquals("Ann • Original and 320 kbps", g[2].subtitle)
    }

    @Test fun addsUpByAlbumAndArtist() {
        val albums = SpaceUse.grouped(songs, KeptBy.ALBUM)
        assertEquals(listOf("First" to 35L, "Second" to 30L, "Other songs" to 100L), albums.map { it.title to it.bytes })
        assertEquals("Ann • 2 songs", albums[0].subtitle)
        assertEquals("1 song", SpaceUse.grouped(songs, KeptBy.ARTIST)[1].subtitle)
    }
}
