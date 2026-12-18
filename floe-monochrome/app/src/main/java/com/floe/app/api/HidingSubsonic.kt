package com.floe.app.api

import kotlinx.coroutines.async
import org.json.JSONObject

/**
 * [inner] with the albums you've hidden, and their songs, left out of every list: Home, search,
 * artists, genres, likes, stats, mixes and the rest. Opening a hidden album itself (from Your
 * Library's Hidden filter) still works, and so do playlists, whose places can't shift.
 */
class HidingSubsonic(val inner: Subsonic, private val hidden: () -> Set<String>) : Subsonic(inner.server, null) {
    private fun List<Album>.shown(): List<Album> = hidden().let { h -> if (h.isEmpty()) this else filter { it.id !in h } }
    private fun List<Song>.kept(): List<Song> = hidden().let { h -> if (h.isEmpty()) this else filter { it.albumId == null || it.albumId !in h } }

    override suspend fun call(method: String, vararg params: Pair<String, Any?>): JSONObject = inner.call(method, *params)
    override suspend fun call(method: String, params: List<Pair<String, Any?>>): JSONObject = inner.call(method, params)
    override suspend fun ping() = inner.ping()

    // With Floe's genres on, browsing by genre goes by them (the server only knows the tags'):
    // the albums Floe has looked at by its genres, and any it hasn't yet by their tags'.
    override suspend fun albumList(type: AlbumList, size: Int, offset: Int, genre: String?): List<Album> {
        // Albums liked on the phone (Monochrome's, and those on a server that keeps no likes)
        // come first in the liked list, then the servers' own.
        if (type == AlbumList.STARRED) {
            val local = inner.localLikes?.likedAlbums().orEmpty().shown()
            if (local.isEmpty()) return inner.albumList(type, size, offset, genre).shown()
            if (offset >= local.size) return inner.albumList(type, size, offset - local.size, genre).shown()
            val server = inner.albumList(type, size, 0, genre).shown()
            return (local.drop(offset) + server).take(size)
        }
        if (type != AlbumList.BY_GENRE || genre == null || !FloeGenres.active) return inner.albumList(type, size, offset, genre).shown()
        val mine = FloeGenres.albums(genre)
        val others = if (offset + size <= mine.size) emptyList()
            else runCatching { inner.albumList(type, 500, 0, genre) }.getOrDefault(emptyList()).filter { !FloeGenres.has(it.id) }
        return (mine + others).shown().drop(offset).take(size)
    }

    override suspend fun genres(): List<Genre> = withoutHidden(allGenres())

