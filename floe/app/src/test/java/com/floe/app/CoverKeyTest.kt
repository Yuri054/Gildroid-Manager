package com.floe.app

import com.floe.app.api.Album
import com.floe.app.api.AlbumCovers
import com.floe.app.api.Server
import com.floe.app.api.Song
import com.floe.app.api.coverCacheKey
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverKeyTest {
    @After fun reset() = AlbumCovers.clear()

    @Test fun coverKeyIgnoresAddressAndSignIn() {
        val a = Server.withPassword("https://music.example.com", "me", "pw")
        val b = Server.withPassword("http://192.168.1.5:4533", "me", "pw")
        assertEquals(coverCacheKey(a.coverUrl("al-1_5f", 600)), coverCacheKey(b.coverUrl("al-1_5f", 600)))
        assertEquals("cover:me:al-1_5f:600", coverCacheKey(a.coverUrl("al-1_5f", 600)))
        assertEquals("cover:me:al-1_5f:300", coverCacheKey(a.coverUrl("al-1_5f", 300)))
        assertEquals("https://upload.wikimedia.org/x.jpg", coverCacheKey("https://upload.wikimedia.org/x.jpg"))
    }

    @Test fun songsUseTheirAlbumsCover() {
        val song = JSONObject("""{"id":"s1","title":"One","albumId":"a1","coverArt":"mf-s1_9"}""")
        assertEquals("mf-s1_9", Song.from(song).coverArt)
        Album.from(JSONObject("""{"id":"a1","name":"LP","coverArt":"al-a1_7"}"""))
        assertEquals("al-a1_7", Song.from(song).coverArt)
        AlbumCovers.clear()
        AlbumCovers.load(listOf("a1\tal-a1_8", "broken"))
        assertEquals("al-a1_8", Song.from(song).coverArt)
        assertEquals("a1\tal-a1_8", AlbumCovers.dump())
    }
}
