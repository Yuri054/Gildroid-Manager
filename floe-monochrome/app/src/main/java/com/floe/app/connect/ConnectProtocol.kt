package com.floe.app.connect

import com.floe.app.api.Server
import com.floe.app.api.ServerLinks
import com.floe.app.api.Song
import org.json.JSONArray
import org.json.JSONObject

/**
 * Floe Connect: playing on another Floe (a phone, a computer, a TV) on the same Wi-Fi, as
 * floe/docs/connect.md describes for other Floe apps to follow. Devices show themselves over
 * mDNS as [SERVICE_TYPE] and talk plain HTTP with JSON. A device only takes orders from someone
 * signed in to one of its servers as the same person, proved by that server accepting the
 * sender's sign-in.
 *
 * This file is the part that's the same everywhere: what's sent, and how it's read.
 */
object ConnectProtocol {
    const val VERSION = 1
    const val SERVICE_TYPE = "_floe-connect._tcp."
    const val DEFAULT_PORT = 47700

    /** A Floe found on the network. [kind] is "phone", "tablet", "computer", "tv" or "speaker". */
    data class Device(val id: String, val name: String, val kind: String, val host: String, val port: Int)

    // ---- Sign-in ----

    /** The proof a sender sends: its sign-in to [server] (a token, never the password). */
    fun auth(server: Server): JSONObject = JSONObject()
        .put("server", server.url).put("user", server.user)
        .apply {
            if (server.hexPassword != null) put("hex", server.hexPassword)
            else put("salt", server.salt).put("token", server.token)
        }

    /** The sign-in a request claims, or null if it has none. */
    fun authFrom(o: JSONObject?): Server? {
        o ?: return null
        val url = o.optString("server").ifBlank { return null }
        val user = o.optString("user").ifBlank { return null }
        val hex = o.optString("hex").ifBlank { null }
        val salt = o.optString("salt")
        val token = o.optString("token")
        if (hex == null && (salt.isBlank() || token.isBlank())) return null
        return Server(Server.normalizeUrl(url), user, salt, token, hex)
    }

    private fun sameUrl(a: String, b: String) = Server.normalizeUrl(a).equals(Server.normalizeUrl(b), ignoreCase = true)

    /** Which of [mine] (by key, "" for the one signed in to) [claimed] is the same account on, or null. */
    fun accountKey(claimed: Server, mine: Map<String, Server>): String? =
        mine.entries.firstOrNull { (_, s) -> sameUrl(s.url, claimed.url) && s.user.equals(claimed.user, ignoreCase = true) }?.key

    // ---- Songs ----

    /** The key and plain id of [id], with [others] as the sender's other servers. */
    private fun split(id: String, others: Map<String, Server>): Pair<String, String> {
        val at = id.indexOf(ServerLinks.SEP)
        if (at > 0) {
            val key = id.substring(0, at)
            if (key in others) return key to id.substring(at + ServerLinks.SEP.length)
        }
        return "" to id
    }

    /** [songs] as sent: each with its ids as its own server knows them, and that server's address. */
    fun songsToJson(songs: List<Song>, home: Server, others: Map<String, Server>): JSONArray {
        val out = JSONArray()
        songs.forEach { s ->
            val (key, id) = split(s.id, others)
            val server = if (key.isEmpty()) home else others.getValue(key)
            fun plain(x: String?) = x?.let { split(it, others).second }
            out.put(
                s.copy(id = id, artistId = plain(s.artistId), albumId = plain(s.albumId), coverArt = plain(s.coverArt))
                    .toJson().put("server", server.url),
            )
        }
        return out
    }

    /**
     * Songs as received, with their ids as this device knows them ([mine]: its servers by key),
     * and [index] moved to match: songs from servers this device hasn't got are left out.
     */
    fun songsFromJson(array: JSONArray, index: Int, mine: Map<String, Server>): Pair<List<Song>, Int> {
        val songs = ArrayList<Song>()
        var newIndex = -1
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val url = o.optString("server")
            val key = mine.entries.firstOrNull { sameUrl(it.value.url, url) }?.key ?: continue
            if (i >= index && newIndex < 0) newIndex = songs.size
            val s = Song.from(o)
            fun t(x: String?) = x?.let { ServerLinks.tag(key, it) }
            songs += s.copy(id = ServerLinks.tag(key, s.id), artistId = t(s.artistId), albumId = t(s.albumId), coverArt = t(s.coverArt))
        }
        return songs to (if (newIndex < 0) 0 else newIndex)
    }

    // ---- Messages ----

    /** Hands the music over: [songs] from [index], [positionMs] into it. */
    fun playRequest(
        auth: JSONObject, from: Pair<String, String>, songs: JSONArray, index: Int, positionMs: Long, playing: Boolean,
    ): JSONObject = JSONObject()
        .put("protocol", VERSION).put("auth", auth)
        .put("from", JSONObject().put("id", from.first).put("name", from.second))
        .put("songs", songs).put("index", index).put("positionMs", positionMs).put("playing", playing)

    /** "play", "pause", "next", "previous", or "seek" (to [positionMs]). */
    fun controlRequest(auth: JSONObject, action: String, positionMs: Long? = null): JSONObject = JSONObject()
        .put("protocol", VERSION).put("auth", auth).put("action", action)
        .apply { positionMs?.let { put("positionMs", it) } }

    val actions = setOf("play", "pause", "next", "previous", "seek")
}
