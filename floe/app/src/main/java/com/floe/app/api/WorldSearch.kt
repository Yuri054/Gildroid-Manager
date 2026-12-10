package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** An artist your server doesn't have: their name, how many follow them, and a photo if there is one. */
data class WorldArtist(val id: String, val name: String, val fans: Int, val pictureUrl: String?)

/** What a search beyond your server found. */
data class WorldResults(val songs: List<WorldSong>, val artists: List<WorldArtist>) {
    companion object {
        val NONE = WorldResults(emptyList(), emptyList())
    }
}

/**
 * Songs and artists beyond your server. Deezer's public search (no account or key) comes first,
 * because it ranks what people actually listen to; MusicBrainz fills in for songs if Deezer
 * can't be reached. Only what you search for is sent.
 */
object WorldSearch {
    suspend fun search(query: String): WorldResults = coroutineScope {
        val q = URLEncoder.encode(query, "UTF-8")
        val songs = async { runCatching { deezerSongs(get("https://api.deezer.com/search?q=$q&limit=40")) }.getOrNull() }
        val artists = async { runCatching { deezerArtists(get("https://api.deezer.com/search/artist?q=$q&limit=10"), query) }.getOrDefault(emptyList()) }
        val found = songs.await() ?: runCatching { MusicBrainz.songs(query) }.getOrDefault(emptyList())
        WorldResults(found, artists.await())
    }

    fun deezerSongs(body: String): List<WorldSong> {
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        val seen = HashSet<String>()
        return (0 until data.length()).mapNotNull { i ->
            val t = data.optJSONObject(i) ?: return@mapNotNull null
            if (t.optString("type", "track") != "track") return@mapNotNull null
            val title = t.optString("title").ifEmpty { return@mapNotNull null }
            val artist = t.optJSONObject("artist")?.optString("name").orEmpty()
            if (!seen.add(MusicBrainz.plain(title) + "|" + MusicBrainz.plain(artist))) return@mapNotNull null
            val album = t.optJSONObject("album")
            WorldSong(
                id = "dz" + t.optLong("id"),
                title = title,
                artist = artist,
                album = album?.optString("title").orEmpty(),
                year = "",
                coverUrl = album?.optString("cover_medium")?.ifEmpty { null },
            )
        }
    }

    fun deezerArtists(body: String, query: String = ""): List<WorldArtist> {
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).mapNotNull { i ->
            val a = data.optJSONObject(i) ?: return@mapNotNull null
            val name = a.optString("name").ifEmpty { return@mapNotNull null }
            val picture = a.optString("picture_medium").takeIf { it.isNotEmpty() && "/artist//" !in it } // No photo: a grey silhouette.
            WorldArtist("dz" + a.optLong("id"), name, a.optInt("nb_fan"), picture)
        }
            // Little-known namesakes are left out; an exact name goes first, then the best-known.
            .filter { it.fans >= 1_000 }
            .sortedWith(compareByDescending<WorldArtist> { MusicBrainz.plain(it.name) == MusicBrainz.plain(query) }.thenByDescending { it.fans })
    }

    /** Whether [artist] looks like one of [artists] on the server. */
    fun onServer(artist: WorldArtist, artists: List<Artist>): Boolean {
        val name = MusicBrainz.plain(artist.name)
        return artists.any { MusicBrainz.plain(it.name) == name }
    }

    private suspend fun get(address: String): String = withContext(Dispatchers.IO) {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", ArtworkSources.userAgent)
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Deezer answered $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            // Deezer answers trouble with 200 and an error object.
            if (JSONObject(body).has("error")) throw IOException("Deezer couldn't search")
            body
        } finally {
            conn.disconnect()
        }
    }
}
