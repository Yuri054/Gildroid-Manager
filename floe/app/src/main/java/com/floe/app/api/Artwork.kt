package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A picture Floe found: [url] at full size, [thumb] for the grid, [size] its width in pixels if known. */
data class ArtworkOption(
    val source: String,
    val url: String,
    val thumb: String,
    val title: String,
    val subtitle: String = "",
    val size: Int? = null,
)

/**
 * Free artwork databases, none of which need a key: Deezer (album covers and artist
 * photos), iTunes (album covers), MusicBrainz with the Cover Art Archive (album covers)
 * and Wikipedia (artist photos). Only the words searched for are sent.
 */
object ArtworkSources {
    const val DEEZER = "Deezer"
    const val ITUNES = "iTunes"
    const val COVER_ART_ARCHIVE = "Cover Art Archive"
    const val WIKIPEDIA = "Wikipedia"

    /** MusicBrainz and Wikipedia ask apps to name themselves. */
    var userAgent = "Floe (Android music player)"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    // --- Reading each service's answers (kept apart from the network for tests) ---

    fun deezerAlbums(body: String): List<ArtworkOption> =
        JSONObject(body).list("data").mapNotNull { o ->
            val xl = o.str("cover_xl") ?: return@mapNotNull null
            if ("/cover//" in xl) return@mapNotNull null // Deezer's blank placeholder.
            ArtworkOption(DEEZER, xl, o.str("cover_big") ?: xl, o.optString("title"), o.optJSONObject("artist")?.optString("name").orEmpty(), 1000)
        }

    fun deezerArtists(body: String): List<ArtworkOption> =
        JSONObject(body).list("data").mapNotNull { o ->
            val xl = o.str("picture_xl") ?: return@mapNotNull null
            if ("/artist//" in xl) return@mapNotNull null // No photo: Deezer's grey silhouette.
            ArtworkOption(DEEZER, xl, o.str("picture_big") ?: xl, o.optString("name"), "", 1000)
        }

    fun itunesAlbums(body: String): List<ArtworkOption> =
        JSONObject(body).list("results").mapNotNull { o ->
            val small = o.str("artworkUrl100") ?: return@mapNotNull null
            ArtworkOption(
                ITUNES,
                small.replace("100x100bb", "1200x1200bb"),
                small.replace("100x100bb", "400x400bb"),
                o.optString("collectionName"),
                o.optString("artistName"),
                1200,
            )
        }

    /** MusicBrainz release groups: (id, title, artist). */
    fun musicBrainzGroups(body: String): List<Triple<String, String, String>> =
        JSONObject(body).list("release-groups").mapNotNull { o ->
            val id = o.str("id") ?: return@mapNotNull null
            val artist = o.list("artist-credit").joinToString("") { it.optString("name") + it.optString("joinphrase") }
            Triple(id, o.optString("title"), artist)
        }

    /** The front cover from a Cover Art Archive listing, or null. */
    fun coverArtArchiveFront(body: String, title: String, artist: String): ArtworkOption? {
        val images = JSONObject(body).list("images")
        val front = images.firstOrNull { it.optBoolean("front") } ?: images.firstOrNull() ?: return null
        val full = front.str("image")?.https() ?: return null
        val thumbs = front.optJSONObject("thumbnails")
        val thumb = (thumbs?.str("500") ?: thumbs?.str("large") ?: thumbs?.str("250"))?.https() ?: full
        val big = thumbs?.str("1200")?.https()
        return ArtworkOption(COVER_ART_ARCHIVE, big ?: full, thumb, title, artist, if (big != null) 1200 else null)
    }

    /** Page keys from Wikipedia's search. */
    fun wikipediaPages(body: String): List<String> = JSONObject(body).list("pages").mapNotNull { it.str("key") }

    /** The lead picture of a Wikipedia page summary, if it has one (and isn't a drawing). */
    fun wikipediaImage(body: String): ArtworkOption? {
        val o = JSONObject(body)
        val original = o.optJSONObject("originalimage") ?: return null
        val src = original.str("source") ?: return null
        if (src.endsWith(".svg", ignoreCase = true)) return null
        val thumb = o.optJSONObject("thumbnail")?.str("source") ?: src
        val width = original.optInt("width").takeIf { it > 0 }
        // Originals can be huge (and slow, or refused); a standard-width copy is plenty for a cover.
        val url = if (width != null && width > WIKIMEDIA_WIDTH) wikimediaSized(src) else src
        return ArtworkOption(WIKIPEDIA, url, thumb, o.optString("title"), o.optString("description"), width?.coerceAtMost(WIKIMEDIA_WIDTH))
    }

