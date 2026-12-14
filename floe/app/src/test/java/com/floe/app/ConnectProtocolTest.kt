package com.floe.app

import com.floe.app.api.Server
import com.floe.app.api.Song
import com.floe.app.connect.ConnectProtocol
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectProtocolTest {
    private val home = Server("https://music.example.com", "me", "aa", "tok1")
    private val bandcamp = Server("http://192.168.1.9:4533", "me", "bb", "tok2")

    @Test fun aSignInIsReadBackAndMatchedToTheSameAccount() {
        val sent = ConnectProtocol.auth(Server("https://MUSIC.example.com/", "Me", "cc", "tok3"))
        val claimed = ConnectProtocol.authFrom(JSONObject(sent.toString()))!!
        assertEquals("cc", claimed.salt)
        // Another device's sign-in to the same server as the same person.
        assertEquals("", ConnectProtocol.accountKey(claimed, mapOf("" to home, "sab1" to bandcamp)))
        assertEquals("sab1", ConnectProtocol.accountKey(ConnectProtocol.authFrom(ConnectProtocol.auth(bandcamp))!!, mapOf("" to home, "sab1" to bandcamp)))
        // Someone else, or another server.
        assertNull(ConnectProtocol.accountKey(Server(home.url, "you", "x", "y"), mapOf("" to home)))
        assertNull(ConnectProtocol.accountKey(Server("https://other.example.com", "me", "x", "y"), mapOf("" to home)))
        // No proof at all.
        assertNull(ConnectProtocol.authFrom(JSONObject().put("server", home.url).put("user", "me")))
    }

    @Test fun songsKeepTheirServerAcrossDevices() {
        val queue = listOf(
            Song("1", "One", albumId = "al1", coverArt = "al1"),
            Song("sab1::7", "Seven", albumId = "sab1::al7", coverArt = "sab1::al7"),
            Song("sxyz::9", "Nine"), // a server only the sender has
            Song("2", "Two"),
        )
        val sent = ConnectProtocol.songsToJson(queue, home, mapOf("sab1" to bandcamp, "sxyz" to Server("https://x.example.com", "me", "s", "t")))
        assertEquals("7", sent.getJSONObject(1).getString("id"))
        assertEquals(bandcamp.url, sent.getJSONObject(1).getString("server"))

        // The other device has the same two servers, the second under its own key.
        val (songs, index) = ConnectProtocol.songsFromJson(sent, 2, mapOf("" to home, "sqq2" to bandcamp))
        assertEquals(listOf("1", "sqq2::7", "2"), songs.map { it.id })
        assertEquals("sqq2::al7", songs[1].albumId)
        // It was on Nine, which it can't play, so it goes on from the next it can.
        assertEquals(2, index)
    }
}
