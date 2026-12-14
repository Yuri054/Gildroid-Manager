package com.floe.app

import com.floe.app.api.Song
import com.floe.app.data.CollectionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CollectionStatsTest {
    private fun song(id: String, artist: String, album: String, created: String, year: Int?, duration: Int, suffix: String) =
        Song(id, "Song $id", artist, "ar-$artist", album, "al-$album", null, duration, year = year, suffix = suffix, created = created, size = 1_000_000)

    @Test fun countsGrowthDecadesAndFormats() {
        val songs = listOf(
            song("1", "A", "X", "2025-01-03T10:00:00Z", 1984, 200, "flac"),
            song("2", "A", "X", "2025-01-03T11:00:00Z", 1986, 250, "flac"),
            song("3", "B", "Y", "2025-03-10T10:00:00Z", 2003, 700, "mp3"),
        )
        val s = CollectionStats.of(songs, LocalDate.of(2025, 4, 1))
        assertEquals(3, s.songs)
        assertEquals(2, s.albums)
        assertEquals(2, s.artists)
        assertEquals(listOf(YearMonth.of(2025, 1), YearMonth.of(2025, 2), YearMonth.of(2025, 3), YearMonth.of(2025, 4)), s.months)
        assertEquals(listOf(2, 2, 3, 3), s.cumulative)
        assertEquals(LocalDate.of(2025, 1, 3) to 2, s.biggestDay)
        assertEquals(listOf("1980s" to 2, "2000s" to 1), s.decades.map { it.name to it.songs })
        assertEquals("FLAC", s.formats.first().name)
        assertEquals(2f / 3, s.losslessShare, 0.001f)
        assertEquals("3", s.longest?.id)
        assertEquals(1, s.lengths.last().songs)
        assertEquals("A", s.topArtists.first().name)
    }

    @Test fun songsWithNoAddedDateTakeTheirAlbums() {
        val songs = listOf(
            Song("1", "Dated", albumId = "a", created = "2026-02-21T10:00:00Z"),
            Song("2", "Undated", albumId = "b"),
            Song("3", "No album"),
        )
        val dated = CollectionStats.withAlbumDates(songs, mapOf("a" to "2026-01-01T00:00:00Z", "b" to "2026-12-10T08:00:00Z"))
        assertEquals(listOf("2026-02-21T10:00:00Z", "2026-12-10T08:00:00Z", ""), dated.map { it.created })
        val s = CollectionStats.of(dated, today = LocalDate.of(2026, 12, 14))
        assertEquals(1, s.addedThisMonth)
        assertEquals(2, s.addedThisYear)
    }

    @Test fun likedSongsGenresMostLikedFirst() {
        val songs = listOf(
            Song("1", "A", genre = "Metal"), Song("2", "B", genre = "Folk; Metal"),
            Song("3", "C", genre = "Rock and Roll"), Song("4", "D", genre = "metal/Folk"), Song("5", "E"),
        )
        assertEquals(listOf("Metal", "Folk", "Rock and Roll"), com.floe.app.data.SongGenres.top(songs))
        assertTrue(com.floe.app.data.SongGenres.has(songs[3], "Metal"))
        assertEquals(listOf("Folk", "Metal"), com.floe.app.data.SongGenres.of(songs[1]))
    }
}
