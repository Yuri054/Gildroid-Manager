package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.Artist
import com.floe.app.api.MonochromeDiscover
import com.floe.app.api.Song
import com.floe.app.player.PlaySource
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Home's music from Monochrome for you, while Monochrome is on: albums and artists like what
 * you play and like but new to you, and new releases in your genre. Worked out from [Taste],
 * kept on the phone and looked for again twice a day (or when Home is pulled down).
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

    /** A mix on Home: its name, the songs it starts from and a cover. */
    class Mix(val name: String, val line: String, val seeds: List<Song>, val coverArt: String?)

    companion object {
        private const val KEEP_MS = 12 * 60 * 60 * 1000L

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
            fun Album.wanted() = id !in hidden && !taste.skips(artist) && !taste.heardAlbum(name, artist)
            val albums = async {
                runCatching { MonochromeDiscover.albumsLike(taste.seeds(8), 16) }.getOrDefault(emptyList()).filter { it.wanted() }.take(12)
            }
            val artists = async {
                runCatching { MonochromeDiscover.artistsLike(taste.artists.take(6), 20) }.getOrDefault(emptyList())
                    .filter { !taste.heardArtist(it.name) && !taste.skips(it.name) }.take(12)
            }
            // New releases in your genre, if Monochrome has it, else in everything; artists you
            // know, then ones like them, first.
            val newOnes = async {
                val genres = runCatching { MonochromeDiscover.genres() }.getOrDefault(emptyList())
                val genre = taste.genres.firstNotNullOfOrNull { MonochromeDiscover.genreFor(it, genres) }
                val explore = runCatching { MonochromeDiscover.explore(genre?.id ?: 0) }.getOrNull()
                genre to explore?.newAlbums.orEmpty().filter { it.id !in hidden && !taste.skips(it.artist) }
            }
            val like = artists.await()
            val (genre, fresh) = newOnes.await()
            val known = like.mapTo(HashSet()) { com.floe.app.api.ArtworkSources.plainName(it.name) }
            val sortedNew = fresh.sortedByDescending {
                when {
                    taste.heardArtist(it.artist) -> 2
                    com.floe.app.api.ArtworkSources.plainName(it.artist.split(", ").first()) in known -> 1
                    else -> 0
                }
            }.take(12)
            val found = ForYou(albums.await(), like, sortedNew, genre?.name, System.currentTimeMillis())
            if (found.isEmpty) return@coroutineScope kept ?: found
            prefs(app).edit().putString("for-you", found.toJson().toString()).apply()
            found
        }

        /** Home's mixes: one of everything you like, then one for each of your top genres. */
        fun mixes(taste: Taste): List<Mix> {
            if (taste.isEmpty) return emptyList()
            val out = ArrayList<Mix>()
            val top = taste.artists.take(3).joinToString(", ") { it.second }
            out += Mix("Your Monochrome Mix", "$top and music like it you haven't heard", taste.songs.take(40), taste.songs.firstOrNull()?.coverArt)
            taste.genres.take(4).forEach { g ->
                val songs = taste.songsOf(g)
                if (songs.size >= 3) {
                    val who = songs.map { it.artist.split(", ").first() }.distinct().take(3).joinToString(", ")
                    out += Mix("$g Mix", "$who and more $g", songs, songs.firstOrNull()?.coverArt)
                }
            }
            return out
        }

        /**
         * Plays [mix]: Monochrome's songs like a few of its, new to you first, without artists
         * you mostly skip; it goes on as a radio.
         */
        fun play(app: FloeApp, mix: Mix) {
            app.scope.launch {
                val taste = Taste.of(app)
                val seeds = taste.seeds(8, mix.seeds)
                val found = runCatching { MonochromeDiscover.radio(seeds, 30, fresh = true) }.getOrDefault(emptyList())
                    .filter { !taste.skips(it.artist) }
                if (found.isEmpty()) {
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
                app.player.play(mixed, source = PlaySource("Radio", mix.name))
            }
        }
    }
}
