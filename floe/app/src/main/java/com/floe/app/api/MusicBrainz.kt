package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

/** A song MusicBrainz knows about: its names, and a cover from the Cover Art Archive. */
data class WorldSong(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val year: String,
    val coverUrl: String?,
) {
    /** What to look for in another app: the title and the artist. */
    val lookup get() = "$title $artist"
}

/**
 * Songs beyond your server, from MusicBrainz (an open music database: no account or key, and
 * only what you search for is sent). It asks for at most one request a second, which this keeps.
 */
object MusicBrainz {
    private val gate = Mutex()
    private var last = 0L

    /** Up to [limit] songs matching [query], one per title and artist, best matches first. */
    suspend fun songs(query: String, limit: Int = 25): List<WorldSong> {
        val body = get("https://musicbrainz.org/ws/2/recording/?query=${URLEncoder.encode(query, "UTF-8")}&fmt=json&limit=$limit")
        return parse(body)
    }

    fun parse(body: String): List<WorldSong> {
        val recordings = JSONObject(body).optJSONArray("recordings") ?: return emptyList()
        val seen = HashSet<String>()
        return (0 until recordings.length()).mapNotNull { i ->
            val r = recordings.optJSONObject(i) ?: return@mapNotNull null
            if (r.optInt("score", 100) < 60) return@mapNotNull null
            val credits = r.optJSONArray("artist-credit")
            val artist = credits?.let { c ->
                (0 until c.length()).joinToString("") { j -> c.optJSONObject(j)?.let { it.optString("name") + it.optString("joinphrase") }.orEmpty() }
            }.orEmpty().trim()
            val title = r.optString("title")
            if (title.isEmpty() || !seen.add(plain(title) + "|" + plain(artist))) return@mapNotNull null
            // The release to show: an official album if there is one, else whatever's first.
            val releases = r.optJSONArray("releases")
            val all = releases?.let { rs -> (0 until rs.length()).mapNotNull { rs.optJSONObject(it) } }.orEmpty()
            val release = all.firstOrNull { it.optString("status") == "Official" && it.optJSONObject("release-group")?.optString("primary-type") == "Album" }
                ?: all.firstOrNull { it.optString("status") == "Official" } ?: all.firstOrNull()
            val group = release?.optJSONObject("release-group")?.optString("id")?.ifEmpty { null }
            WorldSong(
                id = r.optString("id"),
                title = title,
                artist = artist,
                album = release?.optString("title").orEmpty(),
                year = (release?.optString("date") ?: r.optString("first-release-date")).orEmpty().take(4),
                coverUrl = group?.let { "https://coverartarchive.org/release-group/$it/front-250" },
            )
        }
    }

    /** Titles and names reduced for comparing: no accents, case, bracketed extras or punctuation. */
    fun plain(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("""\s*[(\[].*?[)\]]"""), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /** Whether [song] looks like one of [songs] on the server: the same title by an artist in common. */
    fun onServer(song: WorldSong, songs: List<Song>): Boolean {
        val title = plain(song.title)
        val artist = plain(song.artist)
        return songs.any { s ->
            val theirs = plain(s.artist)
            plain(s.title) == title && artist.isNotEmpty() && theirs.isNotEmpty() && (theirs.contains(artist) || artist.contains(theirs))
        }
    }

    private suspend fun get(address: String): String = gate.withLock {
        val wait = last + 1_100 - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        try {
            withContext(Dispatchers.IO) {
                val conn = URL(address).openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 15_000
                conn.setRequestProperty("User-Agent", ArtworkSources.userAgent)
                conn.setRequestProperty("Accept", "application/json")
                try {
                    val code = conn.responseCode
                    if (code == 503) throw IOException("MusicBrainz is busy. Try again in a moment.")
                    if (code !in 200..299) throw IOException("MusicBrainz answered $code")
                    conn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }
        } finally {
            last = System.currentTimeMillis()
        }
    }
}
