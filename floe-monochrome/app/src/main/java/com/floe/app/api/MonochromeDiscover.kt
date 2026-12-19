package com.floe.app.api

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Music from Monochrome that you haven't played yet: a radio of songs like some songs, albums
 * like them, artists like yours, and each genre's new and popular music.
 *
 * With Monochrome's official API ([Monochrome.useApi]) it asks `/v2/discover/...`. The website
 * way in has no recommendations, so then it does what Monochrome's own site does: asks Deezer's
 * public API (artist radios, related artists, charts and editors' picks) and finds each song or
 * album it names on Monochrome by searching for it. What's found is kept on the phone.
 */
object MonochromeDiscover {
    /** A genre to explore: Monochrome's id for it with the API, Deezer's without. */
    data class Genre(val id: Int, val name: String)

    /** A genre's new releases, popular albums and popular songs. */
    class Explore(val newAlbums: List<Album>, val albums: List<Album>, val songs: List<Song>)

    private const val DAY = 24 * 60 * 60 * 1000L

    // Not too many searches on Monochrome, or calls to Deezer, at once.
    private val searches = Semaphore(4)

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun firstArtist(name: String): String = name.split(", ", " & ", " feat. ", " ft. ").first().trim()

    // ---------------------------------------------------------------- finding things on Monochrome

    /**
     * Monochrome's copy of [song]: itself if it's Monochrome's, else the song with the same title
     * by a shared artist and much the same length, found by searching. Kept a month (a miss three days).
     */
    suspend fun copyOf(song: Song): Song? {
        if (Monochrome.isTrack(song.id)) return song
        val title = PlayCounts.key(song.title)
        val artist = ArtworkSources.plainName(firstArtist(song.artist))
        if (title.isEmpty() || artist.isEmpty()) return null
        val key = "copy:$title|$artist"
        val p = Monochrome.discoverPrefs
        val now = System.currentTimeMillis()
        p?.getString(key, null)?.let { line ->
            val at = line.substringBefore('|').toLongOrNull() ?: 0L
            val rest = line.substringAfter('|', "")
            if (now - at < (if (rest.isEmpty()) 3 else 30) * DAY) {
                return if (rest.isEmpty()) null else runCatching { Song.from(JSONObject(rest)) }.getOrNull()
            }
        }
        val body = searches.withPermit {
            Monochrome.catalogOrNull("/search/tracks?q=${enc(firstArtist(song.artist) + " " + song.title)}&limit=10&offset=0")
        } ?: return null
        val found = Monochrome.ServerLibrary(songs = Monochrome.searchTracks(body), keep = { true }).copiesOf(song).firstOrNull()
        p?.edit()?.putString(key, "$now|" + (found?.toJson()?.toString() ?: ""))?.apply()
        found?.let { Monochrome.rememberSongs(listOf(it)) }
        return found
    }

    /** Monochrome's album called [title] by [artist], found by searching; kept a month (a miss three days). */
    suspend fun albumCopy(title: String, artist: String): Album? {
        val want = PlayCounts.key(title)
        val who = ArtworkSources.plainName(firstArtist(artist))
        if (want.isEmpty() || who.isEmpty()) return null
        val key = "album-copy:$want|$who"
        val p = Monochrome.discoverPrefs
        val now = System.currentTimeMillis()
        p?.getString(key, null)?.let { line ->
            val at = line.substringBefore('|').toLongOrNull() ?: 0L
            val rest = line.substringAfter('|', "")
            if (now - at < (if (rest.isEmpty()) 3 else 30) * DAY) {
                return if (rest.isEmpty()) null else runCatching { Album.from(JSONObject(rest)) }.getOrNull()
            }
        }
        val body = searches.withPermit {
            Monochrome.catalogOrNull("/search/releases?q=${enc(firstArtist(artist) + " " + title)}&limit=10&offset=0")
        } ?: return null
        val byArtist = Monochrome.searchReleases(body).filter { a ->
            val names = a.artist.split(", ").map(ArtworkSources::plainName)
            names.any { it == who || it.contains(who) || who.contains(it) }
        }
        val found = byArtist.firstOrNull { PlayCounts.key(it.name) == want }
            ?: byArtist.firstOrNull { PlayCounts.key(it.name).let { t -> t.isNotEmpty() && (t.startsWith(want) || want.startsWith(t)) } }
        p?.edit()?.putString(key, "$now|" + (found?.toJson()?.toString() ?: ""))?.apply()
        return found
    }

    /** Monochrome's artist for ([id], [name]): the artist themself when [id] is Monochrome's, else by name. */
    suspend fun artistCopy(id: String?, name: String): Artist? =
        if (id != null && Monochrome.isArtist(id)) Artist(id, name) else Monochrome.findArtist(firstArtist(name))

    // ---------------------------------------------------------------- recommendations

    /**
     * About [limit] Monochrome songs like [seeds] (at most eight are used), none of the seeds.
     * [fresh] asks the API for a new shuffle rather than the one it has kept.
     */
    suspend fun radio(seeds: List<Song>, limit: Int = 25, fresh: Boolean = false): List<Song> = coroutineScope {
        if (!Monochrome.enabled() || seeds.isEmpty()) return@coroutineScope emptyList()
        val picked = seeds.distinctBy { it.id }.take(8)
        val seedKeys = picked.mapTo(HashSet()) { PlayCounts.key(it.title) + "|" + ArtworkSources.plainName(firstArtist(it.artist)) }
        fun Song.isSeed() = PlayCounts.key(title) + "|" + ArtworkSources.plainName(firstArtist(artist)) in seedKeys
        if (Monochrome.useApi()) {
            val ids = picked.map { async { copyOf(it) } }.awaitAll().filterNotNull().map { Monochrome.rawTrack(it.id) }.distinct()
            if (ids.isNotEmpty()) {
                val body = Monochrome.apiOrNull(
                    "/v2/discover/radio?ids=${enc(ids.joinToString(","))}&limit=${limit.coerceIn(1, 50)}" + (if (fresh) "&fresh=1" else ""),
                )
                val found = body?.let { Monochrome.tracksIn(it, "tracks") }.orEmpty().filter { !it.isSeed() }.distinctBy { it.id }
                if (found.isNotEmpty()) return@coroutineScope found
            }
        }
        // Deezer's radio of each seed's artist, taken in turn, each song found on Monochrome.
        val artists = picked.map { firstArtist(it.artist) }.filter { it.isNotBlank() }.distinctBy { ArtworkSources.plainName(it) }.take(5)
        val radios = artists.map { name ->
            async {
                val id = searches.withPermit { runCatching { ArtworkSources.deezerArtist(name)?.first }.getOrNull() } ?: return@async emptyList()
                searches.withPermit { Monochrome.deezer("/artist/$id/radio?limit=40") }?.list("data").orEmpty().shuffled()
            }
        }.awaitAll()
        val wanted = interleave(radios).mapNotNull(::deezerSong).filter { !it.isSeed() }
            .distinctBy { PlayCounts.key(it.title) + "|" + ArtworkSources.plainName(it.artist) }
            .take((limit * 1.3).toInt() + 1)
        wanted.map { async { copyOf(it) } }.awaitAll().filterNotNull().distinctBy { it.id }.take(limit)
    }

    /** Monochrome albums like [seeds]: the API's related albums, or the latest albums of artists like theirs. */
    suspend fun albumsLike(seeds: List<Song>, limit: Int = 12): List<Album> = coroutineScope {
        if (!Monochrome.enabled() || seeds.isEmpty()) return@coroutineScope emptyList()
        val picked = seeds.distinctBy { it.id }.take(8)
        if (Monochrome.useApi()) {
            val ids = picked.map { async { copyOf(it) } }.awaitAll().filterNotNull().map { Monochrome.rawTrack(it.id) }.distinct()
            if (ids.isNotEmpty()) {
                val found = Monochrome.apiOrNull("/v2/discover/albums?ids=${enc(ids.joinToString(","))}&limit=${limit.coerceIn(1, 24)}")
                    ?.let { Monochrome.releasesIn(it, "albums") }.orEmpty().distinctBy { it.id }
                if (found.isNotEmpty()) return@coroutineScope found
            }
        }
        val own = picked.mapTo(HashSet()) { ArtworkSources.plainName(firstArtist(it.artist)) }
        val related = picked.map { firstArtist(it.artist) }.distinctBy { ArtworkSources.plainName(it) }.take(4).map { name ->
            async {
                val id = searches.withPermit { runCatching { ArtworkSources.deezerArtist(name)?.first }.getOrNull() } ?: return@async emptyList()
                searches.withPermit { Monochrome.deezer("/artist/$id/related?limit=10") }?.list("data").orEmpty()
            }
        }.awaitAll()
        val people = interleave(related)
            .filter { ArtworkSources.plainName(it.optString("name")) !in own }
            .distinctBy { it.optLong("id") }
            .take((limit * 1.5).toInt())
        people.map { a ->
            async {
                val name = a.optString("name")
                val list = searches.withPermit { Monochrome.deezer("/artist/${a.optLong("id")}/albums?limit=15") }?.list("data").orEmpty()
                val latest = list.filter { it.optString("record_type") != "single" }.maxByOrNull { it.optString("release_date") }
                    ?: return@async null
                albumCopy(latest.optString("title"), name)
            }
        }.awaitAll().filterNotNull().distinctBy { it.id }.take(limit)
    }

    /** Monochrome artists like [artists] ((id, name) pairs, the most liked first), in turn, none of them. */
    suspend fun artistsLike(artists: List<Pair<String?, String>>, limit: Int = 12): List<Artist> = coroutineScope {
        if (!Monochrome.enabled() || artists.isEmpty()) return@coroutineScope emptyList()
        val own = artists.mapTo(HashSet()) { ArtworkSources.plainName(it.second) }
        val lists = artists.take(5).map { (id, name) ->
            async {
                val a = runCatching { artistCopy(id, name) }.getOrNull() ?: return@async emptyList()
                runCatching { Monochrome.similar(a.id, a.name, 8) }.getOrDefault(emptyList())
            }
        }.awaitAll()
        interleave(lists).filter { ArtworkSources.plainName(it.name) !in own }.distinctBy { it.id }.take(limit)
    }

    // ---------------------------------------------------------------- explore

    private val genreCache = HashMap<Boolean, Pair<Long, List<Genre>>>()
    private val exploreCache = HashMap<String, Pair<Long, Explore>>()

    /** The genres there are to explore. */
    suspend fun genres(): List<Genre> {
        if (!Monochrome.enabled()) return emptyList()
        val api = Monochrome.useApi()
        val now = System.currentTimeMillis()
        synchronized(genreCache) { genreCache[api]?.takeIf { now - it.first < DAY }?.let { return it.second } }
        val p = Monochrome.discoverPrefs
        val key = if (api) "genres-api" else "genres-deezer"
        val kept = p?.getString(key, null)?.let { line -> runCatching { readGenres(JSONObject(line)) }.getOrNull() }
        val fresh = kept?.takeIf { now - it.first < DAY }?.second
        val found = fresh ?: run {
            val list = if (api) {
                Monochrome.apiOrNull("/v2/discover/genres")?.let { JSONObject(it).list("genres") }
            } else {
                Monochrome.deezer("/genre")?.list("data")
            }?.mapNotNull { o ->
                val id = o.optInt("id", -1)
                val name = o.optString("name").trim()
                if (id <= 0 || name.isEmpty() || name == "All") null else Genre(id, name)
            }
            if (list.isNullOrEmpty()) return kept?.second.orEmpty()
            p?.edit()?.putString(key, JSONObject().put("at", now).put("genres", JSONArray().apply {
                list.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
            }).toString())?.apply()
            list
        }
        synchronized(genreCache) { genreCache[api] = now to found }
        return found
    }

    private fun readGenres(o: JSONObject): Pair<Long, List<Genre>> =
        o.optLong("at") to o.list("genres").map { Genre(it.getInt("id"), it.getString("name")) }

    /** The genre among [genres] called [name] (a tag such as "Hip-Hop" or "Rock; Metal"), or null. */
    fun genreFor(name: String, genres: List<Genre>): Genre? {
        val parts = name.split(';', ',', '/').map { ArtworkSources.plainName(it) }.filter { it.isNotEmpty() }
        for (part in parts) {
            genres.firstOrNull { ArtworkSources.plainName(it.name) == part }?.let { return it }
        }
        for (part in parts) {
            genres.firstOrNull { val g = ArtworkSources.plainName(it.name); g.contains(part) || part.contains(g) }?.let { return it }
        }
        return null
    }

    /** New releases, popular albums and popular songs in the genre [genreId] (0 for everything), kept a few hours. */
    suspend fun explore(genreId: Int, force: Boolean = false): Explore = coroutineScope {
        val api = Monochrome.useApi()
        val key = "explore-${if (api) "api" else "deezer"}-$genreId"
        val now = System.currentTimeMillis()
        if (!force) synchronized(exploreCache) { exploreCache[key]?.takeIf { now - it.first < 3 * 60 * 60 * 1000L }?.let { return@coroutineScope it.second } }
        val p = Monochrome.discoverPrefs
        val kept = p?.getString(key, null)?.let { runCatching { readExplore(JSONObject(it)) }.getOrNull() }
        if (!force && kept != null && now - kept.first < 6 * 60 * 60 * 1000L) {
            synchronized(exploreCache) { exploreCache[key] = kept }
            return@coroutineScope kept.second
        }
        val found = if (api) {
            Monochrome.apiOrNull("/v2/discover/explore" + (if (genreId > 0) "?genre=$genreId" else ""))?.let { body ->
                Explore(Monochrome.releasesIn(body, "newAlbums"), Monochrome.releasesIn(body, "albums"), Monochrome.tracksIn(body, "tracks"))
            }
        } else {
            val releases = async { searches.withPermit { Monochrome.deezer("/editorial/$genreId/releases?limit=20") }?.list("data").orEmpty() }
            val chartAlbums = async { searches.withPermit { Monochrome.deezer("/chart/$genreId/albums?limit=20") }?.list("data").orEmpty() }
            val chartTracks = async { searches.withPermit { Monochrome.deezer("/chart/$genreId/tracks?limit=25") }?.list("data").orEmpty() }
            suspend fun albums(list: List<JSONObject>) = list.map { o ->
                async { albumCopy(o.optString("title"), o.optJSONObject("artist")?.optString("name").orEmpty()) }
            }.awaitAll().filterNotNull().distinctBy { it.id }
            val newAlbums = async { albums(releases.await().take(16)) }
            val popular = async { albums(chartAlbums.await().take(16)) }
            val songs = async { chartTracks.await().mapNotNull(::deezerSong).map { async { copyOf(it) } }.awaitAll().filterNotNull().distinctBy { it.id } }
            Explore(newAlbums.await(), popular.await(), songs.await())
                .takeIf { it.newAlbums.size + it.albums.size + it.songs.size > 0 }
        }
        if (found == null) return@coroutineScope kept?.second ?: Explore(emptyList(), emptyList(), emptyList())
        p?.edit()?.putString(key, JSONObject().put("at", now)
            .put("newAlbums", JSONArray(found.newAlbums.map { it.toJson() }))
            .put("albums", JSONArray(found.albums.map { it.toJson() }))
            .put("songs", JSONArray(found.songs.map { it.toJson() })).toString())?.apply()
        synchronized(exploreCache) { exploreCache[key] = now to found }
        found
    }

    /** A cover from the genre [genreId]'s explore as it was last kept, without asking for it. */
    fun keptCover(genreId: Int): String? {
        val key = "explore-${if (Monochrome.useApi()) "api" else "deezer"}-$genreId"
        val o = Monochrome.discoverPrefs?.getString(key, null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        return (o.list("newAlbums") + o.list("albums")).firstNotNullOfOrNull { it.optString("coverArt").ifEmpty { null } }
    }

    private fun readExplore(o: JSONObject): Pair<Long, Explore> = o.optLong("at") to Explore(
        o.list("newAlbums").map(Album::from), o.list("albums").map(Album::from),
        o.list("songs").map(Song::from).also(Monochrome::rememberSongs),
    )

    // ---------------------------------------------------------------- helpers

    /** A Deezer track as a song to look for: its title, artist and length. */
    private fun deezerSong(o: JSONObject): Song? {
        val title = o.optString("title_short").ifBlank { o.optString("title") }.trim()
        val artist = o.optJSONObject("artist")?.optString("name").orEmpty().trim()
        if (title.isEmpty() || artist.isEmpty()) return null
        return Song(id = "deezer:" + o.optLong("id"), title = title, artist = artist, duration = o.optInt("duration"))
    }

    private fun JSONObject.list(key: String): List<JSONObject> {
        val a = optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    /** The lists' first items, then their second, and so on. */
    private fun <T> interleave(lists: List<List<T>>): List<T> {
        val out = ArrayList<T>()
        val longest = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) lists.forEach { l -> l.getOrNull(i)?.let(out::add) }
        return out
    }
}
