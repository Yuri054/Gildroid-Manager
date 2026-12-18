package com.floe.app

import com.floe.app.api.Album
import com.floe.app.api.Server
import com.floe.app.api.Song
import com.floe.app.api.Subsonic
import com.floe.app.api.SubsonicException
import com.floe.app.api.list
import com.floe.app.data.QueueStore
import com.floe.app.data.SavedQueue
import com.floe.app.player.ScrobbleTracker
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException

class ApiTest {
    @Test
    fun addressesAreTidied() {
        assertEquals("https://music.example.com", Server.normalizeUrl("music.example.com"))
        assertEquals("http://192.168.1.20:4533", Server.normalizeUrl(" http://192.168.1.20:4533/ "))
        assertEquals("https://example.com/navidrome", Server.normalizeUrl("https://example.com/navidrome/rest/"))
        assertEquals("http://nas:4533", Server.normalizeUrl("http://nas:4533/app/#/album/all"))
        assertEquals("http://nas:4533", Server.normalizeUrl("http://nas:4533/app"))
    }

    @Test
    fun tokenIsMd5OfPasswordAndSalt() {
        // The example from the Subsonic API documentation.
        assertEquals("26719a1196d2a940705a59634eb18eab", Server.md5("sesame" + "c19b2d"))
        val s = Server.withPassword("nas:4533", "alice", "sesame")
        assertEquals(Server.md5("sesame" + s.salt), s.token)
        assertEquals(16, s.salt.length)
        assertFalse(s.authQuery().contains("sesame"))
        assertNotEquals(s.salt, Server.withPassword("nas:4533", "alice", "sesame").salt)
    }

    @Test
    fun requestsAreSigned() {
        val s = Server("http://nas:4533", "al ice", "abc", "tok")
        val url = s.endpoint("getAlbum", listOf("id" to "a/1", "skip" to null, "songId" to "1", "songId" to "2"))
        assertEquals(
            "http://nas:4533/rest/getAlbum?u=al%20ice&t=tok&s=abc&v=1.16.1&c=Floe&f=json&id=a%2F1&songId=1&songId=2",
            url,
        )
        assertTrue(s.streamUrl("9", 0).endsWith("&id=9&format=raw"))
        assertTrue(s.streamUrl("9", 128).endsWith("&id=9&maxBitRate=128&format=mp3&estimateContentLength=true"))
        assertTrue(s.coverUrl("al-1", 300).endsWith("&id=al-1&size=300"))
        val hex = Server.withHexPassword("nas", "bob", "pw")
        assertTrue(hex.authQuery().startsWith("u=bob&p=enc:7077&v="))
    }

