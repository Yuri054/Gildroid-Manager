package com.floe.app.api

import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Where your music is, and how to sign in to it. Floe never keeps your password: it keeps
 * [token], an MD5 of the password and [salt], which the Subsonic API accepts in its place.
 * Only servers that can't check a token (some that sign in through LDAP) need
 * [hexPassword], the password in the hex form the API takes.
 */
data class Server(
    val url: String,
    val user: String,
    val salt: String,
    val token: String,
    val hexPassword: String? = null,
) {
    /** The query string that signs every request. */
    fun authQuery(): String = buildString {
        append("u=").append(enc(user))
        if (hexPassword != null) append("&p=enc:").append(hexPassword)
        else append("&t=").append(token).append("&s=").append(salt)
        append("&v=").append(API_VERSION).append("&c=").append(CLIENT)
    }

    /** The address of an API method, with its parameters (repeated keys allowed). */
    fun endpoint(method: String, params: List<Pair<String, Any?>> = emptyList()): String = buildString {
        append(url).append("/rest/").append(method).append("?").append(authQuery()).append("&f=json")
        for ((k, v) in params) if (v != null) append("&").append(k).append("=").append(enc(v.toString()))
    }

    /**
     * A song's audio. [maxBitRate] 0 streams the file as it is; otherwise the server
     * converts it to MP3 at no more than that many kbps, and estimates its length so the
     * player can seek in it (a converted stream otherwise has none).
     */
    fun streamUrl(id: String, maxBitRate: Int): String = buildString {
        append(url).append("/rest/stream?").append(authQuery()).append("&id=").append(enc(id))
        if (maxBitRate > 0) append("&maxBitRate=").append(maxBitRate).append("&format=mp3&estimateContentLength=true")
        else append("&format=raw")
    }

    fun coverUrl(coverArt: String, size: Int): String =
        "$url/rest/getCoverArt?${authQuery()}&id=${enc(coverArt)}&size=$size"

    companion object {
        const val API_VERSION = "1.16.1"
        const val CLIENT = "Floe"

        /** Signs in with [password] by token, with a fresh salt. */
        fun withPassword(url: String, user: String, password: String): Server {
            val salt = newSalt()
            return Server(normalizeUrl(url), user.trim(), salt, md5(password + salt))
        }

        /** For servers that refuse tokens: the password itself, hex-encoded. */
        fun withHexPassword(url: String, user: String, password: String): Server =
            Server(normalizeUrl(url), user.trim(), "", "", hex(password.toByteArray(Charsets.UTF_8)))

        /**
         * "music.example.com" -> "https://music.example.com"; drops a trailing slash or
         * "/rest", and keeps a port or a path the server lives under.
         */
        fun normalizeUrl(input: String): String {
            var u = input.trim()
            if (!u.contains("://")) u = "https://$u"
            u = u.trimEnd('/')
            if (u.endsWith("/rest", ignoreCase = true)) u = u.dropLast(5).trimEnd('/')
            // "/app" (Navidrome's web player address, as copied from the browser) isn't the API's place.
            if (u.endsWith("/app", ignoreCase = true) || u.contains("/app/#")) u = u.substringBefore("/app")
            return u
        }

        fun md5(s: String): String = hex(MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8)))

        private fun newSalt(): String {
            val bytes = ByteArray(8)
            SecureRandom().nextBytes(bytes)
            return hex(bytes)
        }

        private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    }
}

/**
 * The name a server cover is kept under on the phone: the user, the cover and the size. Not
 * its full address, which holds the server's address and the sign-in's token, so saved
 * covers outlast signing in again or reaching the server at another address. Other pictures
 * keep their address.
 */
fun coverCacheKey(url: String): String {
    val at = url.indexOf(COVER_PATH)
    if (at < 0) return url
    val p = url.substring(at + COVER_PATH.length).split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
    return "cover:${p["u"]}:${p["id"]}:${p["size"]}"
}

private const val COVER_PATH = "/rest/getCoverArt?"
