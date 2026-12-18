package com.floe.app

import com.floe.app.data.Period
import com.floe.app.data.Play
import com.floe.app.data.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class StatsTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun play(song: String, artist: String, time: Long, minutes: Int = 3, counted: Boolean = true, genre: String? = "Rock", album: String = "$artist LP") =
        Play(song, "Title $song", artist, "ar-$artist", album, "al-$album", "cov-$album", genre, 200, time, minutes * 60_000L, counted)

    private val log = listOf(
        play("a", "Abba", at(2026, 10, 30)),
        play("a", "Abba", at(2026, 11, 1, 8)),
        play("a", "Abba", at(2026, 11, 2, 8)),
        play("b", "Beck", at(2026, 11, 2, 22), genre = "Alternative"),
        play("b", "Beck", at(2026, 11, 3, 22), genre = "Alternative"),
        play("b", "Beck", at(2026, 11, 3, 22), genre = "alternative "),
        play("c", "Cher", at(2026, 11, 10, 22), minutes = 0, counted = false),
        play("a", "Abba", at(2026, 12, 1)),
    )

    @Test fun monthTotalsAndTops() {
        val s = Stats.of(log, Period.month(YearMonth.of(2026, 11), zone), zone)
        assertEquals(5, s.plays)
        assertEquals(1, s.skips)
        assertEquals(15, s.minutes)
        assertEquals(listOf("Beck", "Abba"), s.topArtists.map { it.title })
        assertEquals(3, s.topArtists[0].plays)
        assertEquals("ar-Beck", s.topArtists[0].id)
        assertEquals(listOf("b", "a"), s.topSongs.map { it.key })
        // Genres group regardless of case and spaces.
        assertEquals(listOf("alternative", "rock"), s.topGenres.map { it.key })
        assertEquals(22, s.peakHour)
        assertEquals(30, s.byPart.size)
        assertEquals(6, s.byPart[1])
        assertEquals(3, s.longestStreak)
        // Abba was first heard in October; Beck is new in November. Cher was only skipped.
        assertEquals(listOf("Beck"), s.newArtists.map { it.title })
        assertEquals("a", s.first?.songId)
    }

    @Test fun yearAndAllTime() {
        val y = Stats.of(log, Period.year(2026, zone), zone)
        assertEquals(7, y.plays)
        assertEquals(12, y.byPart.size)
        assertEquals(15, y.byPart[10])
        val all = Stats.of(log, Period.ALL, zone)
        assertEquals(7, all.plays)
        assertTrue(all.newArtists.isEmpty())
    }

    @Test fun rewindsNeedEnoughListens() {
        val r = Stats.rewinds(log, zone, minPlays = 3)
        assertEquals(listOf("2026", "2026-11"), r.map { it.key })
        assertEquals(Period.Kind.YEAR, Period.parse("2026", zone)?.kind)
        assertEquals(Period.Kind.MONTH, Period.parse("2026-11", zone)?.kind)
        assertEquals(null, Period.parse("nonsense", zone))
    }

    @Test fun listenerKinds() {
        assertEquals("Night owl", Stats.listenerKind(23).first)
        assertEquals("Night owl", Stats.listenerKind(2).first)
        assertEquals("Early riser", Stats.listenerKind(6).first)
    }
}
