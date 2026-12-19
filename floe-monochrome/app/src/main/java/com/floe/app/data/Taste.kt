package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.ArtworkSources
import com.floe.app.api.PlayCounts
import com.floe.app.api.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.exp

/**
 * What you like, for picking music from Monochrome you haven't heard: worked out from your
 * listening stats (recent plays count most, songs skipped early count against), your liked
 * songs and their genres. Nothing leaves the phone but the songs it seeds recommendations with.
 */
class Taste(
    /** The songs you like most, the most first. */
    val songs: List<Song>,
    /** The artists you like most, as (id, name), the most first. */
    val artists: List<Pair<String?, String>>,
    /** Your genres, the most played first. */
    val genres: List<String>,
    /** Every artist you've played (plain names), so recommendations can be new to you. */
    val heardArtists: Set<String>,
    /** Every album you've played ("title|artist" keys). */
    val heardAlbums: Set<String>,
    /** Artists you mostly skip (plain names): left out of recommendations. */
    val skipped: Set<String>,
) {
    val isEmpty: Boolean get() = songs.isEmpty()

    /** Up to [n] of your songs to start from, the ones you like most more often, so mixes vary. */
    fun seeds(n: Int = 8, from: List<Song> = songs): List<Song> {
        val pool = from.take(40).toMutableList()
        val out = ArrayList<Song>()
        while (out.size < n && pool.isNotEmpty()) {
            // Earlier (better liked) songs are likelier: pick from the first half of what's left, mostly.
            val i = (Math.random() * Math.random() * pool.size).toInt().coerceIn(0, pool.lastIndex)
            val s = pool.removeAt(i)
            if (out.count { it.artist == s.artist } < 2) out += s
        }
        return out
    }

    /** Your songs of [genre]. */
    fun songsOf(genre: String): List<Song> = songs.filter { s -> s.genre?.split(';')?.any { it.trim().equals(genre, ignoreCase = true) } == true }

    /** Whether [artist] is one you mostly skip. */
    fun skips(artist: String): Boolean = artist.split(", ").any { ArtworkSources.plainName(it) in skipped }

    /** Whether you've played the album [name] by [artist]. */
    fun heardAlbum(name: String, artist: String): Boolean = albumKey(name, artist) in heardAlbums

    /** Whether you've played anything by [artist]. */
    fun heardArtist(artist: String): Boolean = artist.split(", ").any { ArtworkSources.plainName(it) in heardArtists }

    companion object {
        private const val DAY = 24 * 60 * 60 * 1000L

        private fun albumKey(name: String, artist: String) =
            PlayCounts.key(name) + "|" + ArtworkSources.plainName(artist.split(", ").first())

        private var kept: Pair<Long, Taste>? = null

        /** Yours, worked out again at most every ten minutes. */
        suspend fun of(app: FloeApp): Taste {
            kept?.takeIf { System.currentTimeMillis() - it.first < 10 * 60_000L }?.let { return it.second }
            val plays = withContext(Dispatchers.IO) { runCatching { app.plays.all() }.getOrDefault(emptyList()) }
                .filter { !com.floe.app.api.Audiobooks.isSpoken(it.songId) && !com.floe.app.api.Podcasts.isEpisode(it.songId) }
            val liked = withTimeoutOrNull(6_000) { runCatching { app.api?.starred()?.songs }.getOrNull() }.orEmpty()
            val t = build(plays, liked, System.currentTimeMillis())
            kept = System.currentTimeMillis() to t
            return t
        }

        /** From [plays] and [liked] songs, as of [now]. */
        fun build(plays: List<Play>, liked: List<Song>, now: Long): Taste {
            val songWeight = HashMap<String, Double>()
            val songOf = HashMap<String, Song>()
            val artistWeight = HashMap<String, Double>()
            val artistId = HashMap<String, Pair<String?, String>>()
            val genreWeight = HashMap<String, Double>()
            val heardArtists = HashSet<String>()
            val heardAlbums = HashSet<String>()
            val skips = HashMap<String, Int>()
            val listens = HashMap<String, Int>()
            for (p in plays) {
                val people = p.artist.split(", ").map { ArtworkSources.plainName(it) }.filter { it.isNotEmpty() }
                heardArtists += people
                if (p.album.isNotBlank()) heardAlbums += albumKey(p.album, p.artist)
                // A play counts less the longer ago it was (half as much after about two months).
                val age = (now - p.startedAt).coerceAtLeast(0L) / DAY.toDouble()
                val fade = exp(-age / 90.0)
                val skipped = !p.counted && p.durationSec > 0 && p.listenedMs < p.durationSec * 1000L * 0.3
                val w = if (p.counted) fade else if (skipped) -0.5 * fade else 0.0
                people.forEach { a -> if (skipped) skips.merge(a, 1, Int::plus) else if (p.counted) listens.merge(a, 1, Int::plus) }
                if (w == 0.0) continue
                songWeight.merge(p.songId, w, Double::plus)
                if (p.songId !in songOf) songOf[p.songId] = Song(
                    id = p.songId, title = p.title, artist = p.artist, artistId = p.artistId, album = p.album,
                    albumId = p.albumId, coverArt = p.coverArt, duration = p.durationSec, genre = p.genre,
                )
                people.firstOrNull()?.let { a ->
                    artistWeight.merge(a, w, Double::plus)
                    if (a !in artistId) artistId[a] = p.artistId to p.artist.split(", ").first()
                }
                p.genre?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { g -> genreWeight.merge(g, w, Double::plus) }
            }
            // A liked song counts as a few recent plays.
            for (s in liked) {
                songWeight.merge(s.id, 3.0, Double::plus)
                songOf.putIfAbsent(s.id, s)
                val a = ArtworkSources.plainName(s.artist.split(", ").first())
                if (a.isNotEmpty()) {
                    artistWeight.merge(a, 2.0, Double::plus)
                    artistId.putIfAbsent(a, s.artistId to s.artist.split(", ").first())
                    heardArtists += a
                }
                if (s.album.isNotBlank()) heardAlbums += albumKey(s.album, s.artist)
                s.genre?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { g -> genreWeight.merge(g, 2.0, Double::plus) }
            }
            // Mostly skipped: skipped at least three times, and more often than played through.
            val skipped = skips.filter { (a, n) -> n >= 3 && n > (listens[a] ?: 0) }.keys
            return Taste(
                songs = songWeight.entries.filter { it.value > 0 }.sortedByDescending { it.value }.mapNotNull { songOf[it.key] }
                    .filter { ArtworkSources.plainName(it.artist.split(", ").first()) !in skipped }.take(200),
                artists = artistWeight.entries.filter { it.value > 0 && it.key !in skipped }.sortedByDescending { it.value }
                    .mapNotNull { artistId[it.key] }.take(30),
                genres = genreWeight.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key }.take(8),
                heardArtists = heardArtists,
                heardAlbums = heardAlbums,
                skipped = skipped,
            )
        }
    }
}
