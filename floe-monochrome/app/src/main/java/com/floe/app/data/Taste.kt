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
 * What you like, for picking music you haven't heard, as Spotify's taste profile: worked out on
 * the phone from your listening stats, liked songs, playlists (but not ones left out of your
 * taste profile), followed artists and their genres.
 *
 * Two views of it, as Spotify keeps: the long term (all your listening, recent plays counting
 * most) and the short term (the last few weeks). Not finishing a song isn't taken as not liking
 * it, and a skip counts against a song only when Floe chose it (a radio, mix, autoplay or Smart
 * Shuffle); skipping in your own album or playlist means "not now". It also keeps how the
 * exploratory picks Floe made went ([exploreRate]).
 */
class Taste(
    /** The songs you like most over the long term, the most first. */
    val songs: List<Song>,
    /** The artists you like most over the long term, as (id, name), the most first. */
    val artists: List<Pair<String?, String>>,
    /** Your genres over the long term, the most played first. */
    val genres: List<String>,
    /** Every artist you've played (plain names), so recommendations can be new to you. */
    val heardArtists: Set<String>,
    /** Every album you've played ("title|artist" keys). */
    val heardAlbums: Set<String>,
    /** Artists you skip nearly every time Floe picks them (plain names): left out of recommendations. */
    val skipped: Set<String>,
    /** The songs you've liked most in the last few weeks; empty when you've hardly played anything lately. */
    val recentSongs: List<Song> = emptyList(),
    /** The artists of the last few weeks. */
    val recentArtists: List<Pair<String?, String>> = emptyList(),
    /** The genres of the last few weeks. */
    val recentGenres: List<String> = emptyList(),
    /** How much of a mix should be exploratory picks: more when they've gone down well. */
    val exploreRate: Double = 0.15,
) {
    val isEmpty: Boolean get() = songs.isEmpty()

    /** What you're into lately, or your long-term favourites when there isn't enough of it. */
    val lately: List<Song> get() = if (recentSongs.size >= 8) recentSongs else songs

    /** Your long-term favourites you haven't played lately. */
    val allTime: List<Song> get() {
        val now = recentSongs.take(40).mapTo(HashSet()) { it.id }
        return songs.filter { it.id !in now }
    }

    /** Up to [n] of [from] to start from, the better liked more often, so mixes vary. */
    fun seeds(n: Int = 8, from: List<Song> = songs): List<Song> {
        val pool = from.take(40).toMutableList()
        val out = ArrayList<Song>()
        while (out.size < n && pool.isNotEmpty()) {
            // Earlier (better liked) songs are likelier.
            val i = (Math.random() * Math.random() * pool.size).toInt().coerceIn(0, pool.lastIndex)
            val s = pool.removeAt(i)
            if (out.count { it.artist == s.artist } < 2) out += s
        }
        return out
    }

    /** Your songs of [genre], lately's first. */
    fun songsOf(genre: String): List<Song> = (recentSongs + songs).distinctBy { it.id }
        .filter { s -> s.genre?.split(';')?.any { it.trim().equals(genre, ignoreCase = true) } == true }

    /** Whether [artist] is one to leave out: skipped nearly every time, or marked Don't recommend. */
    fun skips(artist: String): Boolean = artist.split(", ").any { ArtworkSources.plainName(it) in skipped } || NotInterested.isArtist(artist)

    /** Whether you've played the album [name] by [artist]. */
    fun heardAlbum(name: String, artist: String): Boolean = albumKey(name, artist) in heardAlbums

    /** Whether you've played anything by [artist]. */
    fun heardArtist(artist: String): Boolean = artist.split(", ").any { ArtworkSources.plainName(it) in heardArtists }

    companion object {
        private const val DAY = 24 * 60 * 60 * 1000L

        private fun albumKey(name: String, artist: String) =
            PlayCounts.key(name) + "|" + ArtworkSources.plainName(artist.split(", ").first())

        @Volatile private var kept: Pair<Long, Taste>? = null

        /** Forgets the worked-out taste, so the next [of] works it out again (after a Not interested, say). */
        fun forget() { kept = null }

        /** Yours, worked out again at most every ten minutes. */
        suspend fun of(app: FloeApp): Taste {
            kept?.takeIf { System.currentTimeMillis() - it.first < 10 * 60_000L }?.let { return it.second }
            val plays = withContext(Dispatchers.IO) { runCatching { app.plays.all() }.getOrDefault(emptyList()) }
                .filter { !com.floe.app.api.Audiobooks.isSpoken(it.songId) && !com.floe.app.api.Podcasts.isEpisode(it.songId) }
            val starred = withTimeoutOrNull(6_000) { runCatching { app.api?.starred() }.getOrNull() }
            // Songs in your playlists count as liked, but not ones only in playlists left out of your taste.
            val untasted = app.playlistPrefs.untasted.value
            val inPlaylists = app.inPlaylists.value.orEmpty().filterValues { ids -> ids.any { it !in untasted } }.keys
            val explored = ForYou.explored(app)
            val t = build(
                plays, starred?.songs.orEmpty(), System.currentTimeMillis(),
                keptSongs = inPlaylists,
                keptArtists = starred?.artists.orEmpty().map { it.name } + starred?.albums.orEmpty().map { it.artist },
                explored = explored,
                exploredRejected = explored.count { id -> id in NotInterested.songs.value },
            )
            kept = System.currentTimeMillis() to t
            return t
        }

        /**
         * From [plays] and [liked] songs, as of [now]; [keptSongs] (ids in your playlists) and
         * [keptArtists] (artists you follow or whose albums you've liked) are never left out.
         * [explored] are the exploratory picks Floe made, [exploredRejected] how many of them
         * you marked Not interested.
         *
         * A play counts in proportion to how much of the song you heard, measured against how
         * far you usually get (someone who usually stops at 40% gets full credit at about 25%),
         * and a song played on several days counts extra however much of it you heard each time.
         * Only a skip in the first seconds counts against, and only when Floe chose the song: a
         * skip in your own album or playlist counts for nothing. An artist is left out only when
         * you skip nearly all of Floe's picks of them early, many times, and nothing says you
         * like them: never one with a liked song or album, a song in a playlist, one you follow,
         * or one you've played through a few times.
         */
        fun build(
            plays: List<Play>, liked: List<Song>, now: Long,
            keptSongs: Set<String> = emptySet(), keptArtists: List<String> = emptyList(),
            explored: Set<String> = emptySet(), exploredRejected: Int = 0,
        ): Taste {
            val long = Board()
            val recent = Board()
            val songOf = HashMap<String, Song>()
            val songDays = HashMap<String, MutableSet<Long>>()
            val artistId = HashMap<String, Pair<String?, String>>()
            val heardArtists = HashSet<String>()
            val heardAlbums = HashSet<String>()
            val earlySkips = HashMap<String, Int>()
            val engaged = HashMap<String, Int>()
            var exploreHits = 0
            var exploreMisses = 0
            fun fraction(p: Play) = if (p.durationSec > 0) (p.listenedMs / (p.durationSec * 1000.0)).coerceIn(0.0, 1.0) else if (p.counted) 1.0 else 0.0
            // How far into a song you usually get; full credit comes at a bit over half of that
            // (between 10% and 40% of the song).
            val usual = plays.filter { it.durationSec > 0 }.map(::fraction).sorted().let { f -> if (f.isEmpty()) 0.6 else f[f.size / 2] }
            val full = (usual * 0.6).coerceIn(0.1, 0.4)
            for (p in plays) {
                val people = p.artist.split(", ").map { ArtworkSources.plainName(it) }.filter { it.isNotEmpty() }
                heardArtists += people
                if (p.album.isNotBlank()) heardAlbums += albumKey(p.album, p.artist)
                val age = (now - p.startedAt).coerceAtLeast(0L) / DAY.toDouble()
                val f = fraction(p)
                val heard = p.counted || f >= full
                // Skipped in the first seconds: before 15 seconds and before half of full credit.
                val early = !p.counted && p.listenedMs < 15_000L && f < full / 2
                // Who chose it: a skip of your own pick is "not now", of Floe's "not this".
                val floeChose = p.context == "radio" || p.context == "autoplay"
                val countsAgainst = early && p.context != "yours"
                val strength = when {
                    heard -> 1.0
                    early -> if (!countsAgainst) 0.0 else if (floeChose) -0.4 else -0.25
                    else -> f / full
                }
                if (p.songId in explored) { if (heard) exploreHits++ else if (early) exploreMisses++ }
                people.forEach { a -> if (countsAgainst) earlySkips.merge(a, 1, Int::plus) else if (heard) engaged.merge(a, 1, Int::plus) }
                if (!early) songDays.getOrPut(p.songId) { HashSet() } += p.startedAt / DAY
                songOf.putIfAbsent(p.songId, Song(
                    id = p.songId, title = p.title, artist = p.artist, artistId = p.artistId, album = p.album,
                    albumId = p.albumId, coverArt = p.coverArt, duration = p.durationSec, genre = p.genre,
                ))
                people.firstOrNull()?.let { a -> artistId.putIfAbsent(a, p.artistId to p.artist.split(", ").first()) }
                if (strength == 0.0) continue
                // The long term: half as much after about two months. The short term: the last
                // four weeks, half as much after about a week.
                long.add(p.songId, people.firstOrNull(), p.genre, strength * exp(-age / 90.0))
                if (age <= 28) recent.add(p.songId, people.firstOrNull(), p.genre, strength * exp(-age / 10.0))
            }
            // Coming back to a song on three or more days says you like it, finished or not.
            songDays.forEach { (id, days) -> if (days.size >= 3) long.song.merge(id, 0.5 * (days.size - 2).coerceAtMost(6), Double::plus) }
            // A liked song counts as a few recent plays (in the long term: it isn't news).
            for (s in liked) {
                val people = s.artist.split(", ").map { ArtworkSources.plainName(it) }.filter { it.isNotEmpty() }
                heardArtists += people.take(1)
                if (s.album.isNotBlank()) heardAlbums += albumKey(s.album, s.artist)
                songOf.putIfAbsent(s.id, s)
                people.firstOrNull()?.let { a -> artistId.putIfAbsent(a, s.artistId to s.artist.split(", ").first()) }
                long.add(s.id, people.firstOrNull(), s.genre, 3.0)
            }
            // What says you like an artist, whatever you skip.
            val likedSongs = liked.mapTo(HashSet()) { it.id } + keptSongs
            val vouched = HashSet<String>()
            keptArtists.forEach { n -> n.split(", ").forEach { vouched += ArtworkSources.plainName(it) } }
            liked.forEach { s -> s.artist.split(", ").forEach { vouched += ArtworkSources.plainName(it) } }
            plays.filter { it.songId in keptSongs }.forEach { p -> p.artist.split(", ").forEach { vouched += ArtworkSources.plainName(it) } }
            // Left out: at least five early skips of Floe's picks, nearly all their plays, and nothing vouching for them.
            val skipped = earlySkips.filter { (a, n) -> n >= 5 && (engaged[a] ?: 0) < 3 && n >= 4 * (engaged[a] ?: 0) && a !in vouched }.keys
            // A song you've liked or kept in a playlist is never below zero, however you skipped it.
            likedSongs.forEach { id -> long.song[id]?.let { if (it <= 0) long.song[id] = 0.5 } }
            fun songsOf(b: Board, n: Int) = b.song.entries.filter { it.value > 0 }.sortedByDescending { it.value }.mapNotNull { songOf[it.key] }
                .filter { ArtworkSources.plainName(it.artist.split(", ").first()) !in skipped }.take(n)
            fun artistsOf(b: Board, n: Int) = b.artist.entries.filter { it.value > 0 && it.key !in skipped }.sortedByDescending { it.value }
                .mapNotNull { artistId[it.key] }.take(n)
            fun genresOf(b: Board, n: Int) = b.genre.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key }.take(n)
            // Exploratory picks: 15% to start with, from 5% (they keep missing) to 25% (they keep landing).
            val misses = exploreMisses + exploredRejected
            val rate = 0.05 + 0.2 * (exploreHits + 1.0) / (exploreHits + misses + 2.0)
            return Taste(
                songs = songsOf(long, 200),
                artists = artistsOf(long, 30),
                genres = genresOf(long, 8),
                heardArtists = heardArtists,
                heardAlbums = heardAlbums,
                skipped = skipped,
                recentSongs = songsOf(recent, 100),
                recentArtists = artistsOf(recent, 20),
                recentGenres = genresOf(recent, 6),
                exploreRate = rate,
            )
        }

        /** Weights of songs, artists and genres. */
        private class Board {
            val song = HashMap<String, Double>()
            val artist = HashMap<String, Double>()
            val genre = HashMap<String, Double>()
            fun add(songId: String, artist: String?, genres: String?, w: Double) {
                song.merge(songId, w, Double::plus)
                artist?.let { this.artist.merge(it, w, Double::plus) }
                genres?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { g -> genre.merge(g, w, Double::plus) }
            }
        }
    }
}
