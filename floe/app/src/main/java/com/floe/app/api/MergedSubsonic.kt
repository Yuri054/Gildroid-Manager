package com.floe.app.api

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import java.text.Normalizer

/**
 * Your music from more than one server, as one library. [ranked] is every server in the order
 * you put them, each with its key ("" for the first one you signed in to). Lists are asked of
 * every server at once and put together; music on more than one server is shown once, from the
 * highest-ranked server that has it. Anything about one thing (an album, a playlist, a star, a
 * play) goes to the server it came from. A server that can't be reached is left out, unless
 * none can be: then its problem is shown as before.
 */
class MergedSubsonic(
    home: Subsonic,
    private val ranked: List<Pair<String, Subsonic>>,
    /** The other servers whose playlists are shown; the one you signed in to always is. */
    private val playlistKeys: Set<String> = emptySet(),
) : Subsonic(home.server, null) {
    private val byKey = ranked.toMap()

    private fun api(id: String): Pair<String, Subsonic> {
        val key = ServerLinks.keyOf(id)
        return key to (byKey[key] ?: byKey.getValue(""))
    }

    private fun t(key: String, id: String) = ServerLinks.tag(key, id)

    // ---- Tagging what a server gives, so its ids lead back to it ----

    private fun Song.tag(k: String) = if (k.isEmpty()) this else copy(
        id = t(k, id), artistId = artistId?.let { t(k, it) }, albumId = albumId?.let { t(k, it) }, coverArt = coverArt?.let { t(k, it) },
    )
    private fun Album.tag(k: String) = if (k.isEmpty()) this else copy(
        id = t(k, id), artistId = artistId?.let { t(k, it) }, coverArt = coverArt?.let { t(k, it) },
    )
    private fun Artist.tag(k: String) = if (k.isEmpty()) this else copy(id = t(k, id), coverArt = coverArt?.let { t(k, it) })
    private fun Playlist.tag(k: String) = if (k.isEmpty()) this else copy(id = t(k, id), coverArt = coverArt?.let { t(k, it) })

    // ---- Asking every server ----

    /** [block] on every server at once; what came back, in rank order. Throws only if every server failed. */
    private suspend fun <T> each(
        among: List<Pair<String, Subsonic>> = ranked,
        block: suspend (String, Subsonic) -> T,
    ): List<Pair<String, T>> = coroutineScope {
        val results = among.map { (k, a) -> async { k to runCatching { block(k, a) } } }.awaitAll()
        val ok = results.mapNotNull { (k, r) -> r.getOrNull()?.let { k to it } }
        if (ok.isEmpty()) results.firstOrNull()?.second?.exceptionOrNull()?.let { throw it }
        ok
    }

    // ---- Calls straight to the API (lyrics): to the server of the id they name ----

    override suspend fun call(method: String, params: List<Pair<String, Any?>>): JSONObject {
        val id = params.firstOrNull { it.first == "id" }?.second as? String
        if (id != null) {
            val (_, a) = api(id)
            return a.call(method, params.map { if (it.first == "id") it.first to ServerLinks.raw(id) else it })
        }
        return byKey.getValue("").call(method, params)
    }

    override suspend fun ping() = byKey.getValue("").ping()

    // ---- Lists, from every server ----

    // ---- Paging: each server keeps its own place ----

    /**
     * Where each server got to, by list and by how far into the merged list that was. A merged
     * page holds fewer than the servers sent (the same music shows once), so the next page's
     * offset can't be passed on as it is: each server goes on from where it stopped.
     */
    private class Cursor(val offsets: Map<String, Int>, val seen: Set<String>)
    private val cursors = HashMap<String, Cursor>()

    /**
     * One page of a merged list: [fetch] on every server from its own place, then [merge], leaving
     * out what an earlier page of the same list already had (by [key]). If that leaves less than
     * [size] while a server still has more, the next pages are fetched too, so a short page still
     * means the end.
     */
    private suspend fun <T> paged(
        list: String,
        offset: Int,
        size: Int,
        key: (T) -> String,
        fetch: suspend (String, Subsonic, Int) -> List<T>,
        merge: (List<List<T>>) -> List<T>,
    ): List<T> {
        val from = if (offset == 0) null else synchronized(cursors) { cursors["$list|$offset"] }
        val offsets = HashMap(from?.offsets.orEmpty())
        val seen = HashSet(from?.seen.orEmpty())
        val page = ArrayList<T>()
        while (true) {
            val got = each { k, a ->
                val at = offsets[k] ?: offset
                at to fetch(k, a, at)
            }
            merge(got.map { it.second.second }).forEach { if (seen.add(key(it))) page += it }
            got.forEach { (k, r) -> offsets[k] = r.first + r.second.size }
            if (page.size >= size || got.none { it.second.second.size >= size }) break
        }
        synchronized(cursors) {
            if (offset == 0) cursors.keys.removeAll { it.startsWith("$list|") }
            cursors["$list|${offset + page.size}"] = Cursor(offsets, seen)
        }
        return page
    }

    override suspend fun albumList(type: AlbumList, size: Int, offset: Int, genre: String?): List<Album> {
        val sorted = type in setOf(AlbumList.BY_NAME, AlbumList.BY_ARTIST, AlbumList.NEWEST, AlbumList.STARRED)
        val merge = { lists: List<List<Album>> -> Dedup.albums(lists).let { if (sorted) it else Dedup.interleave(lists, it) } }
        val albums = if (type == AlbumList.RANDOM) {
            // Random lists never run out, so there's no place to keep.
            merge(each { k, a -> a.albumList(type, size, offset, genre).map { it.tag(k) } }.map { it.second })
        } else {
            paged("albums|$type|$genre", offset, size, Dedup::albumKey, { k, a, at -> a.albumList(type, size, at, genre).map { it.tag(k) } }, merge)
        }
        return when (type) {
            AlbumList.BY_NAME -> albums.sortedBy { Dedup.sortName(it.name) }
            AlbumList.BY_ARTIST -> albums.sortedWith(compareBy({ Dedup.sortName(it.artist) }, { Dedup.sortName(it.name) }))
            AlbumList.NEWEST -> albums.sortedByDescending { it.created }
            AlbumList.STARRED -> albums.sortedByDescending { it.starredAt }
            else -> albums
        }
    }

    override suspend fun genres(): List<Genre> =
        each { _, a -> a.genres() }.flatMap { it.second }
            .groupBy { it.name.trim().lowercase() }
            .map { (_, same) -> Genre(same.first().name, same.sumOf { it.songCount }, same.sumOf { it.albumCount }) }

    override suspend fun songsByGenre(genre: String, count: Int): List<Song> {
        val lists = each { k, a -> a.songsByGenre(genre, count).map { it.tag(k) } }.map { it.second }
        return Dedup.interleave(lists, Dedup.songs(lists))
    }

    override suspend fun topSongs(artistName: String, count: Int): List<Song> =
        Dedup.songs(each { k, a -> a.topSongs(artistName, count).map { it.tag(k) } }.map { it.second }).take(count)

    override suspend fun artists(): List<Artist> =
        Dedup.artists(each { k, a -> a.artists().map { it.tag(k) } }.map { it.second }).sortedBy { Dedup.sortName(it.name) }

    override suspend fun playlists(): List<Playlist> =
        each(ranked.filter { (k, _) -> k.isEmpty() || k in playlistKeys }) { k, a -> a.playlists().map { it.tag(k) } }.flatMap { it.second }

    override suspend fun playlistsOn(key: String): List<Playlist> =
        (byKey[key] ?: byKey.getValue("")).playlists().map { it.tag(key) }

    override suspend fun search(query: String, artists: Int, albums: Int, songs: Int): SearchResults {
        val found = each { k, a ->
            val r = a.search(query, artists, albums, songs)
            SearchResults(r.artists.map { it.tag(k) }, r.albums.map { it.tag(k) }, r.songs.map { it.tag(k) })
        }.map { it.second }
        val songLists = found.map { it.songs }
        return SearchResults(
            Dedup.artists(found.map { it.artists }),
            Dedup.albums(found.map { it.albums }),
            Dedup.interleave(songLists, Dedup.songs(songLists)),
        )
    }

    override suspend fun starred(): Starred {
        val all = each { k, a ->
            val s = a.starred()
            Starred(s.artists.map { it.tag(k) }, s.albums.map { it.tag(k) }, s.songs.map { it.tag(k) })
        }.map { it.second }
        val merged = Starred(Dedup.artists(all.map { it.artists }), Dedup.albums(all.map { it.albums }), Dedup.songs(all.map { it.songs }))
        // With the songs liked on the phone, for servers that keep no likes.
        return localLikes?.applyTo(merged) ?: merged
    }

    override suspend fun searchSongs(query: String, count: Int, offset: Int): List<Song> =
        paged("songs|$query", offset, count, Dedup::songKey, { k, a, at -> a.searchSongs(query, count, at).map { it.tag(k) } }) { lists ->
            Dedup.interleave(lists, Dedup.songs(lists))
        }

    override suspend fun randomSongs(size: Int): List<Song> =
        Dedup.songs(each { k, a -> a.randomSongs(size).map { it.tag(k) } }.map { it.second }).shuffled().take(size)

    // ---- One thing: from the server it came from ----

    override suspend fun artistInfo(id: String, count: Int): ArtistInfo {
        val (k, a) = api(id)
        val info = a.artistInfo(ServerLinks.raw(id), count)
        return ArtistInfo(info.biography, info.lastFmUrl, info.musicBrainzId, info.similar.map { it.tag(k) })
    }

    override suspend fun similarArtists(id: String, count: Int): List<Artist> {
        val (k, a) = api(id)
        return a.similarArtists(ServerLinks.raw(id), count).map { it.tag(k) }
    }

    /** An artist, with their albums from every server that has them (each album once). */
    override suspend fun artist(id: String): ArtistDetail {
        val (k, a) = api(id)
        val detail = a.artist(ServerLinks.raw(id))
        val artist = detail.artist.tag(k)
        val name = Dedup.norm(artist.name)
        val elsewhere = coroutineScope {
            ranked.filter { it.first != k }.map { (ok, oa) ->
                async {
                    runCatching {
                        val match = oa.search(artist.name, artists = 5, albums = 0, songs = 0).artists.firstOrNull { Dedup.norm(it.name) == name }
                        match?.let { m -> ok to oa.artist(m.id).albums.map { it.tag(ok) } }
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }
        if (elsewhere.isEmpty()) return ArtistDetail(artist, detail.albums.map { it.tag(k) })
        // In rank order, so the highest-ranked server's copy of an album is the one kept.
        val lists = ranked.mapNotNull { (rk, _) -> if (rk == k) detail.albums.map { it.tag(k) } else elsewhere.firstOrNull { it.first == rk }?.second }
        val albums = Dedup.albums(lists)
        return ArtistDetail(artist.copy(albumCount = albums.size), albums)
    }

    override suspend fun album(id: String): AlbumDetail {
        val (k, a) = api(id)
        val d = a.album(ServerLinks.raw(id))
        return AlbumDetail(d.album.tag(k), d.songs.map { it.tag(k) })
    }

    override suspend fun playlist(id: String): PlaylistDetail {
        val (k, a) = api(id)
        val d = a.playlist(ServerLinks.raw(id))
        return PlaylistDetail(d.playlist.tag(k), d.songs.map { it.tag(k) })
    }

    override suspend fun setStarred(id: String, kind: StarKind, starred: Boolean) {
        api(id).second.setStarred(ServerLinks.raw(id), kind, starred)
    }

    override suspend fun scrobble(id: String, submission: Boolean, time: Long?) {
        api(id).second.scrobble(ServerLinks.raw(id), submission, time)
    }

    // ---- Playlists: kept on one server, so they hold that server's songs ----

    /** The songs among [songIds] on server [key], as it knows them. */
    private fun on(key: String, songIds: List<String>) = songIds.filter { ServerLinks.keyOf(it) == key }.map(ServerLinks::raw)

    /** Made on the server of its first song, with that server's songs. */
    override suspend fun createPlaylist(name: String, songIds: List<String>): String? {
        val key = songIds.firstOrNull()?.let(ServerLinks::keyOf) ?: ""
        val a = byKey[key] ?: byKey.getValue("")
        return a.createPlaylist(name, on(key, songIds))?.let { t(key, it) }.also { onPlaylistsChanged?.invoke() }
    }

    override suspend fun replacePlaylist(playlistId: String, songIds: List<String>) {
        val (k, a) = api(playlistId)
        a.replacePlaylist(ServerLinks.raw(playlistId), on(k, songIds))
        onPlaylistsChanged?.invoke()
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        val (k, a) = api(playlistId)
        val here = on(k, songIds)
        if (here.isNotEmpty()) {
            a.addToPlaylist(ServerLinks.raw(playlistId), here)
            onPlaylistsChanged?.invoke()
        }
        // Said, rather than quietly leaving them out.
        if (here.size < songIds.size) {
            throw java.io.IOException(
                if (songIds.size == 1) "That song is on another server, and a playlist only holds songs from its own."
                else "${songIds.size - here.size} of the songs are on another server, and a playlist only holds songs from its own.",
            )
        }
    }

    override suspend fun removeFromPlaylist(playlistId: String, indexes: List<Int>) {
        api(playlistId).second.removeFromPlaylist(ServerLinks.raw(playlistId), indexes)
        onPlaylistsChanged?.invoke()
    }

    override suspend fun updatePlaylistDetails(playlistId: String, name: String, comment: String, public: Boolean?) {
        api(playlistId).second.updatePlaylistDetails(ServerLinks.raw(playlistId), name, comment, public)
    }

    override suspend fun deletePlaylist(id: String) {
        api(id).second.deletePlaylist(ServerLinks.raw(id))
        onPlaylistsChanged?.invoke()
    }
}

/**
 * Telling the same music apart across servers: by name (ignoring case, accents, punctuation and
 * spacing), with the artist for albums, and the artist and album for songs. Lists come in rank
 * order, so the first copy found, from the highest-ranked server, is the one kept.
 */
object Dedup {
    fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), "")

    /** For sorting by name as servers do: without a leading "The". */
    fun sortName(s: String): String = s.trim().lowercase().removePrefix("the ")

    fun songKey(s: Song) = norm(s.title) + "|" + norm(s.artist) + "|" + norm(s.album)
    fun albumKey(a: Album) = norm(a.name) + "|" + norm(a.artist)
    fun artistKey(a: Artist) = norm(a.name)

    fun songs(lists: List<List<Song>>): List<Song> = firstWins(lists, ::songKey)
    fun albums(lists: List<List<Album>>): List<Album> = firstWins(lists, ::albumKey)
    fun artists(lists: List<List<Artist>>): List<Artist> = firstWins(lists, ::artistKey)

    /** Every list's items in turn, keeping the first copy of each (the lists in rank order). */
    fun <T> firstWins(lists: List<List<T>>, key: (T) -> String): List<T> {
        val seen = HashSet<String>()
        return lists.flatten().filter { seen.add(key(it)) }
    }

    /**
     * [kept] (from [firstWins]) in the servers' own orders, taking from each in turn: for lists
     * with no shared order to sort by, such as most played or random.
     */
    fun <T> interleave(lists: List<List<T>>, kept: List<T>): List<T> {
        val keep = kept.toHashSet()
        val out = ArrayList<T>(kept.size)
        val added = HashSet<T>()
        val longest = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) for (list in lists) {
            val item = list.getOrNull(i) ?: continue
            if (item in keep && added.add(item)) out += item
        }
        return out
    }
}
