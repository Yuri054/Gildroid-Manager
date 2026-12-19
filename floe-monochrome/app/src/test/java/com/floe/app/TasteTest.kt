package com.floe.app

import com.floe.app.api.Song
import com.floe.app.data.Play
import com.floe.app.data.Taste
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteTest {
    private val now = 1_800_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    /** A play of [song] by [artist], [daysAgo], hearing [seconds] of a 200-second song. */
    private fun play(song: String, artist: String, daysAgo: Int, seconds: Int) =
        Play(song, "Title $song", artist, "ar-$artist", "$artist LP", "al-$artist", null, "Rock", 200,
            now - daysAgo * day, seconds * 1000L, counted = seconds >= 80)

    @Test fun stoppingAtAThirdStillCountsAsLiking() {
        // Someone who usually stops around 35%: their 35% plays count in full.
        val plays = (1..6).map { play("a$it", "Loved", it, 70) } + (1..6).map { play("b$it", "Other", it, 70) }
        val t = Taste.build(plays, emptyList(), now)
        assertTrue(t.artists.any { it.second == "Loved" })
        assertFalse(t.skips("Loved"))
        assertTrue(t.songs.isNotEmpty())
    }

    @Test fun afewEarlySkipsDontLeaveAnArtistOut() {
        val plays = listOf(play("a1", "Loved", 1, 120), play("a2", "Loved", 2, 120)) +
            (1..4).map { play("a3", "Loved", it, 5) }
        assertFalse(Taste.build(plays, emptyList(), now).skips("Loved"))
    }

    @Test fun onlyConsistentEarlySkipsLeaveAnArtistOut() {
        val plays = (1..8).map { play("x$it", "Nope", it, 4) } + (1..5).map { play("a$it", "Loved", it, 150) }
        val t = Taste.build(plays, emptyList(), now)
        assertTrue(t.skips("Nope"))
        assertFalse(t.skips("Loved"))
    }

    @Test fun aLikeOrPlaylistVouchesForAnArtistWhateverIsSkipped() {
        val plays = (1..8).map { play("x$it", "Nope", it, 4) }
        val liked = listOf(Song("x1", "Title x1", artist = "Nope"))
        assertFalse(Taste.build(plays, liked, now).skips("Nope"))
        assertFalse(Taste.build(plays, emptyList(), now, keptSongs = setOf("x2")).skips("Nope"))
        assertFalse(Taste.build(plays, emptyList(), now, keptArtists = listOf("Nope")).skips("Nope"))
    }

    @Test fun comingBackToASongCountsExtra() {
        // Short listens to "fav" on five days beat one full play of "once".
        val plays = (1..5).map { play("fav", "A", it, 40) } + play("once", "B", 1, 200)
        val t = Taste.build(plays, emptyList(), now)
        assertTrue(t.songs.indexOfFirst { it.id == "fav" } < t.songs.indexOfFirst { it.id == "once" })
    }
}
