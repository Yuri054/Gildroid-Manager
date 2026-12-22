package com.floe.app.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.floe.app.api.Server
import com.floe.app.api.Song

/** Songs as the player's media items, and back. */
object Items {
    private const val ARTIST_ID = "floe.artistId"
    private const val ALBUM_ID = "floe.albumId"
    private const val COVER = "floe.coverArt"
    private const val DURATION = "floe.duration"
    private const val TRACK = "floe.track"
    private const val YEAR = "floe.year"
    private const val STARRED = "floe.starred"
    private const val GENRE = "floe.genre"
    private const val TAG_GENRE = "floe.tagGenre"
    private const val TRACK_GAIN = "floe.trackGain"
    private const val ALBUM_GAIN = "floe.albumGain"

    /** A picture you've picked for a coverArt id, in place of the server's (set by the app). */
    @Volatile var artwork: (String) -> String? = { null }

    /**
     * Where covers are handed out as content:// addresses ([ArtworkProvider]), set by the app.
     * Android Auto only shows covers from such addresses.
     */
    @Volatile var artworkAuthority: String? = null

    /** What the app hands the player: the song, without where to stream it from (the service adds that). */
    fun of(song: Song, server: Server?): MediaItem {
        val extras = Bundle().apply {
            song.artistId?.let { putString(ARTIST_ID, it) }
            song.albumId?.let { putString(ALBUM_ID, it) }
            song.coverArt?.let { putString(COVER, it) }
            putInt(DURATION, song.duration)
            song.track?.let { putInt(TRACK, it) }
            song.year?.let { putInt(YEAR, it) }
            putBoolean(STARRED, song.starred)
            // Carried through so listens keep their genre for stats and Rewind.
            song.genre?.let { putString(GENRE, it) }
            song.tagGenre?.let { putString(TAG_GENRE, it) }
            song.replayGain?.track?.let { putFloat(TRACK_GAIN, it) }
            song.replayGain?.album?.let { putFloat(ALBUM_GAIN, it) }
        }
        val meta = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setAlbumArtist(song.artist)
            // No album track number here: in a playlist it isn't the song's place, and car
            // players show (and sort by) it. The player numbers songs by their place instead.
            .setReleaseYear(song.year)
            .setDurationMs(song.duration * 1000L)
            .setArtworkUri(song.coverArt?.let { artworkUri(it, server) })
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(extras)
            .build()
        return MediaItem.Builder().setMediaId(song.id).setMediaMetadata(meta).build()
    }

    /** A cover's address for the player: from [ArtworkProvider] when it's there, else the web. */
    fun artworkUri(coverArt: String, server: Server?): Uri? {
        // An audiobook's or Monochrome's cover is an address of its own.
        if (coverArt.startsWith("https://")) return Uri.parse(coverArt)
        // A picture chosen in Floe comes first, for every kind of cover.
        artwork(coverArt)?.let { return Uri.parse(it) }
        // A Monochrome id with no picture is only a key for a chosen one; never a server's.
        if (com.floe.app.api.Monochrome.isId(coverArt)) return null
        artworkAuthority?.let { return Uri.Builder().scheme("content").authority(it).appendPath("cover").appendPath(coverArt).build() }
        return server?.let { Uri.parse(it.coverUrl(coverArt, 600)) }
    }

    fun song(item: MediaItem): Song {
        val m = item.mediaMetadata
        val x = m.extras
        return Song(
            id = item.mediaId,
            title = m.title?.toString().orEmpty(),
            artist = m.artist?.toString().orEmpty(),
            artistId = x?.getString(ARTIST_ID),
            album = m.albumTitle?.toString().orEmpty(),
            albumId = x?.getString(ALBUM_ID),
            coverArt = x?.getString(COVER),
            duration = x?.getInt(DURATION)?.takeIf { it > 0 } ?: ((m.durationMs ?: 0L) / 1000).toInt(),
            track = x?.getInt(TRACK)?.takeIf { it != 0 },
            year = x?.getInt(YEAR)?.takeIf { it != 0 },
            starred = x?.getBoolean(STARRED) ?: false,
            genre = x?.getString(GENRE),
            tagGenre = x?.getString(TAG_GENRE),
            replayGain = x?.let { b ->
                fun gain(key: String) = if (b.containsKey(key)) b.getFloat(key) else null
                val track = gain(TRACK_GAIN)
                val album = gain(ALBUM_GAIN)
                if (track == null && album == null) null else com.floe.app.api.ReplayGain(track, album)
            },
        )
    }

    /**
     * The item the player can play: streamed from [server] at [bitrate] kbps (0 for the
     * original file). It's cached under the song and quality, not the address, so a song
     * played once plays again from the phone, even offline.
     */
    fun playable(item: MediaItem, server: Server, bitrate: Int, monochromeUrl: String? = null): MediaItem {
        val song = song(item)
        // A Monochrome song streams from the URL its API resolved for it, not the server,
        // and is kept as it comes.
        if (com.floe.app.api.Monochrome.isTrack(song.id)) {
            val url = monochromeUrl ?: error("Monochrome didn't resolve a stream for this song")
            return of(song, server).buildUpon()
                .setUri(url)
                .setCustomCacheKey("${song.id}@0")
                .build()
        }
        // An audiobook's chapter streams from the Internet Archive, as it is, cached as a
        // download keeps it so a downloaded chapter plays from the phone.
        if (com.floe.app.api.Audiobooks.isBook(song.id)) {
            return of(song, server).buildUpon()
                .setUri(com.floe.app.api.Audiobooks.streamUrl(song.id))
                .setCustomCacheKey("${song.id}@0")
                .build()
        }
        // An internet radio station plays live, and is never kept.
        if (com.floe.app.api.Stations.isStation(song.id)) {
            return of(song, server).buildUpon().setUri(com.floe.app.api.Stations.streamUrl(song.id)).build()
        }
        // A podcast's episode streams from its own address, kept as a download keeps it.
        if (com.floe.app.api.Podcasts.isEpisode(song.id)) {
            return of(song, server).buildUpon()
                .setUri(com.floe.app.api.Podcasts.streamUrl(song.id))
                .setCustomCacheKey("${song.id}@0")
                .build()
        }
        return of(song, server).buildUpon()
            .setUri(server.streamUrl(song.id, bitrate))
            .setCustomCacheKey("${song.id}@$bitrate")
            .build()
    }
}
