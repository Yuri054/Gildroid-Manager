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
     * converts it to [convertTo] (MP3, or Opus for gapless playback) at no more than that many kbps, and estimates its length so the
     * player can seek in it (a converted stream otherwise has none).
     */
    fun streamUrl(id: String, maxBitRate: Int): String {
        // A song from another of your servers streams from there.
        ServerLinks.route(id)?.let { (other, raw) -> return other.streamUrl(raw, maxBitRate) }
        return plainStreamUrl(id, maxBitRate)
    }

    private fun plainStreamUrl(id: String, maxBitRate: Int): String = buildString {
        append(url).append("/rest/stream?").append(authQuery()).append("&id=").append(enc(id))
        if (maxBitRate > 0) {
            append("&maxBitRate=").append(maxBitRate).append("&format=").append(convertTo)
            // A guessed length lets the player skip through MP3. Ogg Opus it misleads: the player
            // works out how long the song is by reading near the "end", which the server can't
            // send of a song it's converting, so a six-minute song came out as a minute. Without
            // one, Opus can't be skipped through until it's loaded, and its length comes from the library.
            if (convertTo == "mp3") append("&estimateContentLength=true")
        }
        else append("&format=raw")
    }

    fun coverUrl(coverArt: String, size: Int): String {
        // A cover from another of your servers comes from there, marked so it's kept apart.
        ServerLinks.route(coverArt)?.let { (other, raw) -> return other.coverUrl(raw, size) + "&floe=" + ServerLinks.keyOf(coverArt) }
        return "$url/rest/getCoverArt?${authQuery()}&id=${enc(coverArt)}&size=$size"
    }

    companion object {
        /**
         * What the server converts songs to: "opus" with gapless playback on (Android 10 and
         * later play it), else "mp3". Set from Settings by FloeApp.
         */
        @Volatile var convertTo: String = "mp3"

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

        /**
         * [link] (made by the server at [serverUrl]) moved to [publicAddress]: "http://100.64.0.1:4533/share/abc"
         * with "https://box.tail1234.ts.net" becomes "https://box.tail1234.ts.net/share/abc".
         */
        fun publicLink(link: String, serverUrl: String, publicAddress: String?): String {
            val public = publicAddress?.trim()?.takeIf { it.isNotEmpty() }?.let(::normalizeUrl)?.trimEnd('/') ?: return link
            val base = serverUrl.trimEnd('/')
            if (link.startsWith(base)) return public + link.removePrefix(base)
            val path = runCatching { java.net.URI(link) }.getOrNull()?.let { u ->
                u.rawPath.orEmpty() + (u.rawQuery?.let { "?$it" } ?: "")
            } ?: return link
            // The server named itself by another address; keep only what's after the server's own path.
            val basePath = runCatching { java.net.URI(base).rawPath.orEmpty() }.getOrDefault("").trimEnd('/')
            return public + if (basePath.isNotEmpty() && path.startsWith(basePath)) path.removePrefix(basePath) else path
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
    return "cover:${p["u"]}:${p["id"]}:${p["size"]}" + (p["floe"]?.let { ":$it" } ?: "")
}

private const val COVER_PATH = "/rest/getCoverArt?"

/**
 * Your other servers, for music from more than one. Things from the first server you signed in
 * to keep their ids as the server gives them; things from another carry its key in front, as
 * "key::id", so ids from different servers never clash and each is asked of its own server.
 */
object ServerLinks {
    const val SEP = "::"

    /** The other servers, by key (set from Settings). */
    @Volatile var others: Map<String, Server> = emptyMap()

    fun tag(key: String, id: String): String = if (key.isEmpty()) id else key + SEP + id

    /** The server key an id belongs to: empty for the first server. */
    fun keyOf(id: String): String {
        val at = id.indexOf(SEP)
        return if (at <= 0) "" else id.substring(0, at).takeIf { it in others || looksLikeKey(it) }.orEmpty()
    }

    /** The id as its own server knows it. */
    fun raw(id: String): String = if (keyOf(id).isEmpty()) id else id.substringAfter(SEP)

    /** For an id from another server: that server and the id as it knows it. */
    fun route(id: String): Pair<Server, String>? {
        val key = keyOf(id).ifEmpty { return null }
        val server = others[key] ?: return null
        return server to id.substringAfter(SEP)
    }

    /**
     * Navidrome's id for an artist's picture ("ar-" and their id), asked of the artist's own
     * server: the "ar-" goes inside the server's key, not in front of it.
     */
    fun artistCover(artistId: String): String = tag(keyOf(artistId), "ar-" + raw(artistId))

    /** Keys are "s" and a few letters or digits (see Settings.addServer). */
    fun looksLikeKey(s: String): Boolean = s.length in 3..8 && s[0] == 's' && s.all { it.isLetterOrDigit() }
}
