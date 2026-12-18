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

/** A release your server doesn't have, from Deezer: enough to list it, preview it and find it to buy. */
data class WorldAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val year: String,
    /** "Album", "EP", "Single" or "Compilation". */
    val type: String,
    val coverUrl: String?,
    /** Its full release date ("2026-11-28"), where Deezer gives one. */
    val released: String = "",
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("artist", artist).put("year", year).put("type", type).put("cover", coverUrl ?: "").put("released", released)

    companion object {
        fun from(o: JSONObject) = WorldAlbum(
            o.optString("id"), o.optString("title"), o.optString("artist"), o.optString("year"), o.optString("type"),
            o.optString("cover").ifEmpty { null }, o.optString("released"),
        )
    }
}

/** One of a [WorldAlbum]'s songs, with its 30-second preview when Deezer has one. */
data class WorldTrack(val title: String, val seconds: Int, val previewUrl: String?, val number: Int)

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

    /**
     * Every release Deezer has by the artist named [artist], newest first, one of each (Deezer
     * lists clean and explicit copies, and the same album in several countries). Null when
     * Deezer doesn't know them. Only the artist's name is sent.
     */
    suspend fun discography(artist: String): List<WorldAlbum>? {
        val name = MusicBrainz.plain(artist)
        if (name.isEmpty()) return null
        val q = URLEncoder.encode(artist, "UTF-8")
        val found = JSONObject(get("https://api.deezer.com/search/artist?q=$q&limit=10")).optJSONArray("data") ?: return null
        // The same name exactly, the best-known if there are several.
        val match = (0 until found.length()).mapNotNull { found.optJSONObject(it) }
            .filter { MusicBrainz.plain(it.optString("name")) == name }
            .maxByOrNull { it.optInt("nb_fan") } ?: return null
        val data = JSONObject(get("https://api.deezer.com/artist/${match.optLong("id")}/albums?limit=200")).optJSONArray("data") ?: return emptyList()
        val all = (0 until data.length()).mapNotNull { data.optJSONObject(it) }
        val strays = strangers(all)
        val seen = HashSet<String>()
        return all.mapNotNull { a ->
            if (a.optLong("id") in strays) return@mapNotNull null
            val title = a.optString("title").ifEmpty { return@mapNotNull null }
            val type = when (a.optString("record_type")) {
                "single" -> "Single"
                "ep" -> "EP"
                "compile" -> "Compilation"
                else -> "Album"
            }
            if (!seen.add(PlayCounts.key(title) + "|" + type)) return@mapNotNull null
            WorldAlbum(
                id = "dz" + a.optLong("id"),
                title = title,
                artist = match.optString("name"),
                year = a.optString("release_date").take(4),
                type = type,
                coverUrl = a.optString("cover_big").ifEmpty { a.optString("cover_medium") }.ifEmpty { null },
                released = a.optString("release_date"),
            )
        }.sortedByDescending { it.year }
    }

    /**
     * Releases in a Deezer artist's list that are most likely someone else's: Deezer files
     * releases by artist name alone, so a stranger with the same name (often an AI-made single)
     * lands in the real artist's list. Such a release has no fans and comes out on a label that
     * none of the artist's followed releases is on ("erang" among Erang's Katabaz Records
     * releases, say). A release on a label they've used before, or that anyone follows, stays.
     * Only the releases with no fans cost a lookup each, plus as many of the followed ones as
     * it takes to find their labels.
     */
    private suspend fun strangers(albums: List<JSONObject>): Set<Long> = coroutineScope {
        val (followed, unfollowed) = albums.partition { it.optInt("fans") > 0 }
        // With nobody following any of it, there's nothing to tell theirs by.
        if (followed.isEmpty() || unfollowed.isEmpty()) return@coroutineScope emptySet()
        suspend fun labelsOf(some: List<JSONObject>): Map<Long, String?> = some.chunked(8).flatMap { chunk ->
            chunk.map { a ->
                async { a.optLong("id") to runCatching { JSONObject(get("https://api.deezer.com/album/${a.optLong("id")}")).optString("label").trim() }.getOrNull() }
            }.map { it.await() }
        }.toMap()
        val asked = labelsOf(unfollowed.take(24))
        val wanted = asked.values.filterNotNull().filter { it.isNotEmpty() }.toMutableSet()
        if (wanted.isEmpty()) return@coroutineScope emptySet()
        // Their followed releases' labels, the most followed first, until every label asked
        // about turns up or 40 have been looked at.
        val known = HashSet<String>()
        var failed = false
        for (chunk in followed.sortedByDescending { it.optInt("fans") }.take(40).chunked(8)) {
            val labels = labelsOf(chunk).values
            if (labels.any { it == null }) failed = true
            labels.filterNotNull().forEach { known += it; wanted -= it }
            if (wanted.isEmpty()) break
        }
        // Where Deezer didn't answer, keep everything rather than drop the wrong thing.
        if (failed && wanted.isNotEmpty()) return@coroutineScope emptySet()
        asked.filter { (_, label) -> !label.isNullOrEmpty() && label !in known }.keys
    }

    /** [album]'s songs, in order. */
    suspend fun tracks(album: WorldAlbum): List<WorldTrack> {
        val data = JSONObject(get("https://api.deezer.com/album/${album.id.removePrefix("dz")}/tracks?limit=200")).optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).mapNotNull { i ->
            val t = data.optJSONObject(i) ?: return@mapNotNull null
            WorldTrack(t.optString("title"), t.optInt("duration"), t.optString("preview").ifEmpty { null }, t.optInt("track_position", i + 1))
        }
    }

    /** Whether [album] looks like one of [albums] on the server: the same name, give or take "(Deluxe)" and the like. */
    fun onServer(album: WorldAlbum, albums: List<Album>): Boolean {
        val key = PlayCounts.key(album.title)
        return key.isNotEmpty() && albums.any { PlayCounts.key(it.name) == key }
    }

    /** Where to look for [album] on Bandcamp. */
    fun bandcampSearch(album: WorldAlbum): String =
        "https://bandcamp.com/search?item_type=a&q=" + URLEncoder.encode("${album.artist} ${album.title}", "UTF-8")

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
            if (JSONObject(body).has("error")) throw IOException("Deezer couldn't answer")
            body
        } finally {
            conn.disconnect()
        }
    }
}
