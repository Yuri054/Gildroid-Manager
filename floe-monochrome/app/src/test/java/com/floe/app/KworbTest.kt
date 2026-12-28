package com.floe.app

import com.floe.app.api.GlobalCounts
import com.floe.app.api.Kworb
import com.floe.app.api.MusicBrainz
import com.floe.app.api.PlayCounts
import com.floe.app.api.Song
import com.floe.app.data.PopularSongs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KworbTest {
    private fun track(title: String, n: String, star: String = "") =
        """<tr><td class="text"><div>$star<a href="https://open.spotify.com/track/7bjetLLyjFLEBQWq1heOCx" target="_blank">$title</a></div></td><td>$n</td><td>213,551</td></tr>"""

    private val page = Kworb.parsePage(
        """<table><tr><th></th><th>Total</th></tr><tr><td>Streams</td><td>5,970,802,962</td><td>1</td></tr><tr><td>Daily</td><td>1,727,789</td></tr></table>
        <table><tr><th>Song Title</th><th>Streams</th></tr>""" + track("The Trooper - 2015 Remaster", "667,509,272") + "\n" +
            track("The Trooper - Live", "1,000") + track("Can I Play with Madness &amp; More", "12,000") + track("Can&#39;t", "7") +
            track("State Of Unrest", "15,606,022", "* ") + "</table>",
    )

    @Test fun readsAPage() {
        assertEquals(5_970_802_962L, page.streams)
        assertEquals(667_509_272L, page.songs[PlayCounts.key("The Trooper")])
        assertEquals(12_000L, page.songs[PlayCounts.key("Can I Play With Madness & More")])
        assertEquals(7L, page.songs[PlayCounts.key("Can't")])
        assertEquals(15_606_022L, page.songs[PlayCounts.key("State of Unrest")])
    }

    @Test fun readsTheListsAndKeepsThem() {
        val all = Kworb.parseLists(
            """<tr><td class="text"><div><a href="artist/6mdi_songs.html">Iron Maiden</a></div></td><td>5,977.4</td><td>1.642</td></tr><tr><td><a href="artist/1Yox_songs.html">Megadeth</a></td><td>3,378.4</td></tr>""",
            """<tr><td>1</td><td class="text"><div><a href="artist/6mdi_songs.html">Iron Maiden</a></div></td><td>8,604,472</td><td>-3</td></tr>""",
        )
        assertEquals(listOf(Kworb.Listed("6mdi", "Iron Maiden", 8_604_472), Kworb.Listed("1Yox", "Megadeth", null)), all)
        assertEquals(all, Kworb.read(Kworb.write(all)))
    }

    @Test fun namesMatchHoweverTheyreWritten() {
        assertEquals(Kworb.name("Florence + The Machine"), Kworb.name("Florence and the Machine"))
        assertEquals(Kworb.name("The Doors"), Kworb.name("Doors"))
        assertEquals(Kworb.name("Motörhead"), Kworb.name("Motorhead"))
        assertTrue(Kworb.name("Betrayed") != Kworb.name("The Betrayed Ones"))
    }

    @Test fun anotherArtistOfTheNameIsntTaken() {
        fun songs(vararg t: String) = t.mapIndexed { i, s -> Song("s$i", s, "X") }
        // One title in common isn't enough to go on, unless it's their only one or the id is known.
        assertEquals(0, Kworb.match(page, songs("The Trooper", "Understand"), exact = false))
        assertEquals(1, Kworb.match(page, songs("The Trooper", "Understand"), exact = true))
        assertEquals(1, Kworb.match(page, songs("The Trooper"), exact = false))
        assertEquals(2, Kworb.match(page, songs("The Trooper", "Can't", "Else"), exact = false))
        assertEquals(0, Kworb.match(page, songs("Understand"), exact = true))
    }

    @Test fun findsSpotifyAmongTheLinks() {
        val body = """{"relations":[{"url":{"resource":"https://www.deezer.com/artist/1"}},{"url":{"resource":"https://open.spotify.com/artist/3BM0EaYmkKWuPmmHFUTQHv"}},
            {"ended":true,"url":{"resource":"https://open.spotify.com/artist/old"}}]}"""
        assertEquals(listOf("3BM0EaYmkKWuPmmHFUTQHv"), MusicBrainz.spotifyLinks(body))
    }

    @Test fun withoutPlaysDeezersOrderFillsInAfterTheServers() {
        val pool = listOf("a", "b", "c").map { Song(it, "Song $it", "X") }
        val order = GlobalCounts(null, null, emptyMap(), PlayCounts.DEEZER, mapOf("b" to 5L, "c" to 9L))
        assertEquals(listOf("c", "b"), PopularSongs.rank(pool, emptyList(), order).map { it.id })
        assertEquals(listOf("a", "c", "b"), PopularSongs.rank(pool, pool.take(1), order).map { it.id })
        assertEquals(order, GlobalCounts.from(order.toJson()))
    }
}
