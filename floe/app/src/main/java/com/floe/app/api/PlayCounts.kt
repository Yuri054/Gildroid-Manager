package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** How often an artist and their songs are played around the world, and who says so. */
data class GlobalCounts(
    val listeners: Long?,
    val plays: Long?,
    /** Plays by song id, for the songs that were found. */
    val songs: Map<String, Long>,
    val source: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        listeners?.let { put("listeners", it) }
        plays?.let { put("plays", it) }
        put("source", source)
        put("songs", JSONObject().apply { songs.forEach { (k, v) -> put(k, v) } })
    }

    companion object {
        fun from(o: JSONObject) = GlobalCounts(
            o.optLong("listeners", -1).takeIf { it >= 0 },
            o.optLong("plays", -1).takeIf { it >= 0 },
            o.optJSONObject("songs")?.let { s -> s.keys().asSequence().associateWith { s.optLong(it) } }.orEmpty(),
            o.optString("source"),
        )
    }
}

/**
 * Play counts from Last.fm (with your own free API key) or, without one or when Last.fm doesn't
 * know the artist, ListenBrainz. Only the artist's name, the song titles and a MusicBrainz id go out.
 */
object PlayCounts {
    const val LASTFM = "Last.fm"
    const val LISTENBRAINZ = "ListenBrainz"
    var userAgent = "Floe (Android music player)"

    /** A title to match by: lower case, without "(2004 Remaster)", "feat." and the like, letters and digits only. */
    fun key(title: String): String =
        LyricsSources.bareTitle(NameTags.clean(title)).lowercase().filter { it.isLetterOrDigit() }

    suspend fun lastfm(apiKey: String, artist: String, songs: List<Song>): GlobalCounts? = withContext(Dispatchers.IO) {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val base = "https://ws.audioscrobbler.com/2.0/?format=json&autocorrect=1&api_key=${enc(apiKey)}"
        coroutineScope {
            val info = async { lastfmCall("$base&method=artist.getinfo&artist=${enc(artist)}")?.optJSONObject("artist")?.optJSONObject("stats") }
            val top = async {
                lastfmCall("$base&method=artist.gettoptracks&limit=200&artist=${enc(artist)}")
                    ?.optJSONObject("toptracks")?.optJSONArray("track")
            }
            val stats = info.await() ?: return@coroutineScope null
            val byTitle = HashMap<String, Long>()
            top.await()?.let { arr ->
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    val k = key(t.optString("name"))
                    val n = t.optString("playcount").toLongOrNull() ?: continue
                    if (k.isNotEmpty() && n > (byTitle[k] ?: -1)) byTitle[k] = n
                }
            }
            val found = HashMap<String, Long>()
            val missing = ArrayList<Song>()
            songs.forEach { s -> byTitle[key(s.title)]?.let { found[s.id] = it } ?: missing.add(s) }
            // Too few among their top tracks to fill Popular: more are asked about one by one.
            missing.take((10 - found.size).coerceAtLeast(0)).map { s ->
                async {
                    val n = runCatching {
                        lastfmCall("$base&method=track.getinfo&artist=${enc(artist)}&track=${enc(s.title)}")
                            ?.optJSONObject("track")?.optString("playcount")?.toLongOrNull()
                    }.getOrNull()
                    if (n != null && n > 0) s.id to n else null
                }
            }.awaitAll().filterNotNull().forEach { (id, n) -> found[id] = n }
            GlobalCounts(stats.optString("listeners").toLongOrNull(), stats.optString("playcount").toLongOrNull(), found, LASTFM)
        }
    }

    /**
     * The artist's MusicBrainz id, for when the server doesn't have it: ListenBrainz is asked to
     * match the name with one of their songs, and the credit it finds has to be that artist.
     */
    suspend fun findArtist(artist: String, songs: List<Song>): String? = withContext(Dispatchers.IO) {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        fun bare(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val want = bare(artist)
        if (want.isEmpty()) return@withContext null
        val titles = songs.map { LyricsSources.bareTitle(NameTags.clean(it.title)) }.filter { it.isNotBlank() }.distinct().take(3)
        var failure: Throwable? = null
        var answered = false
        for (title in titles) {
            val body: String?
            try {
                body = get("https://api.listenbrainz.org/1/metadata/lookup/?artist_name=${enc(artist)}&recording_name=${enc(title)}")
                answered = true
            } catch (e: IOException) {
                failure = e
                continue
            }
            if (body == null) continue
            val o = runCatching { JSONObject(body) }.getOrNull() ?: continue
            val ids = o.optJSONArray("artist_mbids") ?: continue
            val id = ids.optString(0)
            if (id.isNullOrBlank()) continue
            val credit = bare(o.optString("artist_credit_name"))
            // "Audioslave" matches "Audioslave", and the first name of a shared credit.
            if (credit.isNotEmpty() && !credit.startsWith(want) && !want.startsWith(credit)) continue
            return@withContext id
        }
        // Never reached (offline, say): an error, so it isn't kept as a miss.
        if (!answered && failure != null) throw failure
        null
    }

    /** ListenBrainz's counts, by the artist's MusicBrainz id. */
    suspend fun listenBrainz(artistMbid: String, songs: List<Song>): GlobalCounts? = withContext(Dispatchers.IO) {
        coroutineScope {
            val artist = async {
                runCatching {
                    JSONArray(post("https://api.listenbrainz.org/1/popularity/artist", JSONObject().put("artist_mbids", JSONArray().put(artistMbid)).toString()))
                        .optJSONObject(0)
                }.getOrNull()
            }
            val top = async { runCatching { JSONArray(get("https://api.listenbrainz.org/1/popularity/top-recordings-for-artist/$artistMbid") ?: "[]") }.getOrNull() }
            val byTitle = HashMap<String, Long>()
            top.await()?.let { arr ->
                for (i in 0 until arr.length()) {
                    val r = arr.optJSONObject(i) ?: continue
                    val k = key(r.optString("recording_name"))
                    val n = r.optLong("total_listen_count", -1)
                    if (k.isNotEmpty() && n > (byTitle[k] ?: -1)) byTitle[k] = n
                }
            }
            val a = artist.await()
            if (a == null && byTitle.isEmpty()) return@coroutineScope null
            GlobalCounts(
                a?.optLong("total_user_count", -1)?.takeIf { it >= 0 },
                a?.optLong("total_listen_count", -1)?.takeIf { it >= 0 },
                songs.mapNotNull { s -> byTitle[key(s.title)]?.let { s.id to it } }.toMap(),
                LISTENBRAINZ,
            )
        }
    }

    /** A Last.fm answer, or null when it doesn't know the artist or the song; a bad key is an error. */
    private fun lastfmCall(address: String): JSONObject? {
        val body = get(address, okErrors = true) ?: return null
        val o = JSONObject(body)
        if (o.has("error")) {
            val code = o.optInt("error")
            // 6: no such artist or track. 10 and 26: the key is wrong or suspended.
            if (code == 10 || code == 26) throw IOException("Last.fm didn't accept the API key")
            return null
        }
        return o
    }

    private fun get(address: String, okErrors: Boolean = false): String? = request(address, null, okErrors)
    private fun post(address: String, json: String): String = request(address, json, false) ?: "[]"

    private fun request(address: String, json: String?, okErrors: Boolean): String? {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (json != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(json.toByteArray()) }
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) {
                if (okErrors) return conn.errorStream?.bufferedReader()?.use { it.readText() }
                throw IOException("${URL(address).host} answered $code")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
