package com.floe.app

import com.floe.app.api.Album
import com.floe.app.api.Dedup
import com.floe.app.api.MergedSubsonic
import com.floe.app.api.Playlist
import com.floe.app.api.Subsonic
import com.floe.app.api.Server
import com.floe.app.api.ServerLinks
import com.floe.app.api.Song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking

class MultiServerTest {
    private val other = Server("https://two.example.com", "me", "salt", "token")

    @After fun forget() { ServerLinks.others = emptyMap() }

    @Test fun idsFromOtherServersLeadBackToThem() {
        ServerLinks.others = mapOf("sab12" to other)
        assertEquals("abc", ServerLinks.tag("", "abc"))
        assertEquals("sab12::abc", ServerLinks.tag("sab12", "abc"))
        assertEquals("sab12", ServerLinks.keyOf("sab12::abc"))
        assertEquals("", ServerLinks.keyOf("abc"))
        assertEquals("abc", ServerLinks.raw("sab12::abc"))
        assertEquals("abc", ServerLinks.raw("abc"))
        assertEquals(other to "abc", ServerLinks.route("sab12::abc"))
        assertNull(ServerLinks.route("abc"))
    }

    @Test fun streamsAndCoversComeFromTheirOwnServer() {
        ServerLinks.others = mapOf("sab12" to other)
        val home = Server("https://one.example.com", "me", "salt", "token")
        assertTrue(home.streamUrl("sab12::song", 0).startsWith("https://two.example.com/rest/stream?"))
        assertTrue(home.streamUrl("song", 0).startsWith("https://one.example.com/rest/stream?"))
        val cover = home.coverUrl("sab12::al-1", 300)
        assertTrue(cover.startsWith("https://two.example.com/rest/getCoverArt?"))
        assertTrue(cover.contains("id=al-1"))
        // Kept apart from the first server's cover with the same id.
        assertEquals("cover:me:al-1:300:sab12", com.floe.app.api.coverCacheKey(cover))
        assertEquals("cover:me:al-1:300", com.floe.app.api.coverCacheKey(home.coverUrl("al-1", 300)))
    }

    @Test fun theSameMusicShowsOnceFromTheHighestServer() {
        val first = listOf(Song("1", "Paranoid", artist = "Black Sabbath", album = "Paranoid"))
        val second = listOf(
            Song("s::9", "paranoid", artist = "Black  Sabbath", album = "Paranoid!"),
            Song("s::10", "Iron Man", artist = "Black Sabbath", album = "Paranoid"),
        )
        assertEquals(listOf("1", "s::10"), Dedup.songs(listOf(first, second)).map { it.id })
        assertEquals(listOf("s::9", "s::10"), Dedup.songs(listOf(second, first)).map { it.id })

        val albums = Dedup.albums(listOf(listOf(Album("a", "Café Tacvba", "Café Tacvba")), listOf(Album("s::b", "Cafe Tacvba", "Cafe Tacvba"))))
        assertEquals(listOf("a"), albums.map { it.id })
    }

    @Test fun listsWithNoSharedOrderTakeTurns() {
        val a = listOf("a1", "a2", "a3")
        val b = listOf("b1", "a2", "b2")
        val kept = Dedup.firstWins(listOf(a, b)) { it }
        assertEquals(listOf("a1", "b1", "a2", "a3", "b2"), Dedup.interleave(listOf(a, b), kept))
    }

    private class Lists(server: Server, val names: List<String>) : Subsonic(server) {
        override suspend fun playlists() = names.map { Playlist(it, it) }
    }

    @Test fun otherServersPlaylistsShowOnlyWhenTurnedOn() = runBlocking {
        val home = Lists(Server("https://one.example.com", "me", "s", "t"), listOf("mine"))
        val bandcamp = Lists(other, listOf("Mix 1"))
        val off = MergedSubsonic(home, listOf("" to home, "sb" to bandcamp))
        assertEquals(listOf("mine"), off.playlists().map { it.name })
        val on = MergedSubsonic(home, listOf("" to home, "sb" to bandcamp), playlistKeys = setOf("sb"))
        assertEquals(listOf("mine", "Mix 1"), on.playlists().map { it.name })
    }

    private class Library(server: Server, val all: List<Song>) : Subsonic(server) {
        override suspend fun searchSongs(query: String, count: Int, offset: Int) = all.drop(offset).take(count)
    }

    @Test fun pagingThroughTwoServersMissesNothing() = runBlocking {
        // 1,000 songs on one, 400 on the other, 150 of them on both.
        val home = Library(Server("https://one.example.com", "me", "s", "t"), (0 until 1000).map { Song("h$it", "Song $it", artist = "A") })
        val two = Library(other, (850 until 1250).map { Song("t$it", "Song $it", artist = "A") })
        val merged = MergedSubsonic(home, listOf("" to home, "sb" to two))
        val all = ArrayList<Song>()
        var offset = 0
        while (true) {
            val page = merged.searchSongs("", 500, offset)
            all += page
            if (page.size < 500) break
            offset += page.size
        }
        assertEquals(1250, all.map { it.title }.distinct().size)
        assertEquals(1250, all.size)
    }

    private class Shelf(server: Server, val all: List<Song>) : Subsonic(server) {
        val added = ArrayList<String>()
        override suspend fun searchSongs(query: String, count: Int, offset: Int) = all.filter { it.title.contains(query, ignoreCase = true) }
        override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) { added += songIds }
    }

    @Test fun aSongFromAnotherServerGoesInAsYourServersOwnCopy() = runBlocking {
        val home = Shelf(Server("https://one.example.com", "me", "s", "t"), listOf(Song("h1", "Rókátanc", artist = "Vox Vulgaris")))
        val bandcamp = Shelf(other, emptyList())
        val merged = MergedSubsonic(home, listOf("" to home, "sbc1" to bandcamp))
        merged.know(listOf(Song("sbc1::b9", "Rókátanc", artist = "Vox Vulgaris")))
        merged.addToPlaylist("p1", listOf("sbc1::b9"))
        assertEquals(listOf("h1"), home.added)
    }

    @Test
    fun anArtistsPictureIsAskedOfTheirOwnServer() {
        assertEquals("ar-42", com.floe.app.api.ServerLinks.artistCover("42"))
        assertEquals("sbc1::ar-42", com.floe.app.api.ServerLinks.artistCover("sbc1::42"))
    }
}
