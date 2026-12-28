package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.Artist
import com.floe.app.api.ArtworkSources
import com.floe.app.api.FromPhoneOnly
import com.floe.app.api.GlobalCounts
import com.floe.app.api.LyricsSources
import com.floe.app.api.Monochrome
import com.floe.app.api.ServerLinks
import com.floe.app.api.Song
import com.floe.app.data.PopularSongs.quietly
import com.floe.app.ui.screens.monochromeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * An artist page's Popular, Fans also like and About. Popular shows at once as it was last time,
 * then is looked up again; nothing waits for anything it doesn't need ([PopularSongs.find]).
 * With Monochrome on, its songs of theirs join the server's.
 */
class ArtistPopular(app: FloeApp) {
    private val app = app
    // Named as the server's answers are, so it's cleared, measured and left out of backups with them.
    private val store = PopularStore(app.filesDir.resolve("responses-popular"))
    /** When each was last looked up in full, so going back and forth doesn't keep asking. */
    private val lookedUp = HashMap<String, Long>()
    private val finding = Mutex()

    private fun key(id: String): String {
        val s = app.settings
        return listOf(s.server.value?.url, s.server.value?.user, s.globalCounts.value, s.monochrome.value, id).joinToString("|")
    }

    /** What's in memory for the artist [id], for the page's first frame. */
    fun now(id: String): ArtistExtras? = store.now(key(id))

    /** What was shown last time, from the phone. */
    suspend fun saved(id: String): ArtistExtras? {
        val k = key(id)
        store.now(k)?.let { return it }
        val hidden = app.library.hidden.value.keys
        val (popular, _) = withContext(Dispatchers.IO) { store.read(k) } ?: return null
        return ArtistExtras(popular.songs.filter { it.albumId !in hidden }, counts = popular.counts).also { store.keep(k, it) }
    }

    fun forget() { lookedUp.clear(); store.forget() }

    /** Monochrome's page of the artist called [name]; asked for once however many parts of a page want it at a time. */
    suspend fun onMonochrome(name: String): Pair<Artist, Monochrome.ArtistResult>? = finding.withLock {
        quietly { Monochrome.findArtist(name)?.let { it to Monochrome.artist(it.id) } }
    }

    /** Looks it all up, telling [show] each time there's more. Call it on the main thread. */
    suspend fun load(artist: Artist, show: (ArtistExtras) -> Unit) {
        val id = artist.id
        val k = key(id)
        if (System.currentTimeMillis() - (lookedUp[k] ?: 0L) < AGAIN_MS && store.now(k) != null) return
        var at = store.now(k) ?: ArtistExtras()
        val update = { next: ArtistExtras -> at = next; store.keep(k, next); show(next) }
        val settled = if (Monochrome.isArtist(id)) loadMonochrome(artist, { at }, update) else loadServer(artist, k, { at }, update)
        if (settled) lookedUp[k] = System.currentTimeMillis()
    }

    private suspend fun loadMonochrome(artist: Artist, at: () -> ArtistExtras, change: (ArtistExtras) -> Unit): Boolean = coroutineScope {
        val page = quietly { Monochrome.artist(artist.id) } ?: return@coroutineScope false
        if (at().info == null) change(at().copy(info = monochromeInfo(artist.name, bio = page.bio)))
        val found = monochromePopular(artist, page) { songs -> if (at().popular.isEmpty()) change(at().copy(popular = songs)) }
        if (found.songs.isNotEmpty() && (found.counts != null || at().counts == null)) change(at().copy(popular = found.songs, counts = found.counts))
        // After the songs: it asks Monochrome about a dozen artists, which can make it say to wait.
        change(at().copy(similar = similar(artist)))
        true
    }

