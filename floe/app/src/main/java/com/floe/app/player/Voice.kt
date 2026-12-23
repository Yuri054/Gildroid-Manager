package com.floe.app.player

import android.content.Intent
import android.os.Bundle
import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.Artist
import com.floe.app.api.Podcasts
import com.floe.app.api.Reach
import com.floe.app.api.SearchResults
import com.floe.app.api.Song
import com.floe.app.api.Stations
import com.floe.app.api.Subsonic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.Normalizer

/**
 * What someone asked for out loud: "play Yellow by Coldplay", "shuffle my liked songs".
 * [name] is the thing asked for, [by] whose it is, and [words] all that was said about it, for
 * names that only look like a pattern ("Stand by Me", "Roxy Music").
 */
data class VoiceAsk(
    val kind: Kind,
    val name: String = "",
    val by: String = "",
    val shuffle: Boolean = false,
    val words: String = name,
) {
    enum class Kind { ANYTHING, BEST, LIKED, PLAYLIST, ALBUM, ARTIST, SONG, GENRE, STATION, RADIO, PODCAST }

    companion object {
        private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

        private val HEY = rx("""^(hey|ok|okay) google,?\s+""")
        private val PLAY = rx("""^(please )?(play|put on|listen to)\s+(me )?""")
        private val SHUFFLE = rx("""^(please )?shuffle(\s+|$)""")
        // Floe is often heard as "flow".
        private val ON_FLOE = rx("""(^|\s+)(on|in|using) (floe|flow|flo)$""")
        private val ANYTHING = rx("""((some|my|any) )?(music|songs|tunes)|something|anything|(my|the) (library|music library)|everything|all (my )?(music|songs)""")
        private val LIKED = rx("""(my |the )?(liked|favou?rite|starred|loved) (songs|music|tracks)( playlist)?|my (likes|favou?rites)|(the )?(songs|music) (that )?i('ve)? (like|liked|love)""")
        private val STATION = rx("""(the )?(internet )?radio station (.+)""")
        private val RADIO = rx("""(.+) radio( station)?""")
        private val LIKE = rx("""(songs|music|something|stuff) (like|similar to) (.+)""")
        private val PODCAST = rx("""((the |my )?(latest|newest|last) episode of )?(the )?podcast (.+)|((the |my )?(latest|newest|last) episode of )(.+?)( podcast)?|(the )?(.+) podcast""")
        private val PLAYLIST = rx("""(my |the )?playlist (called |named )?(.+)""")
        private val PLAYLIST_AFTER = rx("""(my |the )?(.+) playlist""")
        private val ALBUM = rx("""(the )?album (called |named )?(.+?)( by (.+))?""")
        private val ALBUM_AFTER = rx("""(the )?(.+) album( by (.+))?""")
        private val ARTIST = rx("""(the )?(artist|band) (.+)|(some |all |all the )?(songs|music|tracks|something|stuff) (by|from) (.+)""")
        private val SONG = rx("""(the )?(song|track) (called |named )?(.+?)( by (.+))?""")
        private val GENRE = rx("""(some )?(.+) (music|songs)""")
        private val BY = rx("""(.+) by (.+)""")
        private val SOME = rx("""some (.+)""")

        /** Reads what was said, in English; anything it doesn't know is a name to look for. */
        fun of(query: String?): VoiceAsk {
            var said = query.orEmpty().trim().trimEnd('.', '?', '!').trim().replace(HEY, "")
            val shuffle = SHUFFLE.containsMatchIn(said)
            // A title can start with "Play" too ("Play with Fire"): it's looked for as it was said as well.
            val whole = (if (shuffle) said.replace(SHUFFLE, "") else said).replace(ON_FLOE, "").trim()
            said = said.replace(if (shuffle) SHUFFLE else PLAY, "").replace(ON_FLOE, "").trim()
            if (said.equals("play", ignoreCase = true) || said.equals("floe", ignoreCase = true)) said = ""
            fun ask(kind: Kind, name: String = "", by: String = "") =
                VoiceAsk(kind, name.trim(), by.trim(), shuffle, whole)
            fun Regex.of(s: String): List<String>? = matchEntire(s)?.groupValues

            if (said.isEmpty() || ANYTHING.matches(said)) return ask(Kind.ANYTHING)
            if (LIKED.matches(said)) return ask(Kind.LIKED)
            STATION.of(said)?.let { return ask(Kind.STATION, it[3]) }
            LIKE.of(said)?.let { return ask(Kind.RADIO, it[3]) }
            PODCAST.of(said)?.let { return ask(Kind.PODCAST, it[5].ifEmpty { it[9] }.ifEmpty { it[12] }) }
            PLAYLIST.of(said)?.let { return ask(Kind.PLAYLIST, it[3]) }
            PLAYLIST_AFTER.of(said)?.let { return ask(Kind.PLAYLIST, it[2]) }
            ALBUM.of(said)?.let { return ask(Kind.ALBUM, it[3], it[5]) }
            ALBUM_AFTER.of(said)?.let { return ask(Kind.ALBUM, it[2], it[4]) }
            ARTIST.of(said)?.let { return ask(Kind.ARTIST, it[3].ifEmpty { it[7] }) }
            SONG.of(said)?.let { return ask(Kind.SONG, it[4], it[6]) }
            RADIO.of(said)?.let { return ask(Kind.RADIO, it[1]) }
            GENRE.of(said)?.let { return ask(Kind.GENRE, it[2]) }
            BY.of(said)?.let { return ask(Kind.BEST, it[1], it[2]) }
            SOME.of(said)?.let { return ask(Kind.BEST, it[1]) }
            return ask(Kind.BEST, said)
        }

        /**
         * What Google Assistant or a car asked for: it often says which kind of thing it is
         * ([focus]) and names its parts. Without that, the words themselves are read.
         */
        fun of(
            query: String?, focus: String?, title: String? = null, artist: String? = null,
            album: String? = null, playlist: String? = null, genre: String? = null,
        ): VoiceAsk {
            val read = of(query)
            // "Liked songs", radios and podcasts are Floe's own to know.
            if (read.kind == Kind.LIKED || read.kind == Kind.RADIO || read.kind == Kind.STATION || read.kind == Kind.PODCAST) return read
            fun ask(kind: Kind, name: String?, by: String? = null) = name?.trim()?.ifEmpty { null }
                ?.let { VoiceAsk(kind, it, by.orEmpty().trim(), read.shuffle, read.words.ifEmpty { it }) }
            return when (focus?.substringAfterLast('/')) {
                "playlist" -> ask(Kind.PLAYLIST, playlist)?.let { if (LIKED.matches(it.name)) it.copy(kind = Kind.LIKED) else it }
                "album" -> ask(Kind.ALBUM, album, artist)
                "artist" -> ask(Kind.ARTIST, artist)
                "genre" -> ask(Kind.GENRE, genre)
                "audio" -> ask(Kind.SONG, title, artist)
                else -> null
            } ?: read
        }

        /** The same, from a request's [query] and extras (android.provider.MediaStore's names). */
        fun of(query: String?, extras: Bundle?): VoiceAsk = of(
            query,
            focus = extras?.getString("android.intent.extra.focus"),
            title = extras?.getString("android.intent.extra.title"),
            artist = extras?.getString("android.intent.extra.artist"),
            album = extras?.getString("android.intent.extra.album"),
            playlist = extras?.getString("android.intent.extra.playlist"),
            genre = extras?.getString("android.intent.extra.genre"),
        )

        // How well a name fits what was heard. Speech has no capitals, accents or punctuation.

        const val SAME = 3
        const val STARTS = 2
        const val HAS = 1

        private val MARKS = Regex("\\p{M}+")
        private val EXTRAS = Regex("""\s*[(\[].*?[)\]]|\s+-\s+.*$""")
        private val NOT_WORDS = Regex("[^\\p{L}\\p{N}]+")

        private fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
            .replace("&", " and ").replace("'", "").replace("’", "").replace(NOT_WORDS, " ").trim().removePrefix("the ")

        /** [SAME], [STARTS] (it goes on after what was said), [HAS], or 0 when [name] isn't like [said]. */
        fun fit(name: String, said: String): Int {
            val s = plain(said)
            if (s.isEmpty()) return 0
            val n = plain(name)
            val short = plain(name.replace(EXTRAS, ""))
            fun tight(x: String) = x.replace(" ", "")
            return when {
                n == s || short == s || tight(n) == tight(s) -> SAME
                n.startsWith("$s ") -> STARTS
                " $n ".contains(" $s ") -> HAS
                else -> 0
            }
        }
    }
}

