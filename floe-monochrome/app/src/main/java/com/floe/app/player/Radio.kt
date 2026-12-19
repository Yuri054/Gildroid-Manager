package com.floe.app.player

import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.Artist
import com.floe.app.api.Playlist
import com.floe.app.api.Song
import com.floe.app.api.Subsonic
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Radio: endless music like a song, album, artist or playlist, from your own server and, while
 * it's on, Monochrome ([com.floe.app.api.MonochromeDiscover.radio]): about a third of it, or two
 * thirds when the seed is Monochrome's own music, and all of it when the server has nothing.
 *
 * It asks the server for similar songs first (Navidrome answers from Last.fm when its agent is on),
 * then the top songs of similar artists, then the seed's genre, and last random songs, so there's
 * always something. About a third comes from the seed's own artists, no artist plays twice in a
 * row, and nothing heard in the last hour comes back.
 */
object Radio {
    /** What a radio is like: its [name] ("<name> Radio"), the songs and artists it starts from. */
    class Seed(
        val name: String,
        val songIds: List<String> = emptyList(),
        val albumId: String? = null,
        val artists: List<Pair<String?, String>> = emptyList(),
        val genres: List<String> = emptyList(),
        /** Songs to start with, before what's like them. */
        val first: List<Song> = emptyList(),
        /** Songs it's like, for Monochrome's radio (which needs songs to start from). */
        val songs: List<Song> = first,
    )

    fun of(song: Song) = Seed(
        song.title, songIds = listOf(song.id), artists = listOf(song.artistId to song.artist),
        genres = listOfNotNull(song.genre), first = listOf(song),
    )

    fun of(album: Album, songs: List<Song> = emptyList()) = Seed(
        album.name, albumId = album.id, artists = listOf(album.artistId to album.artist),
        genres = listOfNotNull(album.genre) + songs.mapNotNull { it.genre }.distinct().take(2),
        first = songs.shuffled().take(1),
        songs = songs.shuffled().take(8),
    )

    fun of(artist: Artist) = Seed(artist.name, artists = listOf(artist.id to artist.name))

    fun of(playlist: Playlist, songs: List<Song>) = of(playlist.name, songs)

