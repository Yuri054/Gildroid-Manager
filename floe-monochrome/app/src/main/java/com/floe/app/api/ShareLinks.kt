package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * A link to share: the song (or album) is found on Deezer by its name and artist, then song.link
 * (Odesli) gives its Spotify link, or its own page. Only the names are sent; nothing of your server.
 */
object ShareLinks {
    suspend fun song(title: String, artist: String, spotify: Boolean = true): String? {
        val bare = LyricsSources.bareTitle(NameTags.clean(title)).ifBlank { title }
        val found = deezer("track", "artist:\"$artist\" track:\"$bare\"", artist, bare)
            ?: deezer("track", "$artist $bare", artist, bare)
            ?: return null
        return page("https://www.deezer.com/track/$found", spotify)
    }

    suspend fun album(name: String, artist: String, spotify: Boolean = true): String? {
        val bare = LyricsSources.bareTitle(NameTags.clean(name)).ifBlank { name }
        val found = deezer("album", "artist:\"$artist\" album:\"$bare\"", artist, bare)
            ?: deezer("album", "$artist $bare", artist, bare)
            ?: return null
        return page("https://www.deezer.com/album/$found", spotify)
    }

    /** Deezer's id for the [kind] best matching [artist] and [title]: the same artist, and the title if it can. */
    private suspend fun deezer(kind: String, query: String, artist: String, title: String): Long? {
        val body = get("https://api.deezer.com/search/$kind?limit=10&q=" + URLEncoder.encode(query, "UTF-8")) ?: return null
        val data = JSONObject(body).optJSONArray("data") ?: return null
        val who = MusicBrainz.plain(artist)
        val what = PlayCounts.key(title)
        val all = (0 until data.length()).mapNotNull { data.optJSONObject(it) }
        val byArtist = all.filter { MusicBrainz.plain(it.optJSONObject("artist")?.optString("name").orEmpty()) == who }
        val best = byArtist.firstOrNull { PlayCounts.key(it.optString("title")) == what } ?: byArtist.firstOrNull() ?: return null
        return best.optLong("id").takeIf { it > 0 }
    }

    /**
     * The Spotify link for [url] (with [spotify]), from song.link's answer. Otherwise, or when
     * Spotify doesn't have it, song.link's page, which lists where it is; when song.link can't be
     * asked, its address for that page.
     */
    private suspend fun page(url: String, spotify: Boolean): String {
        val answer = runCatching {
            get("https://api.song.link/v1-alpha.1/links?songIfSingle=true&url=" + URLEncoder.encode(url, "UTF-8"))?.let(::JSONObject)
        }.getOrNull()
        val onSpotify = if (spotify) answer?.optJSONObject("linksByPlatform")?.optJSONObject("spotify")?.optString("url") else null
        return onSpotify?.ifEmpty { null }
            ?: answer?.optString("pageUrl")?.ifEmpty { null }
            ?: "https://song.link/$url"
    }

    private suspend fun get(address: String): String? = withContext(Dispatchers.IO) {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", ArtworkSources.userAgent)
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return@withContext null
            if (code !in 200..299) throw IOException("${URL(address).host} answered $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