/** Finds and plays what's asked for by voice, from Google Assistant or a car. */
object Voice {
    const val PLAY_FROM_SEARCH = "android.media.action.MEDIA_PLAY_FROM_SEARCH"

    /** What to play: [songs] from [start], [startMs] into it. */
    class Found(
        val songs: List<Song>,
        val source: PlaySource?,
        val start: Int = 0,
        val startMs: Long = 0,
        val shuffle: Boolean = false,
    )

    /** Plays what [intent] asks for, in the app. True if it was such a request. */
    fun handle(app: FloeApp, intent: Intent?): Boolean {
        if (intent?.action != PLAY_FROM_SEARCH) return false
        // Coming back to Floe from the recent apps brings the same request again.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return false
        if (app.settings.server.value == null) return true
        val ask = VoiceAsk.of(intent.getStringExtra("query"), intent.extras)
        if (ask.kind == VoiceAsk.Kind.ANYTHING && !ask.shuffle) {
            app.showPlayer.value = true
            app.player.resume(orElse = { play(app, ask) })
        } else {
            play(app, ask)
        }
        return true
    }

    private fun play(app: FloeApp, ask: VoiceAsk) {
        app.scope.launch {
            if (!play(app, listOf(ask))) app.say(if (ask.name.isEmpty()) "Couldn't find any music to play" else "Couldn't find “${ask.name}”")
        }
    }