    /** From a handful of [songs], as a playlist's radio, and autoplay, start. */
    fun of(name: String, songs: List<Song>): Seed {
        val some = songs.shuffled().take(4)
        return Seed(
            name, songIds = some.map { it.id },
            artists = songs.groupingBy { it.artistId to it.artist }.eachCount().entries.sortedByDescending { it.value }.take(4).map { it.key },
            genres = songs.mapNotNull { it.genre }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key },
            songs = (some + songs.shuffled()).distinctBy { it.id }.take(8),
        )
    }

    /**
     * Exploratory picks for a radio of so many songs ([com.floe.app.data.ForYou.exploreFor]),
     * set by FloeApp; they go in among the rest while Monochrome is on.
     */
    @Volatile var explorer: (suspend (Int) -> List<Song>)? = null

    // What's been heard lately, so a radio doesn't bring it straight back.
    private val heard = LinkedHashMap<String, Long>()
    private const val HOUR = 60 * 60_000L

    @Synchronized fun heard(id: String) {
        val now = System.currentTimeMillis()
        heard.remove(id); heard[id] = now
        val old = heard.entries.iterator()
        while (old.hasNext()) { if (now - old.next().value > HOUR) old.remove() else break }
    }

    @Synchronized private fun recent(): Set<String> = heard.keys.toHashSet()

    /** Plays [seed]'s radio, saying so if the server has nothing for it. */
    fun play(app: FloeApp, seed: Seed, title: String = "${seed.name} Radio") {
        val api = app.api ?: return
        app.scope.launch {
            val songs = seed.first + runCatching { songs(api, seed, seed.first.mapTo(HashSet()) { it.id }, log = app.plays) }.getOrDefault(emptyList())
            if (songs.isEmpty()) app.say("Couldn't find music for $title")
            else app.player.play(songs, source = PlaySource("Radio", title))
        }
    }

    /** About [count] songs like [seed], none of [exclude], in the order they should play. */
    suspend fun songs(
        api: Subsonic, seed: Seed, exclude: Set<String> = emptySet(), count: Int = 25,
        log: com.floe.app.data.PlayLog? = null,
    ): List<Song> = coroutineScope {
        // Heard in the last hour: what the stats log says, and what this run of the app saw.
        val logged = log?.let { l ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { l.songsSince(System.currentTimeMillis() - HOUR) }.getOrDefault(emptySet())
            }
        }.orEmpty()
        val skip = exclude + recent() + logged
        val own = seed.artists.mapNotNullTo(HashSet()) { it.first } + seed.artists.map { it.second.lowercase() }
        fun Song.isOwn() = (artistId != null && artistId in own) || artist.lowercase() in own
        val found = LinkedHashMap<String, Song>()
        // Nothing you've marked Not interested (the song, its album or its artist).
        fun take(songs: List<Song>) = songs.forEach { if (it.id !in skip && it.id !in found && !com.floe.app.data.NotInterested.blocks(it)) found[it.id] = it }

        // Monochrome's songs like it, asked at the same time as the server.
        val ids = seed.songs.map { it.id } + seed.songIds + listOfNotNull(seed.albumId) + seed.artists.mapNotNull { it.first }
        val monoSeed = ids.isNotEmpty() && ids.all { com.floe.app.api.Monochrome.isId(it) }
        val fromMono: kotlinx.coroutines.Deferred<List<Song>>? = if (!com.floe.app.api.Monochrome.enabled()) null else async {
            runCatching {
                val seeds = seed.songs.ifEmpty {
                    // An artist's radio starts from their best-known songs on Monochrome.
                    seed.artists.take(2).flatMap { (id, name) ->
                        runCatching {
                            com.floe.app.api.MonochromeDiscover.artistCopy(id, name)
                                ?.let { com.floe.app.api.Monochrome.artist(it.id).topSongs.take(5) }
                        }.getOrNull().orEmpty()
                    }
                }
                com.floe.app.api.MonochromeDiscover.radio(seeds, count).filter { it.id !in skip && it.id !in exclude }
            }.getOrDefault(emptyList())
        }
        val exploring: kotlinx.coroutines.Deferred<List<Song>>? = explorer?.takeIf { com.floe.app.api.Monochrome.enabled() }?.let { e -> async { runCatching { e(count) }.getOrDefault(emptyList<Song>()) } }
        var mono: List<Song>? = null
        suspend fun monoSongs(): List<Song> = mono ?: (fromMono?.await().orEmpty()).also { mono = it }
        fun enough() = found.values.count { !it.isOwn() } + (mono?.size ?: 0) >= count
        if (monoSeed) monoSongs()

        // What the server says is like it.
        val similar = buildList {
            seed.songIds.forEach { id -> add(async { runCatching { api.similarSongs(id, 40) }.getOrDefault(emptyList()) }) }
            seed.albumId?.let { id -> add(async { runCatching { api.similarSongs(id, 50) }.getOrDefault(emptyList()) }) }
            if (seed.songIds.isEmpty() && seed.albumId == null) seed.artists.mapNotNull { it.first }.forEach { id ->
                add(async { runCatching { api.similarSongs2(id, 50) }.getOrDefault(emptyList()) })
            }
        }.awaitAll()
        similar.forEach { take(it.shuffled()) }
        // The seed's own artists' best-known songs, for their share.
        seed.artists.map { (_, name) -> async { runCatching { api.topSongs(name, 10) }.getOrDefault(emptyList()) } }
            .awaitAll().forEach { take(it.shuffled()) }
        // Artists like them, and their best-known songs.
        if (!enough()) {
            val like = seed.artists.mapNotNull { it.first }.map { id -> async { runCatching { api.similarArtists(id, 8) }.getOrDefault(emptyList()) } }
                .awaitAll().flatten().distinctBy { it.id }.filter { it.id !in own }.shuffled().take(8)
            like.map { a -> async { runCatching { api.topSongs(a.name, 5) }.getOrDefault(emptyList()) } }.awaitAll().forEach(::take)
        }
        // Monochrome's, before falling back on genres and random songs.
        monoSongs()
        // The same genre.
        for (g in seed.genres) {
            if (enough()) break
            take(runCatching { api.songsByGenre(g, 100) }.getOrDefault(emptyList()).shuffled())
        }
        // Anything.
        if (!enough()) take(runCatching { api.randomSongs(100) }.getOrDefault(emptyList()))

        // Monochrome's share: a third, two thirds for its own music, or whatever the server can't fill.
        // A song the server has too plays from the server.
        val have = com.floe.app.api.Monochrome.ServerLibrary(songs = found.values.toList())
        val extra = monoSongs().filter { !have.hasSong(it) && !com.floe.app.data.NotInterested.blocks(it) }
        val monoCount = if (extra.isEmpty()) 0 else minOf(extra.size, maxOf(count * (if (monoSeed) 2 else 1) / 3, count - found.size))
        val serverCount = count - monoCount

        // About one in three from the seed's own artists.
        val mine = found.values.filter { it.isOwn() }.shuffled().toMutableList()
        val others = found.values.filter { !it.isOwn() }.shuffled().toMutableList()
        val mixed = ArrayList<Song>(count)
        while (mixed.size < serverCount && (mine.isNotEmpty() || others.isNotEmpty())) {
            val fromMine = mine.isNotEmpty() && (others.isEmpty() || mixed.size % 3 == 2)
            mixed += if (fromMine) mine.removeAt(0) else others.removeAt(0)
        }
        // Monochrome's spread through the server's, in proportion.
        val theirs = extra.take(monoCount).toMutableList()
        val total = mixed.size + theirs.size
        val out = ArrayList<Song>(total)
        var used = 0
        while (mixed.isNotEmpty() || theirs.isNotEmpty()) {
            val wantMono = theirs.isNotEmpty() && (mixed.isEmpty() || used.toDouble() / (out.size + 1) < monoCount.toDouble() / total)
            if (wantMono) { out += theirs.removeAt(0); used++ } else out += mixed.removeAt(0)
        }
        // Then a few exploratory picks among them.
        val queued = out.mapTo(HashSet()) { it.id }
        val picks = exploring?.await().orEmpty().filter { it.id !in skip && it.id !in queued && !com.floe.app.data.NotInterested.blocks(it) }
        com.floe.app.data.ForYou.sprinkle(spread(out), picks)
    }

    /** [songs] with no artist twice in a row, where that can be done. */
    private fun spread(songs: List<Song>): List<Song> {
        val left = songs.toMutableList()
        val out = ArrayList<Song>(songs.size)
        while (left.isNotEmpty()) {
            val last = out.lastOrNull()?.artist
            val i = left.indexOfFirst { it.artist != last }.takeIf { it >= 0 } ?: 0
            out += left.removeAt(i)
        }
        return out
    }
}