    private suspend fun loadServer(artist: Artist, k: String, at: () -> ArtistExtras, update: (ArtistExtras) -> Unit): Boolean {
        val api = app.api ?: return false
        val id = artist.id
        val monochrome = app.settings.monochrome.value
        var liked: Set<String>? = null
        fun change(next: ArtistExtras) {
            // The server's top songs may come without your likes on them. Monochrome's are kept elsewhere.
            val likes = liked
            update(
                if (likes == null) next
                else next.copy(popular = next.popular.map { s -> if (Monochrome.isId(s.id) || s.starred == (s.id in likes)) s else s.copy(starred = s.id in likes) }),
            )
        }
        var settled = false
        coroutineScope {
            // Nothing from last time: the server's own list, if the phone kept it.
            if (at().popular.isEmpty()) launch {
                val kept = quietly { withContext(FromPhoneOnly) { api.topSongs(artist.name, PopularSongs.SHOWN) } }
                if (!kept.isNullOrEmpty() && at().popular.isEmpty()) change(at().copy(popular = kept))
            }
            // Monochrome's songs of theirs, at the same time as the server's.
            val page = async { if (monochrome) onMonochrome(artist.name) else null }
            val theirs = async {
                page.await()?.let { (them, result) ->
                    monochromePopular(them, result) { songs -> if (at().popular.isEmpty()) change(at().copy(popular = songs)) }
                }
            }
            launch {
                if (at().info == null) quietly { withContext(FromPhoneOnly) { api.artistInfo(id, 12) } }?.let { change(at().copy(info = it, similar = it.similar)) }
                val about = quietly { api.artistInfo(id, 12) }
                if (about != null) change(at().copy(info = about, similar = about.similar.ifEmpty { at().similar }))
                // What the server doesn't say, from Monochrome, once the songs are in.
                if (about == null || about.similar.isEmpty()) page.await()?.let { (them, result) ->
                    if (at().info == null) change(at().copy(info = monochromeInfo(artist.name, bio = result.bio)))
                    theirs.await()
                    val alike = similar(them.copy(name = artist.name))
                    if (alike.isNotEmpty()) change(at().copy(similar = alike))
                }
            }
            launch {
                liked = quietly { api.starred().songs.mapTo(HashSet()) { it.id } }
                if (liked != null && at().popular.isNotEmpty()) change(at())
            }
            suspend fun settle(found: Popular) {
                settled = true
                val had = at()
                // The play counts, the server or Monochrome couldn't be asked: last time's list is the better one.
                val worse = had.popular.isNotEmpty() && (
                    found.songs.isEmpty() || (found.counts?.songs.isNullOrEmpty() && !had.counts?.songs.isNullOrEmpty()) ||
                        (monochrome && page.await() == null && had.popular.any { Monochrome.isId(it.id) })
                    )
                if (worse) return
                change(had.copy(popular = found.songs, counts = found.counts))
                if (found.songs.isNotEmpty()) withContext(Dispatchers.IO) { store.write(k, found) }
            }
            PopularSongs.find(
                weigh = app.settings.globalCounts.value,
                top = { quietly { api.topSongs(artist.name, PopularSongs.SHOWN) } },
                all = {
                    quietly { api.searchSongs(artist.name, 500) }
                        ?.filter { it.artistId == id || it.artist.equals(artist.name, ignoreCase = true) }
                },
                counts = { songs -> quietly { app.globalCounts.of(id, artist.name, songs, artist.musicBrainzId) } },
            ) { found, final ->
                if (at().popular.isEmpty() && found.songs.isNotEmpty()) change(at().copy(popular = found.songs, counts = found.counts))
                if (final) settle(theirs.await()?.let { joined(id, found, it) } ?: found)
            }
            // The server answered nothing at all: Monochrome's stand alone.
            if (!settled) theirs.await()?.let { settle(it) }
        }
        return settled
    }

    /**
     * The server's [own] Popular and Monochrome's [theirs] as one: each song once, from whichever
     * source comes first in Settings > Servers, ranked by plays around the world where they're known.
     */
    private fun joined(id: String, own: Popular, theirs: Popular): Popular {
        val serverFirst = app.settings.aboveMonochrome(ServerLinks.keyOf(id))
        val pool = (if (serverFirst) own.songs + theirs.songs else theirs.songs + own.songs).distinctBy(PopularSongs::key)
        // Plays by song title, from both lookups.
        val plays = HashMap<String, Long>()
        for (p in listOf(own, theirs)) p.songs.forEach { s ->
            p.counts?.songs?.get(s.id)?.let { n -> plays[PopularSongs.key(s)] = maxOf(plays[PopularSongs.key(s)] ?: 0L, n) }
        }
        val ranked = (pool.filter { PopularSongs.key(it) in plays }.sortedByDescending { plays[PopularSongs.key(it)] } +
            pool.filter { PopularSongs.key(it) !in plays }).take(PopularSongs.SHOWN)
        val base = own.counts?.takeIf { (it.listeners ?: 0L) > 0L } ?: theirs.counts ?: own.counts
        // Under the ids of the songs shown, whichever source they're from.
        return Popular(ranked, base?.copy(songs = ranked.mapNotNull { s -> plays[PopularSongs.key(s)]?.let { s.id to it } }.toMap()))
    }

