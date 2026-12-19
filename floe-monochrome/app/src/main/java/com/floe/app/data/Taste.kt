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
 * listening stats (recent plays count most; part of a song counts as liking it, measured against
 * how much you usually hear; only skips in the first seconds count against), your liked songs,
 * your playlists and followed artists, and their genres. Nothing leaves the phone but the songs it seeds recommendations with.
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
            val starred = withTimeoutOrNull(6_000) { runCatching { app.api?.starred() }.getOrNull() }
            // Songs in your playlists count as liked too; it's fine if they aren't loaded yet.
            val inPlaylists = app.inPlaylists.value.orEmpty().filterValues { it.isNotEmpty() }.keys
            val t = build(
                plays, starred?.songs.orEmpty(), System.currentTimeMillis(),
                keptSongs = inPlaylists,
                keptArtists = starred?.artists.orEmpty().map { it.name } + starred?.albums.orEmpty().map { it.artist },
            )
            kept = System.currentTimeMillis() to t
            return t
        }

        /**
         * From [plays] and [liked] songs, as of [now]; [keptSongs] (ids in your playlists) and
         * [keptArtists] (artists you follow or whose albums you've liked) are never left out.
         *
         * Not finishing a song isn't taken as not liking it. A play counts in proportion to how
         * much of the song you heard, measured against how far you usually get (someone who
         * usually stops at 40% gets full credit at about 40%), and a song played on several days
         * counts extra however much of it you heard each time. Only a skip in the first seconds
         * counts against, and lightly. An artist is left out only when you skip nearly all of
         * them early, many times, and nothing says you like them: never one with a liked song or
         * album, a song in a playlist, one you follow, or one you've played through a few times.
         */
        fun build(
            plays: List<Play>, liked: List<Song>, now: Long,
            keptSongs: Set<String> = emptySet(), keptArtists: List<String> = emptyList(),
        ): Taste {
            val songWeight = HashMap<String, Double>()
            val songOf = HashMap<String, Song>()
            val songDays = HashMap<String, MutableSet<Long>>()
            val artistWeight = HashMap<String, Double>()
            val artistId = HashMap<String, Pair<String?, String>>()
            val genreWeight = HashMap<String, Double>()
            val heardArtists = HashSet<String>()
            val heardAlbums = HashSet<String>()
            val earlySkips = HashMap<String, Int>()
            val engaged = HashMap<String, Int>()
            fun fraction(p: Play) = if (p.durationSec > 0) (p.listenedMs / (p.durationSec * 1000.0)).coerceIn(0.0, 1.0) else if (p.counted) 1.0 else 0.0
            // How far into a song you usually get; full credit comes at a bit over half of that
            // (between 10% and 40% of the song).
            val usual = plays.filter { it.durationSec > 0 }.map(::fraction).sorted().let { f -> if (f.isEmpty()) 0.6 else f[f.size / 2] }
            val full = (usual * 0.6).coerceIn(0.1, 0.4)
            fun credit(song: Song?, w: Double, genre: String?, artist: String, people: List<String>, artistRef: Pair<String?, String>?) {
                if (song != null) {
                    songWeight.merge(song.id, w, Double::plus)
                    songOf.putIfAbsent(song.id, song)
                }
                people.firstOrNull()?.let { a ->
                    artistWeight.merge(a, w, Double::plus)
                    if (artistRef != null) artistId.putIfAbsent(a, artistRef)
                }
                genre?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { g -> genreWeight.merge(g, w, Double::plus) }
            }
            for (p in plays) {
                val people = p.artist.split(", ").map { ArtworkSources.plainName(it) }.filter { it.isNotEmpty() }
                heardArtists += people
                if (p.album.isNotBlank()) heardAlbums += albumKey(p.album, p.artist)
                // A play counts less the longer ago it was (half as much after about two months).
                val age = (now - p.startedAt).coerceAtLeast(0L) / DAY.toDouble()
                val fade = exp(-age / 90.0)
                val f = fraction(p)
                // Skipped in the first seconds: before 15 seconds and before half of full credit.
                val early = !p.counted && p.listenedMs < 15_000L && f < full / 2
                val w = when {
                    p.counted || f >= full -> fade
                    early -> -0.25 * fade
                    else -> fade * (f / full)
                }
                people.forEach { a -> if (early) earlySkips.merge(a, 1, Int::plus) else if (f >= full || p.counted) engaged.merge(a, 1, Int::plus) }
                if (!early) songDays.getOrPut(p.songId) { HashSet() } += p.startedAt / DAY
                credit(
                    Song(id = p.songId, title = p.title, artist = p.artist, artistId = p.artistId, album = p.album,
                        albumId = p.albumId, coverArt = p.coverArt, duration = p.durationSec, genre = p.genre),
                    w, p.genre, p.artist, people, p.artistId to p.artist.split(", ").first(),
                )
            }
            // Coming back to a song on three or more days says you like it, finished or not.
            songDays.forEach { (id, days) -> if (days.size >= 3) songWeight.merge(id, 0.5 * (days.size - 2).coerceAtMost(6), Double::plus) }
            // A liked song counts as a few recent plays.
            for (s in liked) {
                val people = s.artist.split(", ").map { ArtworkSources.plainName(it) }.filter { it.isNotEmpty() }
                heardArtists += people.take(1)
                if (s.album.isNotBlank()) heardAlbums += albumKey(s.album, s.artist)
                credit(s, 3.0, s.genre, s.artist, people, s.artistId to s.artist.split(", ").first())
            }
            // What says you like an artist, whatever you skip.
            val likedSongs = liked.mapTo(HashSet()) { it.id } + keptSongs
            val vouched = HashSet<String>()
            keptArtists.forEach { n -> n.split(", ").forEach { vouched += ArtworkSources.plainName(it) } }
            liked.forEach { s -> s.artist.split(", ").forEach { vouched += ArtworkSources.plainName(it) } }
            plays.filter { it.songId in keptSongs }.forEach { p -> p.artist.split(", ").forEach { vouched += ArtworkSources.plainName(it) } }
            // Left out: at least five early skips, nearly all their plays, and nothing vouching for them.
            val skipped = earlySkips.filter { (a, n) -> n >= 5 && (engaged[a] ?: 0) < 3 && n >= 4 * (engaged[a] ?: 0) && a !in vouched }.keys
            // A song you've liked or kept in a playlist is never below zero, however you skipped it.
            likedSongs.forEach { id -> songWeight[id]?.let { if (it <= 0) songWeight[id] = 0.5 } }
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