    /** Plays the first of [asks] (the likeliest of what was heard first) there's music for. False if there's none. */
    suspend fun play(app: FloeApp, asks: List<VoiceAsk>): Boolean {
        for (ask in asks) {
            if (ask.kind == VoiceAsk.Kind.ANYTHING && !ask.shuffle && app.player.state.value.queue.isNotEmpty()) {
                app.player.resume(orElse = {})
                app.showPlayer.value = true
                return true
            }
            val found = find(app, ask) ?: continue
            app.player.play(found.songs, found.start, found.shuffle, found.source, found.startMs)
            app.showPlayer.value = true
            return true
        }
        return false
    }

    /** What to play for [ask], or null when there's nothing like it. */
    suspend fun find(app: FloeApp, ask: VoiceAsk): Found? {
        val found = Finder(app, app.api ?: return null).find(ask) ?: return null
        // Offline, only what's downloaded can play.
        val songs = if (Reach.offline.value) found.songs.filter { app.downloads.bitrateOf(it.id) != null } else found.songs
        if (songs.isEmpty()) return null
        val start = songs.indexOfFirst { it.id == found.songs[found.start].id }.coerceAtLeast(0)
        return Found(songs, found.source, start, found.startMs, ask.shuffle && songs.size > 1)
    }

    private class Finder(private val app: FloeApp, private val api: Subsonic) {
        suspend fun find(ask: VoiceAsk): Found? {
            val kind = when (ask.kind) {
                VoiceAsk.Kind.ANYTHING -> anything()
                VoiceAsk.Kind.LIKED -> found(attempt { api.starred().songs }, PlaySource("Your library", "Liked songs"))
                VoiceAsk.Kind.PLAYLIST -> playlist(ask.name, VoiceAsk.HAS)
                VoiceAsk.Kind.ALBUM -> album(ask.name, ask.by, VoiceAsk.HAS)
                VoiceAsk.Kind.ARTIST -> artist(ask.name, VoiceAsk.HAS)
                VoiceAsk.Kind.SONG -> song(ask.name, ask.by, VoiceAsk.HAS)
                // "Roxy Music" is a band, not a kind of music.
                VoiceAsk.Kind.GENRE -> artist(ask.words, VoiceAsk.SAME) ?: genre(ask.name)
                VoiceAsk.Kind.STATION -> station(ask.name, VoiceAsk.HAS)
                VoiceAsk.Kind.RADIO -> station(ask.words, VoiceAsk.SAME) ?: station(ask.name, VoiceAsk.SAME) ?: radio(ask.name)
                VoiceAsk.Kind.PODCAST -> podcast(ask.name)
                VoiceAsk.Kind.BEST -> null
            }
            return kind ?: if (ask.name.isEmpty()) null else best(ask)
        }

