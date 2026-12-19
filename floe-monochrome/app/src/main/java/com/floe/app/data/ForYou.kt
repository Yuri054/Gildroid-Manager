package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.Artist
import com.floe.app.api.ArtworkSources
import com.floe.app.api.Monochrome
import com.floe.app.api.MonochromeDiscover
import com.floe.app.api.Song
import com.floe.app.player.PlaySource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Home's music from Monochrome for you, while Monochrome is on: albums and artists like what
 * you've liked over the long term but new to you, and new releases in what you're into lately.
 * Worked out from [Taste], kept on the phone and looked for again twice a day (or when Home is
 * pulled down). Also the mixes, and the exploratory picks that go into mixes and radio.
 */
class ForYou(
    val albums: List<Album>,
    val artists: List<Artist>,
    val newAlbums: List<Album>,
    /** The genre [newAlbums] are in, or null for every genre. */
    val newGenre: String?,
    val at: Long,
) {
    val isEmpty: Boolean get() = albums.isEmpty() && artists.isEmpty() && newAlbums.isEmpty()

    private fun toJson() = JSONObject().put("at", at).put("newGenre", newGenre ?: "")
        .put("albums", JSONArray(albums.map { it.toJson() }))
        .put("artists", JSONArray(artists.map { it.toJson() }))
        .put("newAlbums", JSONArray(newAlbums.map { it.toJson() }))

    /** A mix on Home: its name, a line about it, the songs it starts from and a cover. */
    class Mix(val name: String, val line: String, val seeds: List<Song>, val coverArt: String?)

    companion object {
        private const val KEEP_MS = 12 * 60 * 60 * 1000L
        private const val DAY = 24 * 60 * 60 * 1000L

        private fun prefs(app: FloeApp) = app.getSharedPreferences("monochrome-discover", android.content.Context.MODE_PRIVATE)

        /** What was found last time, if anything. */
        fun kept(app: FloeApp): ForYou? = runCatching {
            val o = JSONObject(prefs(app).getString("for-you", null) ?: return null)
            fun list(key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
            ForYou(
                list("albums").map(Album::from), list("artists").map(Artist::from), list("newAlbums").map(Album::from),
                o.optString("newGenre").ifEmpty { null }, o.optLong("at"),
            )
        }.getOrNull()

        /** What's kept, or found again if it's old or [force]d. Null when there's nothing to go on. */
        suspend fun load(app: FloeApp, force: Boolean = false): ForYou? = coroutineScope {
            val kept = kept(app)
            if (!force && kept != null && System.currentTimeMillis() - kept.at < KEEP_MS) return@coroutineScope kept
            val taste = Taste.of(app)
            if (taste.isEmpty) return@coroutineScope kept
            val hidden = app.library.hidden.value.keys
            fun Album.wanted() = id !in hidden && !taste.skips(artist) && !taste.heardAlbum(name, artist) && !NotInterested.blocksAlbum(this)
            // Albums and artists from the long term: what you've liked all along.
            val albums = async {
                runCatching { MonochromeDiscover.albumsLike(taste.seeds(8), 16) }.getOrDefault(emptyList()).filter { it.wanted() }.take(12)
            }
            val artists = async {
                runCatching { MonochromeDiscover.artistsLike(taste.artists.take(6), 20) }.getOrDefault(emptyList())
                    .filter { !taste.heardArtist(it.name) && !taste.skips(it.name) }.take(12)
            }
            // New releases in what you're into lately, if Monochrome has the genre, else in
            // everything; artists you know, then ones like them, first.
            val newOnes = async {
                val genres = runCatching { MonochromeDiscover.genres() }.getOrDefault(emptyList())
                val genre = (taste.recentGenres + taste.genres).firstNotNullOfOrNull { MonochromeDiscover.genreFor(it, genres) }
                val explore = runCatching { MonochromeDiscover.explore(genre?.id ?: 0) }.getOrNull()
                genre to explore?.newAlbums.orEmpty().filter { it.id !in hidden && !taste.skips(it.artist) && !NotInterested.blocksAlbum(it) }
            }
            val like = artists.await()
            val (genre, fresh) = newOnes.await()
            val known = like.mapTo(HashSet()) { ArtworkSources.plainName(it.name) }
            val sortedNew = fresh.sortedByDescending {
                when {
                    taste.heardArtist(it.artist) -> 2
                    ArtworkSources.plainName(it.artist.split(", ").first()) in known -> 1
                    else -> 0
                }
            }.take(12)
            val found = ForYou(albums.await(), like, sortedNew, genre?.name, System.currentTimeMillis())
            if (found.isEmpty) return@coroutineScope kept ?: found
            prefs(app).edit().putString("for-you", found.toJson().toString()).apply()
            found
        }

        /**
         * Home's mixes: one of what you're into lately, one of your long-time favourites you
         * haven't played lately, then one for each of your genres (lately's first).
         */
        fun mixes(taste: Taste): List<Mix> {
            if (taste.isEmpty) return emptyList()
            val out = ArrayList<Mix>()
            fun who(songs: List<Song>) = songs.map { it.artist.split(", ").first() }.distinct().take(3).joinToString(", ")
            val lately = taste.lately
            out += Mix("Your Monochrome Mix", "${who(lately)} and music like it you haven't heard", lately.take(40), lately.firstOrNull()?.coverArt)
            val allTime = taste.allTime
            if (taste.recentSongs.size >= 8 && allTime.size >= 8) {
                out += Mix("All-time Mix", "Your long-time favourites ${who(allTime)}, and more like them", allTime.take(40), allTime.firstOrNull()?.coverArt)
            }
            (taste.recentGenres + taste.genres).distinctBy { it.lowercase() }.take(4).forEach { g ->
                val songs = taste.songsOf(g)
                if (songs.size >= 3) out += Mix("$g Mix", "${who(songs)} and more $g", songs, songs.firstOrNull()?.coverArt)
            }
            return out
        }

        /**
         * Plays [mix]: Monochrome's songs like a few of its, new to you first, without what you
         * skip or marked Not interested, with some exploratory picks among them; it goes on as a radio.
         */
        fun play(app: FloeApp, mix: Mix) {
            app.scope.launch {
                val taste = Taste.of(app)
                val seeds = taste.seeds(8, mix.seeds)
                val exploring = async { runCatching { exploreFor(app, 30) }.getOrDefault(emptyList()) }
                val found = runCatching { MonochromeDiscover.radio(seeds, 30, fresh = true) }.getOrDefault(emptyList())
                    .filter { !taste.skips(it.artist) && !NotInterested.blocks(it) }
                if (found.isEmpty()) {
                    exploring.cancel()
                    // Nothing from Monochrome: the usual radio, from the server too.
                    com.floe.app.player.Radio.play(app, com.floe.app.player.Radio.of(mix.name, seeds), title = mix.name)
                    return@launch
                }
                val (fresh, known) = found.partition { !taste.heardArtist(it.artist) }
                // Mostly new to you, with some of what you know among it.
                val mixed = ArrayList<Song>()
                val a = fresh.toMutableList(); val b = known.toMutableList()
                while (a.isNotEmpty() || b.isNotEmpty()) {
                    if (a.isNotEmpty() && (b.isEmpty() || mixed.size % 3 != 2)) mixed += a.removeAt(0) else mixed += b.removeAt(0)
                }
                val have = mixed.mapTo(HashSet()) { it.id }
                app.player.play(sprinkle(mixed, exploring.await().filter { it.id !in have }), source = PlaySource("Radio", mix.name))
            }
        }

        // ------------------------------------------------------------ explore and exploit

        /**
         * About [count] × your [Taste.exploreRate] exploratory picks, for a mix or radio of
         * [count] songs: [explorePicks].
         */
        suspend fun exploreFor(app: FloeApp, count: Int): List<Song> {
            if (!Monochrome.enabled()) return emptyList()
            val taste = Taste.of(app)
            return explorePicks(app, taste, (count * taste.exploreRate).roundToInt())
        }

        /**
         * Exploratory picks, as Spotify's recommendations explore as well as exploit: [n] songs
         * further from your taste than a radio goes, each a best-known song of an artist two
         * steps from yours (like artists like yours) that you haven't heard. They're kept, so
         * [Taste] can see how they went: the more of them you listen to, the more there are.
         */
        suspend fun explorePicks(app: FloeApp, taste: Taste, n: Int): List<Song> = coroutineScope {
            if (n <= 0 || taste.isEmpty) return@coroutineScope emptyList()
            val start = taste.recentArtists.ifEmpty { taste.artists }.take(8).shuffled().take(3)
            val own = start.mapTo(HashSet()) { ArtworkSources.plainName(it.second) }
            fun Artist.isNew() = !taste.heardArtist(name) && !taste.skips(name)
            val near = runCatching { MonochromeDiscover.artistsLike(start, 12) }.getOrDefault(emptyList())
            val nearNames = near.mapTo(HashSet()) { ArtworkSources.plainName(it.name) }
            val far = runCatching { MonochromeDiscover.artistsLike(near.shuffled().take(3).map { it.id to it.name }, 16) }.getOrDefault(emptyList())
                .filter { val p = ArtworkSources.plainName(it.name); p !in nearNames && p !in own }
            val pool = (far.filter { it.isNew() }.shuffled() + near.filter { it.isNew() }.shuffled()).distinctBy { it.id }.take(n * 2)
            val picks = pool.map { a ->
                async {
                    runCatching { Monochrome.artist(a.id).topSongs.take(3).shuffled().firstOrNull { !NotInterested.blocks(it) } }.getOrNull()
                }
            }.awaitAll().filterNotNull().distinctBy { it.id }.take(n)
            remember(app, picks)
            picks
        }

        /** The exploratory picks of the last two months, by id. */
        fun explored(app: FloeApp): Set<String> {
            val o = runCatching { JSONObject(prefs(app).getString("explored", null) ?: return emptySet()) }.getOrNull() ?: return emptySet()
            val since = System.currentTimeMillis() - 60 * DAY
            return o.keys().asSequence().filter { o.optLong(it) >= since }.toSet()
        }

        @Synchronized private fun remember(app: FloeApp, picks: List<Song>) {
            if (picks.isEmpty()) return
            val p = prefs(app)
            val o = runCatching { JSONObject(p.getString("explored", null) ?: "{}") }.getOrDefault(JSONObject())
            val now = System.currentTimeMillis()
            picks.forEach { o.put(it.id, now) }
            // Only the last two months are kept.
            o.keys().asSequence().toList().forEach { if (o.optLong(it) < now - 60 * DAY) o.remove(it) }
            p.edit().putString("explored", o.toString()).apply()
        }

        /** [extra] spread evenly through [songs], none at the very start. */
        fun sprinkle(songs: List<Song>, extra: List<Song>): List<Song> {
            if (extra.isEmpty()) return songs
            val out = ArrayList<Song>(songs.size + extra.size)
            val gap = (songs.size + extra.size).toDouble() / (extra.size + 1)
            var next = gap
            val e = extra.toMutableList()
            songs.forEachIndexed { i, s ->
                out += s
                if (e.isNotEmpty() && i + 1 >= next) { out += e.removeAt(0); next += gap }
            }
            out += e
            return out
        }
    }
}
