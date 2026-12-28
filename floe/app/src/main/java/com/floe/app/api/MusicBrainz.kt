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

/** An artist's facts and links on MusicBrainz: Wikidata's id (Q…), their Wikipedia and Bandcamp pages. */
data class MbArtist(
    val id: String,
    val name: String,
    val type: String?,
    val area: String?,
    val country: String?,
    val begin: String?,
    val end: String?,
    val note: String?,
    val wikidata: String?,
    val wikipedia: String?,
    val bandcamp: String?,
)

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

    /**
     * An artist as MusicBrainz knows them: by [mbid] if the server gave one, else the best
     * search match whose name is [name] (letters and digits compared). Null if there's none.
     */
    suspend fun artist(name: String, mbid: String? = null): MbArtist? {
        val id = mbid?.takeIf { it.isNotBlank() } ?: run {
            val want = plain(name)
            val found = JSONObject(get("https://musicbrainz.org/ws/2/artist/?query=${URLEncoder.encode("artist:\"$name\"", "UTF-8")}&fmt=json&limit=5"))
                .optJSONArray("artists") ?: return null
            (0 until found.length()).map { found.getJSONObject(it) }
                .firstOrNull { it.optInt("score") >= 90 && plain(it.optString("name")) == want }
                ?.optString("id")?.takeIf { it.isNotEmpty() }
        } ?: return null
        val o = JSONObject(get("https://musicbrainz.org/ws/2/artist/$id?inc=url-rels&fmt=json"))
        val links = HashMap<String, String>()
        o.optJSONArray("relations")?.let { rels ->
            for (i in 0 until rels.length()) {
                val r = rels.getJSONObject(i)
                if (r.optBoolean("ended")) continue
                val url = r.optJSONObject("url")?.optString("resource").orEmpty()
                if (url.isNotEmpty()) links.putIfAbsent(r.optString("type"), url)
            }
        }
        val life = o.optJSONObject("life-span")
        return MbArtist(
            id = id,
            name = o.optString("name"),
            type = o.optString("type").takeIf { it.isNotBlank() && it != "null" },
            area = (o.optJSONObject("begin-area") ?: o.optJSONObject("area"))?.optString("name")?.takeIf { it.isNotBlank() },
            country = o.optJSONObject("area")?.optString("name")?.takeIf { it.isNotBlank() },
            begin = life?.optString("begin")?.takeIf { it.isNotBlank() && it != "null" },
            end = life?.optString("end")?.takeIf { it.isNotBlank() && it != "null" },
            note = o.optString("disambiguation").takeIf { it.isNotBlank() },
            wikidata = links["wikidata"]?.substringAfterLast('/')?.takeIf { it.startsWith("Q") },
            wikipedia = links["wikipedia"],
            bandcamp = links["bandcamp"],
        )
    }

    /**
     * When each of [artist]'s releases first came out, by title (as PlayCounts.key makes it):
     * "yyyy-MM-dd", or shorter when that's all MusicBrainz knows. Only releases credited to that
     * name. MusicBrainz is often busy, so each page is asked up to three times; it throws if
     * it never answers.
     */
    suspend fun releaseDates(artist: String): Map<String, String> {
        val want = plain(artist)
        if (want.isEmpty()) return emptyMap()
        val q = URLEncoder.encode("artist:\"$artist\"", "UTF-8")
        val dates = HashMap<String, String>()
        // Whether each title's date is a single's, as an album's lead single often shares its
        // name (Nightmare, out in May 2010, two months before the album).
        val single = HashMap<String, Boolean>()
        var offset = 0
        while (offset < 300) {
            var body: String? = null
            for (attempt in 0 until 3) {
                body = runCatching { get("https://musicbrainz.org/ws/2/release-group/?query=$q&fmt=json&limit=100&offset=$offset") }
                    .getOrElse { e -> if (attempt == 2) throw e; delay(2_000L * (attempt + 1)); null }
                if (body != null) break
            }
            val o = JSONObject(body ?: break)
            val groups = o.optJSONArray("release-groups") ?: break
            for (i in 0 until groups.length()) {
                val g = groups.getJSONObject(i)
                val credit = g.optJSONArray("artist-credit")?.optJSONObject(0)?.optString("name").orEmpty()
                if (plain(credit) != want) continue
                val date = g.optString("first-release-date").takeIf { it.length >= 4 && it != "null" } ?: continue
                val key = PlayCounts.key(g.optString("title"))
                val isSingle = g.optString("primary-type") == "Single"
                // An album's date over a single's of the same name; then the earliest, and the fullest of equals.
                val had = dates[key]
                val better = when {
                    had == null -> true
                    single[key] != isSingle -> single[key] == true
                    else -> date.take(had.length) < had.take(date.length) || (date.startsWith(had) && date.length > had.length)
                }
                if (better) { dates[key] = date; single[key] = isSingle }
            }
            offset += 100
            if (offset >= o.optInt("count")) break
        }
        return dates
    }

    /**
     * The Spotify ids [artist]'s page links to (some have two); without [mbid], those of the
     * artists with just that name. An error when it can't be asked.
     */
    suspend fun spotifyIds(artist: String, mbid: String?): List<String> {
        val ids = if (!mbid.isNullOrBlank()) listOf(mbid) else {
            val want = Kworb.name(artist)
            if (want.isEmpty()) return emptyList()
            val q = URLEncoder.encode("artist:\"${artist.replace("\"", "")}\"", "UTF-8")
            val found = JSONObject(get("https://musicbrainz.org/ws/2/artist/?query=$q&fmt=json&limit=10")).optJSONArray("artists")
            (0 until (found?.length() ?: 0)).mapNotNull { found?.optJSONObject(it) }
                .filter { Kworb.name(it.optString("name")) == want }.map { it.optString("id") }.filter { it.isNotEmpty() }.take(3)
        }
        return ids.flatMap { spotifyLinks(get("https://musicbrainz.org/ws/2/artist/$it?inc=url-rels&fmt=json")) }.distinct()
    }

    /** The Spotify ids among an artist's links. */
    fun spotifyLinks(body: String): List<String> {
        val links = JSONObject(body).optJSONArray("relations") ?: return emptyList()
        return (0 until links.length()).mapNotNull { links.optJSONObject(it) }.filter { !it.optBoolean("ended") }
            .mapNotNull { SPOTIFY.find(it.optJSONObject("url")?.optString("resource").orEmpty())?.groupValues?.get(1) }.distinct()
    }

    private val SPOTIFY = Regex("open\\.spotify\\.com/artist/(\\w+)")

    internal suspend fun get(address: String): String = gate.withLock {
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