        /** The best match of any kind: an exact name first, then the nearest. */
        private suspend fun best(ask: VoiceAsk): Found? {
            val names = listOf(ask.words, ask.name).filter { it.isNotEmpty() }.distinct()
            for (said in names) {
                // "Yellow by Coldplay" isn't just any "Yellow".
                if (ask.by.isNotEmpty() && said == ask.name) break
                playlist(said, VoiceAsk.SAME)?.let { return it }
                artist(said, VoiceAsk.SAME)?.let { return it }
                album(said, "", VoiceAsk.SAME)?.let { return it }
                song(said, "", VoiceAsk.SAME)?.let { return it }
            }
            if (ask.by.isNotEmpty()) {
                (song(ask.name, ask.by, VoiceAsk.HAS) ?: album(ask.name, ask.by, VoiceAsk.HAS))?.let { return it }
            }
            return genre(ask.name)
                ?: station(ask.name, VoiceAsk.SAME)
                ?: followedPodcast(ask.name, VoiceAsk.SAME)
                ?: artist(ask.name, VoiceAsk.STARTS)
                ?: song(ask.name, "", VoiceAsk.STARTS)
                ?: album(ask.name, "", VoiceAsk.STARTS)
                ?: playlist(ask.name, VoiceAsk.HAS)
                // The server matches loosely, so its first answer is still a good guess.
                ?: search(ask.name, ask.by).songs.firstOrNull()?.let(::songThenMore)
        }

        private suspend fun anything(): Found? =
            found(attempt { api.randomSongs(100) } ?: local().songs.shuffled(), PlaySource("Shuffle", "All your music"))

        private suspend fun playlist(name: String, atLeast: Int): Found? {
            val list = attempt { api.playlists() }?.best(name, atLeast) { it.name } ?: return null
            return found(attempt { api.playlist(list.id).songs }, PlaySource("Playlist", list.name, list.id))
        }

        private suspend fun album(name: String, by: String, atLeast: Int): Found? {
            val album = search(name, by).albums.filter { by.isEmpty() || VoiceAsk.fit(it.artist, by) > 0 }.best(name, atLeast) { it.name } ?: return null
            val songs = attempt { api.album(album.id).songs } ?: local().songs.filter { it.albumId == album.id }
            return found(songs, PlaySource("Album", album.name))
        }

        private suspend fun artist(name: String, atLeast: Int): Found? {
            val artist = search(name).artists.best(name, atLeast) { it.name } ?: return null
            return found(songsBy(artist), PlaySource("Artist", artist.name))
        }

        /** Their top songs, or without those (it takes Last.fm), all their songs, mixed. */
        private suspend fun songsBy(artist: Artist): List<Song> =
            attempt { api.topSongs(artist.name, 50) }?.ifEmpty { null }
                ?: attempt { api.artist(artist.id).albums.shuffled().take(8).flatMap { api.album(it.id).songs }.shuffled() }?.ifEmpty { null }
                ?: local().songs.filter { it.artistId == artist.id || VoiceAsk.fit(it.artist, artist.name) == VoiceAsk.SAME }.shuffled()

        private suspend fun song(name: String, by: String, atLeast: Int): Found? =
            search(name, by).songs.filter { by.isEmpty() || VoiceAsk.fit(it.artist, by) > 0 }.best(name, atLeast) { it.title }?.let(::songThenMore)

