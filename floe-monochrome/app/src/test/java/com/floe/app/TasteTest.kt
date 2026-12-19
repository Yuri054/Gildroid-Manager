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
    private fun play(song: String, artist: String, daysAgo: Int, seconds: Int, context: String? = null, genre: String = "Rock") =
        Play(song, "Title $song", artist, "ar-$artist", "$artist LP", "al-$artist", null, genre, 200,
            now - daysAgo * day, seconds * 1000L, counted = seconds >= 80, context = context)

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

    @Test fun skippingYourOwnPicksIsNotNow() {
        // Early skips in your own playlist don't count against; the same skips of Floe's picks do.
        val own = (1..8).map { play("x$it", "Moody", it, 4, context = "yours") }
        assertFalse(Taste.build(own, emptyList(), now).skips("Moody"))
        val floe = (1..8).map { play("x$it", "Moody", it, 4, context = "radio") }
        assertTrue(Taste.build(floe, emptyList(), now).skips("Moody"))
    }

    @Test fun lateAndAllTimeAreKeptApart() {
        val old = (1..12).map { play("o$it", "Old Fave", 200 + it, 150, genre = "Jazz") }
        val new = (1..12).map { play("n$it", "New Thing", it, 150, genre = "Techno") }
        val t = Taste.build(old + new, emptyList(), now)
        assertTrue(t.recentArtists.none { it.second == "Old Fave" })
        assertTrue(t.recentArtists.any { it.second == "New Thing" })
        assertTrue(t.lately.all { it.artist == "New Thing" })
        assertTrue(t.allTime.all { it.artist == "Old Fave" })
        assertTrue(t.recentGenres.first() == "Techno")
    }

    @Test fun exploringMoreWhenItLands() {
        val start = Taste.build(emptyList(), emptyList(), now).exploreRate
        val landed = (1..6).map { play("e$it", "Far", it, 150) }
        val missed = (1..6).map { play("e$it", "Far", it, 3, context = "radio") }
        val ids = (1..6).map { "e$it" }.toSet()
        assertTrue(Taste.build(landed, emptyList(), now, explored = ids).exploreRate > start)
        assertTrue(Taste.build(missed, emptyList(), now, explored = ids).exploreRate < start)
        assertTrue(Taste.build(emptyList(), emptyList(), now, explored = ids, exploredRejected = 6).exploreRate < start)
    }
}
