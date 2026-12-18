@file:OptIn(UnstableApi::class)

package com.floe.app.player

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.AlbumList
import com.floe.app.api.Playlist
import com.floe.app.api.Song

/**
 * What Android Auto (and other apps that browse music) see of your library: four tabs (Recent,
 * Albums, Liked and Playlists), the albums and playlists in them, and their songs. A song is
 * listed as "list|songId", so playing it plays the whole album or playlist from there.
 */
class AutoLibrary(private val app: FloeApp) {
    companion object {
        const val ROOT = "root"
        private const val RECENT = "recent"
        private const val ALBUMS = "albums"
        private const val LIKED = "liked"
        private const val PLAYLISTS = "playlists"
        private const val ALBUM = "album/"
        private const val PLAYLIST = "playlist/"
        private const val SEARCH = "search/"
        private const val SEP = "|"
    }

    /** A song picked from a list: the list it's in, and the song. */
    data class Pick(val list: String, val songId: String)

    fun parsePick(mediaId: String): Pick? {
        val at = mediaId.lastIndexOf(SEP)
        if (at <= 0) return null
        return Pick(mediaId.substring(0, at), mediaId.substring(at + 1))
    }

    fun root(): MediaItem = folder(ROOT, "Floe")

    /** Sent with the root: albums as a grid and songs as a list, as Auto suggests, and search. */
    fun rootExtras(): Bundle = Bundle().apply {
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
        putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
    }

    /** What's in [parentId]; empty when there's nothing (or no server). */
    suspend fun children(parentId: String): List<MediaItem> {
        val api = app.api ?: return emptyList()
        return when {
            parentId == ROOT -> listOf(
                folder(RECENT, "Recent"),
                folder(ALBUMS, "Albums"),
                folder(LIKED, "Liked"),
                folder(PLAYLISTS, "Playlists"),
            )
            parentId == RECENT -> api.albumList(AlbumList.RECENT, 40).filter { it.id !in app.library.hidden.value }.map(::album)
            parentId == ALBUMS -> api.albumList(AlbumList.NEWEST, 100).filter { it.id !in app.library.hidden.value }.map(::album)
            parentId == PLAYLISTS -> api.playlists().map(::playlist)
            parentId == LIKED -> songItems(LIKED, api.starred().songs)
            parentId.startsWith(ALBUM) -> songItems(parentId, songsOf(parentId))
            parentId.startsWith(PLAYLIST) -> songItems(parentId, songsOf(parentId))
            else -> emptyList()
        }
    }

    /** The songs of a list ([ALBUM] or [PLAYLIST] id, or [LIKED]). */
    suspend fun songsOf(list: String): List<Song> {
        val api = app.api ?: return emptyList()
        return when {
            list == LIKED -> api.starred().songs
            list.startsWith(ALBUM) -> api.album(list.removePrefix(ALBUM)).songs
            list.startsWith(PLAYLIST) -> api.playlist(list.removePrefix(PLAYLIST)).songs
            list.startsWith(SEARCH) -> search(list.removePrefix(SEARCH))
            else -> emptyList()
        }
    }

    /** Where a list's songs came from, as the app keeps it ("Album", name), for the player. */
    suspend fun sourceOf(list: String): Pair<String, String>? {
        val api = app.api ?: return null
        return runCatching {
            when {
                list == LIKED -> "Playlist" to "Liked songs"
                list.startsWith(ALBUM) -> "Album" to api.album(list.removePrefix(ALBUM)).album.name
                list.startsWith(PLAYLIST) -> "Playlist" to api.playlist(list.removePrefix(PLAYLIST)).playlist.name
                else -> null
            }
        }.getOrNull()
    }

    /** Songs for a spoken or typed search; an empty one ("play Floe") shuffles your music. */
    suspend fun search(query: String): List<Song> {
        val api = app.api ?: return emptyList()
        if (query.isBlank()) return api.randomSongs(100)
        val found = api.search(query, artists = 1, albums = 1, songs = 50)
        // "Play <album>" or "Play <artist>": the best album or artist match first, then songs.
        val album = found.albums.firstOrNull()?.takeIf { it.name.equals(query, ignoreCase = true) }
        if (album != null) return api.album(album.id).songs
        val artist = found.artists.firstOrNull()?.takeIf { it.name.equals(query, ignoreCase = true) }
        if (artist != null) return api.topSongs(artist.name, 50).ifEmpty { found.songs }
        return found.songs
    }

    /** The songs found for [query], each playing the rest of what was found after it. */
    suspend fun searchItems(query: String): List<MediaItem> = songItems(SEARCH + query, search(query))

    fun songItems(list: String, songs: List<Song>): List<MediaItem> = songs.mapIndexed { i, song ->
        val item = Items.of(song, app.settings.server.value)
        item.buildUpon()
            .setMediaId(list + SEP + song.id)
            // Numbered by their place in the list, so a car shows them in this order.
            .setMediaMetadata(item.mediaMetadata.buildUpon().setTrackNumber(i + 1).setTotalTrackCount(songs.size).build())
            .build()
    }

    private fun album(a: Album): MediaItem = folder(
        ALBUM + a.id, a.name, subtitle = a.artist,
        artwork = a.coverArt, type = MediaMetadata.MEDIA_TYPE_ALBUM,
    )

    private fun playlist(p: Playlist): MediaItem = folder(
        PLAYLIST + p.id, p.name, subtitle = if (p.songCount == 1) "1 song" else "${p.songCount} songs",
        artwork = p.coverArt, type = MediaMetadata.MEDIA_TYPE_PLAYLIST,
    )

    private fun folder(
        id: String,
        title: String,
        subtitle: String? = null,
        artwork: String? = null,
        type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
    ): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setArtist(subtitle)
                .setArtworkUri(artwork?.let { Items.artworkUri(it, app.settings.server.value) })
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(type)
                .build(),
        )
        .build()
}