        /** A song by itself, as the start of its radio, so the music goes on after it. */
        private fun songThenMore(song: Song) = Found(listOf(song), PlaySource("Radio", "${song.title} Radio"))

        private suspend fun genre(name: String): Found? {
            val genre = attempt { api.genres() }?.filter { it.songCount > 0 }?.best(name, VoiceAsk.SAME) { it.name } ?: return null
            return found(attempt { api.songsByGenre(genre.name).shuffled() }, PlaySource("Genre", genre.name))
        }

        private suspend fun station(name: String, atLeast: Int): Found? {
            val all = attempt { Stations.all(api) } ?: return null
            val station = all.best(name, atLeast) { it.name } ?: return null
            val (songs, at) = Stations.queue(station, all)
            return Found(songs, PlaySource("Radio station", station.name), at)
        }

        private suspend fun radio(name: String): Found? {
            val found = search(name)
            val artist = found.artists.best(name, VoiceAsk.STARTS) { it.name }
            val song = found.songs.best(name, VoiceAsk.STARTS) { it.title }
            val genre = if (artist == null) attempt { api.genres() }?.best(name, VoiceAsk.SAME) { it.name } else null
            val seed = when {
                artist != null -> Radio.of(artist)
                genre != null -> Radio.Seed(genre.name, genres = listOf(genre.name))
                song != null -> Radio.of(song)
                else -> return null
            }
            val more = attempt { Radio.songs(api, seed, seed.first.mapTo(HashSet()) { it.id }, log = app.plays) }.orEmpty()
            return found(seed.first + more, PlaySource("Radio", "${seed.name} Radio"))
        }

        /** A podcast's newest episode, from where you left it: one you follow, or else from the directory. */
        private suspend fun podcast(name: String): Found? = followedPodcast(name, VoiceAsk.HAS)
            ?: attempt { Podcasts.search(name) }?.best(name, VoiceAsk.HAS) { it.title }?.let { episode(it) }

        private suspend fun followedPodcast(name: String, atLeast: Int): Found? =
            app.podcasts.followed.value.map { it.show }.best(name, atLeast) { it.title }?.let { episode(it) }

        private suspend fun episode(show: com.floe.app.api.Show): Found? {
            val newest = attempt { app.podcasts.feed(show) }?.episodes?.maxByOrNull { it.published } ?: return null
            app.podcasts.remember(show)
            val song = Podcasts.song(show, newest)
            return Found(listOf(song), PlaySource("Podcast", show.title), startMs = app.podcasts.startOf(song))
        }

        // The same words are looked for as several kinds of thing: each search is asked once.
        private val searches = HashMap<String, SearchResults>()

        private suspend fun search(name: String, by: String = ""): SearchResults {
            val words = "$name $by".trim()
            searches[words]?.let { return it }
            var found = attempt { api.search(words, artists = 10, albums = 15, songs = 40) }
            // Not every server looks for a song's title and artist together.
            if (by.isNotEmpty() && found != null && found.songs.isEmpty() && found.albums.isEmpty()) {
                found = attempt { api.search(name, artists = 10, albums = 40, songs = 200) }
            }
            return (found ?: local()).also { searches[words] = it }
        }

        /** What's on the phone, for when the server can't be asked. */
        private fun local(): SearchResults {
            val songs = app.downloads.info.value.values.filter { !com.floe.app.api.Audiobooks.isSpoken(it.id) }
            return SearchResults(
                songs.mapNotNull { s -> s.artistId?.let { Artist(it, s.artist) } }.distinctBy { it.id },
                songs.mapNotNull { s -> s.albumId?.let { Album(it, s.album, s.artist, s.artistId) } }.distinctBy { it.id },
                songs,
            )
        }

        private fun found(songs: List<Song>?, source: PlaySource) = songs?.ifEmpty { null }?.let { Found(it, source) }

        private fun <T> List<T>.best(name: String, atLeast: Int, of: (T) -> String): T? =
            map { it to VoiceAsk.fit(of(it), name) }.filter { it.second >= atLeast }.maxByOrNull { it.second }?.first

        private suspend fun <T> attempt(block: suspend () -> T): T? = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
}
