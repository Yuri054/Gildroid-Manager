package com.floe.app.data

import android.content.Context
import com.floe.app.api.Album
import com.floe.app.api.Dates
import com.floe.app.api.MusicBrainz
import com.floe.app.api.PlayCounts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneOffset

/**
 * Release dates for albums the server gives no full day for: none at all, as Bandcamp's Subsonic
 * server, or a year alone, as most tags (Spotify's header has the day: "Album • Aug 20, 2013").
 * First the album's own Bandcamp page (name.bandcamp.com/album/title, as Bandcamp makes its
 * addresses), whose date is the one the artist gave it; else when MusicBrainz says it first
 * came out; else the artist's list on Deezer (which often dates a re-upload), matched by title. Kept on the phone, "yyyy-MM-dd"; what isn't found is asked again after a week.
 * Only the artist's name and the album's title are sent.
 */
class ReleaseDates(context: Context) {
    private val prefs = context.getSharedPreferences("release-dates-2", Context.MODE_PRIVATE)
        // The first store's dates could be a same-named single's: they're found again, once.
        .also { context.deleteSharedPreferences("release-dates") }
    private val known = HashMap<String, String?>()
    private val deezerLists = HashMap<String, Map<String, String>?>()
    private val mbLists = HashMap<String, Map<String, String>>()

    /** MusicBrainz's first release dates for the artist's releases, asked once per artist. */
    private suspend fun musicBrainz(artist: String): Map<String, String> =
        mbLists[MusicBrainz.plain(artist)] ?: MusicBrainz.releaseDates(artist).also { mbLists[MusicBrainz.plain(artist)] = it }
    private val lock = Mutex()

    /**
     * Whether [album] needs a date looked up: the server gave no full day for it, only a year
     * (as most tags have) or a month, or nothing at all.
     */
    fun lacks(album: Album) = (album.releaseDate?.length ?: 0) < 10 && album.name.isNotBlank() && album.artist.isNotBlank()

    /**
     * Whether [date] can be [album]'s: a full day, in the year (and month) the server gave, so a
     * re-release or a remaster found by the same title doesn't stand in for the original.
     */
    private fun fits(album: Album, date: String) =
        date.length == 10 && (album.releaseDate ?: album.year?.toString())?.let { date.startsWith(it) } != false

    /** A date already found for [album], without asking anyone. */
    fun cached(album: Album): String? = prefs.getString(key(album), null)?.substringBefore('|')?.takeIf { fits(album, it) }

    /** [album]'s release date, "yyyy-MM-dd", or null when nobody knows it. */
    suspend fun of(album: Album): String? {
        if (!lacks(album)) return album.releaseDate
        val k = key(album)
        known[k]?.takeIf { fits(album, it) }?.let { return it }
        prefs.getString(k, null)?.let { saved ->
            val (date, at) = saved.split('|').let { it[0] to (it.getOrNull(1)?.toLongOrNull() ?: 0L) }
            if (date.isNotEmpty() && fits(album, date)) return date.also { known[k] = it }
            if (System.currentTimeMillis() - at < WEEK) return null
        }
        return lock.withLock {
            // Found by another page (the header and a list) while this one waited.
            if (known.containsKey(k)) return@withLock known[k]?.takeIf { fits(album, it) }
            var unsure = false
            val title = PlayCounts.key(album.name)
            // Bandcamp's albums come with no year at all, so an album with one isn't looked for there.
            val dated = album.releaseDate != null || album.year != null
            val found = (if (dated) null else withContext(Dispatchers.IO) { runCatching { bandcamp(album.artist, album.name) }.getOrNull() })?.takeIf { fits(album, it) }
                ?: runCatching { musicBrainz(album.artist)[title] }.onFailure { unsure = true }.getOrNull()?.takeIf { fits(album, it) }
                ?: withContext(Dispatchers.IO) { runCatching { deezer(album.artist, album.name) }.getOrNull() }?.takeIf { fits(album, it) }
            known[k] = found
            // A miss while MusicBrainz was busy is asked again next time, not a week later.
            if (found != null || !unsure) prefs.edit().putString(k, (found ?: "") + "|" + System.currentTimeMillis()).apply()
            found
        }
    }

    private fun key(album: Album) = MusicBrainz.plain(album.artist) + "|" + PlayCounts.key(album.name)

    /** The date on the album's Bandcamp page, at the address Bandcamp would give it. */
    private fun bandcamp(artist: String, title: String): String? {
        val band = artist.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        if (band.isEmpty() || slug.isEmpty()) return null
        val page = get("https://$band.bandcamp.com/album/$slug", browser = true) ?: return null
        // Only a page that is this album: Bandcamp sends unknown addresses to the artist's front page.
        if (!page.contains("/album/$slug")) return null
        Regex(""""datePublished"\s*:\s*"([^"]+)"""").find(page)?.groupValues?.get(1)?.let { text ->
            Dates.millis(text)?.let { return Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
        }
        Regex("""released (\w+ \d{1,2}, \d{4})""").find(page)?.groupValues?.get(1)?.let { text ->
            runCatching {
                return java.time.LocalDate.parse(text, java.time.format.DateTimeFormatter.ofPattern("MMMM d, yyyy", java.util.Locale.ENGLISH)).toString()
            }
        }
        return null
    }

    /** The date Deezer gives the artist's release of that title, when they have one. */
    private fun deezer(artist: String, title: String): String? {
        val name = MusicBrainz.plain(artist)
        val list = deezerLists.getOrPut(name) {
            val q = URLEncoder.encode(artist, "UTF-8")
            val found = JSONObject(get("https://api.deezer.com/search/artist?q=$q&limit=10") ?: return@getOrPut null).optJSONArray("data") ?: JSONArray()
            val match = (0 until found.length()).mapNotNull { found.optJSONObject(it) }
                .filter { MusicBrainz.plain(it.optString("name")) == name }
                .maxByOrNull { it.optInt("nb_fan") } ?: return@getOrPut emptyMap()
            val data = JSONObject(get("https://api.deezer.com/artist/${match.optLong("id")}/albums?limit=200") ?: return@getOrPut null).optJSONArray("data") ?: JSONArray()
            // The earliest date for each title, as Deezer lists some releases more than once.
            (0 until data.length()).mapNotNull { data.optJSONObject(it) }
                .mapNotNull { a ->
                    val date = a.optString("release_date").takeIf { it.length == 10 && !it.startsWith("0000") } ?: return@mapNotNull null
                    PlayCounts.key(a.optString("title")) to date
                }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, dates) -> dates.min() }
        } ?: return null
        return list[PlayCounts.key(title)]
    }

    private fun get(address: String, browser: Boolean = false): String? {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 6_000
        conn.readTimeout = 8_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", if (browser) "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36" else PlayCounts.userAgent)
        try {
            if (conn.responseCode !in 200..299) return null
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val WEEK = 7L * 24 * 60 * 60 * 1000
    }
}