    @Test
    fun repliesAreUnwrapped() {
        val ok = Subsonic.parse("""{"subsonic-response":{"status":"ok","version":"1.16.1","albumList2":{"album":[{"id":"1","name":"A"}]}}}""")
        assertEquals("A", Album.from(ok.getJSONObject("albumList2").list("album").single()).name)
        try {
            Subsonic.parse("""{"subsonic-response":{"status":"failed","error":{"code":40,"message":"Wrong username or password"}}}""")
            fail()
        } catch (e: SubsonicException) {
            assertEquals(40, e.code)
            assertEquals("Wrong username or password.", e.message)
        }
        try {
            Subsonic.parse("<html>Not here</html>")
            fail()
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("Subsonic"))
        }
    }

    @Test
    fun xmlRepliesReadLikeJsonOnes() {
        // As Bandcamp's server has answered some calls, though asked for JSON.
        val starred = Subsonic.parse(
            """<?xml version="1.0" encoding="UTF-8"?>
            <subsonic-response xmlns="http://subsonic.org/restapi" status="ok" version="1.16.1">
              <starred2>
                <song id="t1" title="Stella Splendens" artist="Vox Vulgaris" album="Live" duration="210" starred="2026-12-14T21:00:00Z"/>
                <song id="t2" title="Second" artist="Vox Vulgaris"/>
                <album id="a1" name="Live" artist="Vox Vulgaris"/>
              </starred2>
            </subsonic-response>""",
        )
        val songs = starred.optJSONObject("starred2").list("song").map(Song::from)
        assertEquals(listOf("Stella Splendens", "Second"), songs.map { it.title })
        assertEquals(210, songs[0].duration)
        assertEquals("Live", Album.from(starred.optJSONObject("starred2").list("album").single()).name)
        // Text inside an element is its value, as a biography is.
        val info = Subsonic.parse("""<subsonic-response status="ok"><artistInfo2><biography>From Sweden.</biography></artistInfo2></subsonic-response>""")
        assertEquals("From Sweden.", info.optJSONObject("artistInfo2").optString("biography"))
        // A failure still says why.
        try {
            Subsonic.parse("""<subsonic-response status="failed"><error code="70" message="Not found"/></subsonic-response>""")
            fail()
        } catch (e: SubsonicException) {
            assertEquals(70, e.code)
        }
        // A change answered with nothing at all went through.
        assertEquals("ok", Subsonic.parse("  ").optString("status"))
    }

    @Test
    fun aLoneObjectCountsAsAList() {
        val o = JSONObject("""{"song":{"id":"1","title":"Only"},"none":null}""")
        assertEquals(1, o.list("song").size)
        assertTrue(o.list("none").isEmpty())
        assertTrue(o.list("missing").isEmpty())
        assertTrue((null as JSONObject?).list("song").isEmpty())
    }

    @Test
    fun songsAreRead() {
        val s = Song.from(
            JSONObject(
                """{"id":"s1","parent":"al1","title":"Lake","album":"Ice","artist":"Floe","track":3,"year":2024,
                   "coverArt":"al-al1","duration":201,"discNumber":1,"starred":"2024-01-01T00:00:00Z","artistId":"ar1","suffix":"flac"}""",
            ),
        )
        assertEquals("al1", s.albumId)
        assertEquals(3, s.track)
        assertTrue(s.starred)
        assertEquals(201, s.duration)
        val back = Song.from(s.toJson())
        assertEquals(s, back)
        val bare = Song.from(JSONObject("""{"id":"x"}"""))
        assertEquals("Untitled", bare.title)
        assertNull(bare.track)
        assertFalse(bare.starred)
    }

    @Test
    fun aListenCountsAfterFortyPercentOrFourMinutes() {
        var now = 0L
        val t = ScrobbleTracker { now }
        t.start("a", durationSec = 200, wallClockMs = 1_000, playing = true)
        now = 79_000
        assertNull(t.due())
        assertFalse(t.counts())
        now = 80_000
        assertTrue(t.counts()) // skipped now, it still counts
        assertEquals("a", t.due())
        assertNull(t.due()) // only once
        assertEquals(1_000, t.startedAt)

        // Long songs: four minutes is enough; time paused doesn't count.
        t.start("b", durationSec = 3600, wallClockMs = 0, playing = true)
        now += 120_000
        t.setPlaying(false)
        now += 600_000
        assertNull(t.due())
        t.setPlaying(true)
        now += 120_000
        assertEquals("b", t.due())

        // Very short songs never count.
        t.start("c", durationSec = 20, wallClockMs = 0, playing = true)
        now += 20_000
        assertNull(t.due())
    }

    @Test
    fun theQueueIsKept() {
        val dir = java.nio.file.Files.createTempDirectory("floe").toFile()
        try {
            val store = QueueStore(File(dir, "queue.json"))
            assertNull(store.load())
            val songs = listOf(Song("1", "One", artist = "A", duration = 60), Song("2", "Two", albumId = "al", starred = true))
            store.save(SavedQueue(songs, 1, 42_000))
            val back = store.load()!!
            assertEquals(songs, back.songs)
            assertEquals(1, back.index)
            assertEquals(42_000, back.positionMs)
            store.clear()
            assertNull(store.load())
        } finally {
            dir.deleteRecursively()
        }
    }
}