    /**
     * A Monochrome artist's Popular, made as a server artist's is. Monochrome lists only a few top
     * songs, often from compilations or remasters ("Peace Sells - 2004 Remaster" on a hits album),
     * with no album name, so: its top songs and a search for the artist are pooled; each song is
     * kept once, in its own album's version where there is one (else the original, unremastered,
     * earliest); album names and covers are filled in from their releases; and with online play
     * counts on, they're ranked by how often they're played around the world, which also gives
     * the artist's listeners. [first] gets its top songs as they are, to show meanwhile. It takes
     * up to a dozen requests, so what came of it is good for a day.
     */
    private suspend fun monochromePopular(artist: Artist, page: Monochrome.ArtistResult, first: (List<Song>) -> Unit): Popular = coroutineScope {
        val id = artist.id
        val name = artist.name
        val k = key(id)
        withContext(Dispatchers.IO) { store.read(k) }?.let { (kept, at) ->
            if (System.currentTimeMillis() - at in 0..DAY_MS) return@coroutineScope kept
        }
        val byId = page.detail.albums.associateBy { it.id }
        // Their own albums, singles and EPs: not compilations.
        val own = page.detail.albums.filterNot(Album::compilation).map { it.id }.toSet()
        fun filled(s: Song): Song {
            val a = s.albumId?.let(byId::get) ?: return s
            return s.copy(album = s.album.ifBlank { a.name }, year = s.year ?: a.year)
        }
        val top = page.topSongs.map(::filled)
        if (top.isNotEmpty()) first(top.take(PopularSongs.SHOWN))
        val searched = quietly { Monochrome.artistSongs(id, name) }
        val firstPool = top + searched.orEmpty().map(::filled)
        // A top song found only on a compilation or as a remaster: look for its album version.
        val wanting = firstPool.distinctBy(PopularSongs::key).take(PopularSongs.SHOWN).filter { s ->
            firstPool.none { PopularSongs.key(it) == PopularSongs.key(s) && it.albumId in own && !remastered(it) }
        }
        val more = wanting.map { s ->
            async { quietly { Monochrome.artistSongs(id, name, "$name ${LyricsSources.bareTitle(s.title)}") }.orEmpty() }
        }.awaitAll().flatten().map(::filled)
        val all = firstPool + more
        val order = all.map(PopularSongs::key).distinct()
        val pool = all.groupBy(PopularSongs::key).values.map { same ->
            same.withIndex().minWith(
                compareBy<IndexedValue<Song>>(
                    { if (it.value.albumId in own) 0 else 1 },
                    { if (remastered(it.value)) 1 else 0 },
                    { it.value.year ?: 9999 },
                    { it.index },
                ),
            ).value
        }.sortedBy { order.indexOf(PopularSongs.key(it)) }
        val counts: GlobalCounts? = quietly { app.globalCounts.of(id, name, pool, null) }
        // No plays: Deezer's idea of the popular ones, then as Monochrome has them.
        val liking = counts?.order.orEmpty()
        val found = Popular(PopularSongs.rank(pool, pool.sortedByDescending { liking[it.id] ?: -1L }, counts), counts)
        // Not kept when something couldn't be asked, so it's put right next time.
        if (found.songs.isNotEmpty() && searched != null && (counts != null || !app.settings.globalCounts.value)) {
            withContext(Dispatchers.IO) { store.write(k, found) }
        }
        found
    }

    /**
     * Fans also like, for a Monochrome artist: Deezer's related artists found on Monochrome
     * ([Monochrome.similar]), each swapped for your server's artist of that name when you have
     * them, so their page is your own.
     */
    private suspend fun similar(artist: Artist): List<Artist> = coroutineScope {
        val found = quietly { Monochrome.similar(artist.id, artist.name) }.orEmpty()
        val api = app.api ?: return@coroutineScope found
        found.map { a ->
            async {
                val want = ArtworkSources.plainName(a.name)
                quietly { api.search(a.name, artists = 3, albums = 0, songs = 0).artists }
                    ?.firstOrNull { ArtworkSources.plainName(it.name) == want } ?: a
            }
        }.awaitAll().distinctBy { it.id }
    }

    /** Whether [s] is a remastered or otherwise later version ("Peace Sells - 2004 Remaster"). */
    private fun remastered(s: Song): Boolean = LyricsSources.bareTitle(s.title) != s.title

    private companion object {
        const val AGAIN_MS = 10 * 60 * 1000L
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
