package com.floe.app.api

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

    override suspend fun albumList(type: AlbumList, size: Int, offset: Int, genre: String?) = inner.albumList(type, size, offset, genre).shown()
    override suspend fun genres() = inner.genres()
    override suspend fun songsByGenre(genre: String, count: Int) = inner.songsByGenre(genre, count).kept()
    override suspend fun topSongs(artistName: String, count: Int) = inner.topSongs(artistName, count).kept()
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
