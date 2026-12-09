package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One line of a song's words; [startMs] is when it's sung, for synced lyrics. */
data class LyricLine(val startMs: Long?, val text: String)

/** A song's words, and where they came from ("your server" or "LRCLIB"). */
data class Lyrics(val lines: List<LyricLine>, val source: String, val instrumental: Boolean = false) {
    val synced: Boolean get() = lines.isNotEmpty() && lines.all { it.startMs != null }

    /** The line being sung at [positionMs], or -1 before the first. */
    fun lineAt(positionMs: Long): Int {
        if (!synced) return -1
        var at = -1
        for (i in lines.indices) { if (lines[i].startMs!! <= positionMs) at = i else break }
        return at
    }
}

object LyricsSources {
    const val SERVER = "your server"
    const val LRCLIB = "LRCLIB"

    /** Sent to LRCLIB, which asks apps to name themselves. */
    var userAgent = "Floe (Android music player)"

    /**
     * OpenSubsonic's getLyricsBySongId answer. Prefers synced lyrics; each structured
     * lyric's "offset" (in ms) is applied to its lines.
     */
    fun openSubsonic(response: JSONObject): Lyrics? {
        val all = response.optJSONObject("lyricsList").list("structuredLyrics")
        val best = all.firstOrNull { it.optBoolean("synced") && it.list("line").isNotEmpty() }
            ?: all.firstOrNull { it.list("line").isNotEmpty() }
            ?: return null
        val synced = best.optBoolean("synced")
        val offset = best.optLong("offset", 0L)
        val lines = best.list("line").map { l ->
            LyricLine(if (synced && l.has("start")) (l.optLong("start") - offset).coerceAtLeast(0) else null, l.optString("value"))
        }
        return Lyrics(lines, SERVER)
    }

    /** The classic getLyrics answer: plain text, or nothing. */
    fun classic(response: JSONObject): Lyrics? {
        val text = response.optJSONObject("lyrics")?.optString("value").orEmpty()
        if (text.isBlank()) return null
        return Lyrics(plain(text), SERVER)
    }

    /** LRCLIB's /api/get answer. */
    fun lrclib(body: String): Lyrics? {
        val o = JSONObject(body)
        if (o.optBoolean("instrumental")) return Lyrics(emptyList(), LRCLIB, instrumental = true)
        o.str("syncedLyrics")?.let { lrc -> lrc(lrc).takeIf { it.isNotEmpty() }?.let { return Lyrics(it, LRCLIB) } }
        o.str("plainLyrics")?.takeIf { it.isNotBlank() }?.let { return Lyrics(plain(it), LRCLIB) }
        return null
    }

    fun plain(text: String): List<LyricLine> =
        text.replace("\r\n", "\n").trim().split('\n').map { LyricLine(null, it.trim()) }

    private val stamp = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    /** Lines of an LRC file, "[mm:ss.xx] words"; a line with several stamps is sung several times. */
    fun lrc(text: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        for (raw in text.replace("\r\n", "\n").split('\n')) {
            val stamps = mutableListOf<Long>()
            var rest = raw.trim()
            while (true) {
                val m = stamp.find(rest) ?: break
                val (min, sec, frac) = m.destructured
                val fracMs = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.toLong() }
                stamps += min.toLong() * 60_000 + sec.toLong() * 1_000 + fracMs
                rest = rest.substring(m.range.last + 1).trimStart()
            }
            stamps.forEach { out += LyricLine(it, rest) }
        }
        return out.sortedBy { it.startMs }
    }

    /** The server's lyrics for [song]: OpenSubsonic's synced ones if it has them, else the classic call. */
    suspend fun fromServer(api: Subsonic, song: Song): Lyrics? {
        runCatching { openSubsonic(api.call("getLyricsBySongId", "id" to song.id)) }.getOrNull()?.let { return it }
        if (song.artist.isBlank()) return null
        return runCatching { classic(api.call("getLyrics", "artist" to song.artist, "title" to song.title)) }.getOrNull()
    }

    /** LRCLIB, a free lyrics database: only the artist, title, album and length are sent. */
    suspend fun fromLrclib(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val exact = buildString {
            append("https://lrclib.net/api/get?artist_name=${enc(song.artist)}&track_name=${enc(song.title)}")
            if (song.album.isNotBlank()) append("&album_name=${enc(song.album)}")
            if (song.duration > 0) append("&duration=${song.duration}")
        }
        get(exact)?.let { lrclib(it) }?.let { return@withContext it }
        // No exact match (the album or length differ): search, and take the closest in length.
        val found = get("https://lrclib.net/api/search?artist_name=${enc(song.artist)}&track_name=${enc(song.title)}") ?: return@withContext null
        val arr = org.json.JSONArray(found)
        val best = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .minByOrNull { if (song.duration > 0) kotlin.math.abs(it.optDouble("duration", 0.0) - song.duration) else 0.0 }
        best?.let { lrclib(it.toString()) }
    }

    /** The body, or null for "not found". */
    private fun get(address: String): String? {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) throw IOException("LRCLIB answered $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
