package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Deezer's 30-second preview of a song on your server, for previews and Rewind (a developer
 * option, Settings.deezerPreviews): a ready-made MP3 from Deezer's CDN starts faster than your
 * server converting the song from partway in. Only the artist and title are sent.
 *
 * A preview counts only when the artist and title agree and, where both lengths are known, the
 * song is within [SLACK_S] seconds, so a live version or a remix isn't played in its place. When
 * there's none, or Deezer is slow, the caller plays from your server as before.
 */
object DeezerPreview {
    /** Its preview's length; Deezer's are all 30 seconds. */
    const val LENGTH_MS = 30_000L
    private const val SLACK_S = 4
    /** Preview links are signed and stop working after a while, so what's found is kept only this long. */
    private const val KEEP_MS = 20 * 60_000L

    private class Found(val url: String?, val at: Long)
    private val found = ConcurrentHashMap<String, Found>()

    /** The preview of [title] by [artist], [seconds] long (0 when unknown), or null. */
    suspend fun find(artist: String, title: String, seconds: Int): String? {
        val k = "${MusicBrainz.plain(artist)}|${MusicBrainz.plain(title)}|$seconds"
        found[k]?.let { if (System.currentTimeMillis() - it.at < KEEP_MS) return it.url }
        val url = runCatching { look(artist, title, seconds) }.getOrElse { return null } // not kept: may answer next time
        found[k] = Found(url, System.currentTimeMillis())
        return url
    }

    private suspend fun look(artist: String, title: String, seconds: Int): String? {
        val q = URLEncoder.encode("artist:\"$artist\" track:\"$title\"", "UTF-8")
        val data = JSONObject(get("https://api.deezer.com/search?q=$q&limit=15")).optJSONArray("data") ?: return null
        val a = MusicBrainz.plain(artist)
        val t = base(title)
        for (i in 0 until data.length()) {
            val s = data.optJSONObject(i) ?: continue
            val preview = s.optString("preview").takeIf { it.startsWith("http") } ?: continue
            val theirs = MusicBrainz.plain(s.optJSONObject("artist")?.optString("name").orEmpty())
            if (a.isEmpty() || theirs.isEmpty() || !(theirs.contains(a) || a.contains(theirs))) continue
            if (base(s.optString("title")) != t && base(s.optString("title_short")) != t) continue
            val d = s.optInt("duration")
            if (seconds > 0 && d > 0 && kotlin.math.abs(d - seconds) > SLACK_S) continue
            return preview
        }
        return null
    }

    /** A title without what's bracketed or after " - " ("Song - Remastered 2011"). */
    private fun base(title: String) = MusicBrainz.plain(title.substringBefore(" - "))

    /** Kept short: a slow answer means the server's stream, not a long wait. */
    private suspend fun get(address: String): String = withContext(Dispatchers.IO) {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 3_000
        conn.readTimeout = 3_000
        conn.setRequestProperty("User-Agent", ArtworkSources.userAgent)
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode !in 200..299) throw java.io.IOException("Deezer answered ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (JSONObject(body).has("error")) throw java.io.IOException("Deezer couldn't answer")
            body
        } finally {
            conn.disconnect()
        }
    }
}