    /** Each hidden album's genres, as tagged and as Floe set them, by album id. */
    private val hiddenGenres = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    /**
     * [genres] less those only hidden albums have, so a hidden sound pack's "Free Sample Pack"
     * doesn't get a card in Search. Only the genres a hidden album has are looked at again: each
     * stays if browsing it still finds an album that isn't hidden.
     */
    private suspend fun withoutHidden(genres: List<Genre>): List<Genre> {
        val h = hidden()
        if (h.isEmpty()) return genres
        val touched = HashSet<String>()
        for (id in h) {
            val names = hiddenGenres[id] ?: runCatching {
                val detail = inner.album(id)
                val found = (listOf(detail.album.genre, detail.album.tagGenre) + detail.songs.flatMap { listOf(it.genre, it.tagGenre) })
                    .toMutableList()
                // Every genre the server lists, not just the first: OpenSubsonic servers such as
                // Navidrome give an album and its songs a "genres" list when they're tagged with several.
                runCatching {
                    val o = inner.call("getAlbum", "id" to id).getJSONObject("album")
                    fun JSONObject.genreNames() = optJSONArray("genres")?.let { a ->
                        (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name") }
                    }.orEmpty()
                    found += o.genreNames()
                    o.optJSONArray("song")?.let { songs -> for (i in 0 until songs.length()) songs.optJSONObject(i)?.let { found += it.genreNames() } }
                }
                found.mapNotNull { it?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }.toSet()
            }.getOrNull()?.also { hiddenGenres[id] = it } ?: continue
            touched += names
        }
        if (touched.isEmpty()) return genres
        val gone = kotlinx.coroutines.coroutineScope {
            genres.filter { it.name.trim().lowercase() in touched }.map { g ->
                async { g.name.takeIf { runCatching { albumList(AlbumList.BY_GENRE, h.size + 1, 0, g.name).isEmpty() }.getOrDefault(false) } }
            }.mapNotNull { it.await() }.toSet()
        }
        return if (gone.isEmpty()) genres else genres.filter { it.name !in gone }
    }

    private suspend fun allGenres(): List<Genre> {
        if (!FloeGenres.active) return inner.genres()
        val mine = FloeGenres.genres()
        val names = mine.mapTo(HashSet()) { it.name.trim().lowercase() }
        // A genre only albums Floe hasn't looked at yet have stays, as the server counts it.
        val left = runCatching { inner.genres() }.getOrDefault(emptyList()).filter { it.name.trim().lowercase() !in names }
            .filter { g -> FloeGenres.all().none { it.tag?.trim()?.equals(g.name.trim(), ignoreCase = true) == true } }
        return mine + left
    }

    override suspend fun songsByGenre(genre: String, count: Int): List<Song> {
        if (!FloeGenres.active) return inner.songsByGenre(genre, count).kept()
        val albums = FloeGenres.albums(genre).shown()
        val out = ArrayList<Song>()
        for (chunk in albums.chunked(6)) {
            if (out.size >= count) break
            out += kotlinx.coroutines.coroutineScope {
                chunk.map { a -> async { runCatching { inner.album(a.id).songs }.getOrDefault(emptyList()) } }.flatMap { it.await() }
            }
        }
        if (out.size < count) {
            out += runCatching { inner.songsByGenre(genre, count) }.getOrDefault(emptyList()).filter { it.albumId == null || !FloeGenres.has(it.albumId) }
        }
        return out.kept().take(count)
    }
    override suspend fun topSongs(artistName: String, count: Int) = inner.topSongs(artistName, count).kept()
    override suspend fun similarSongs(id: String, count: Int) = inner.similarSongs(id, count).kept()
    override suspend fun similarSongs2(id: String, count: Int) = inner.similarSongs2(id, count).kept()
    override suspend fun artistInfo(id: String, count: Int) = inner.artistInfo(id, count)
    override suspend fun similarArtists(id: String, count: Int) = inner.similarArtists(id, count)
    override suspend fun artists() = inner.artists()
    override suspend fun artist(id: String) = inner.artist(id).let { ArtistDetail(it.artist, it.albums.shown()) }
    override suspend fun album(id: String) = inner.album(id)
    override suspend fun song(id: String) = inner.song(id)
    override fun know(songs: List<Song>) = inner.know(songs)
    override suspend fun playlists() = inner.playlists()
    override suspend fun playlist(id: String) = inner.playlist(id)
    override suspend fun search(query: String, artists: Int, albums: Int, songs: Int) =
        inner.search(query, artists, albums, songs).let { SearchResults(it.artists, it.albums.shown(), it.songs.kept()) }
    override suspend fun starred() = inner.starred().let { Starred(it.artists, it.albums.shown(), it.songs.kept()) }
    override suspend fun searchSongs(query: String, count: Int, offset: Int) = inner.searchSongs(query, count, offset).kept()
    override suspend fun randomSongs(size: Int) = inner.randomSongs(size).kept()
    override suspend fun createShare(id: String, description: String?, publicAddress: String?) = inner.createShare(id, description, publicAddress)
    override suspend fun setStarred(id: String, kind: StarKind, starred: Boolean) = inner.setStarred(id, kind, starred)
    override suspend fun scrobble(id: String, submission: Boolean, time: Long?) = inner.scrobble(id, submission, time)
    override suspend fun createPlaylist(name: String, songIds: List<String>) = inner.createPlaylist(name, songIds)
    override suspend fun replacePlaylist(playlistId: String, songIds: List<String>) = inner.replacePlaylist(playlistId, songIds)
    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) = inner.addToPlaylist(playlistId, songIds)
    override suspend fun removeFromPlaylist(playlistId: String, indexes: List<Int>) = inner.removeFromPlaylist(playlistId, indexes)
    override suspend fun updatePlaylistDetails(playlistId: String, name: String, comment: String, public: Boolean?) =
        inner.updatePlaylistDetails(playlistId, name, comment, public)
    override suspend fun deletePlaylist(id: String) = inner.deletePlaylist(id)
}