    /** A width Wikimedia serves ready-made copies at. */
    const val WIKIMEDIA_WIDTH = 960

    private val wikimediaOriginal = Regex("""^https://upload\.wikimedia\.org/wikipedia/([^/]+)/([0-9a-f])/([0-9a-f]{2})/([^/]+)$""")

    /**
     * A Wikimedia original's address turned into its [WIKIMEDIA_WIDTH]-wide copy; anything
     * else (other sites, copies already, drawings) as it is.
     */
    fun wikimediaSized(url: String): String {
        val m = wikimediaOriginal.matchEntire(url) ?: return url
        val (wiki, a, ab, name) = m.destructured
        if (name.endsWith(".svg", ignoreCase = true)) return url
        return "https://upload.wikimedia.org/wikipedia/$wiki/thumb/$a/$ab/$name/${WIKIMEDIA_WIDTH}px-$name"
    }

    private fun String.https() = if (startsWith("http://")) "https://" + removePrefix("http://") else this

    // --- Searching ---

    /** Album covers for [query], or [artist] and [album] when the search is the suggested one. */
    suspend fun albums(query: String, artist: String? = null, album: String? = null): List<ArtworkOption> = coroutineScope {
        val sources = listOf(
            async { quietly { deezerAlbums(get("https://api.deezer.com/search/album?q=${enc(query)}&limit=20")) } },
            async { quietly { itunesAlbums(get("https://itunes.apple.com/search?term=${enc(query)}&entity=album&limit=20")) } },
            async { quietly { coverArtArchive(query, artist, album) } },
        )
        interleave(sources.awaitAll()).distinctBy { it.url }
    }

    /** Artist photos for [query]. */
    suspend fun artists(query: String): List<ArtworkOption> = coroutineScope {
        val sources = listOf(
            async { quietly { deezerArtists(get("https://api.deezer.com/search/artist?q=${enc(query)}&limit=20")) } },
            async { quietly { wikipedia(query) } },
        )
        interleave(sources.awaitAll()).distinctBy { it.url }
    }

    private suspend fun coverArtArchive(query: String, artist: String?, album: String?): List<ArtworkOption> = coroutineScope {
        val lucene = if (!artist.isNullOrBlank() && !album.isNullOrBlank()) {
            "releasegroup:\"${album.replace("\"", "")}\" AND artist:\"${artist.replace("\"", "")}\""
        } else {
            query
        }
        val groups = musicBrainzGroups(get("https://musicbrainz.org/ws/2/release-group/?query=${enc(lucene)}&fmt=json&limit=8"))
        groups.map { (id, title, by) ->
            async { runCatching { coverArtArchiveFront(get("https://coverartarchive.org/release-group/$id"), title, by) }.getOrNull() }
        }.awaitAll().filterNotNull()
    }

    private suspend fun wikipedia(query: String): List<ArtworkOption> = coroutineScope {
        val keys = wikipediaPages(get("https://en.wikipedia.org/w/rest.php/v1/search/page?q=${enc(query)}&limit=6"))
        keys.map { key ->
            async { runCatching { wikipediaImage(get("https://en.wikipedia.org/api/rest_v1/page/summary/${enc(key)}")) }.getOrNull() }
        }.awaitAll().filterNotNull()
    }

    private suspend fun <T> quietly(block: suspend () -> List<T>): List<T> = runCatching { block() }.getOrDefault(emptyList())

    /** One from each source in turn, so the best match of each comes first. */
    fun <T> interleave(lists: List<List<T>>): List<T> {
        val out = mutableListOf<T>()
        val most = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until most) lists.forEach { l -> l.getOrNull(i)?.let(out::add) }
        return out
    }

    private suspend fun get(address: String): String = withContext(Dispatchers.IO) {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("$address answered $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
