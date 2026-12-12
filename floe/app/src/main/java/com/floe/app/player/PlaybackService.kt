@file:OptIn(UnstableApi::class)

package com.floe.app.player

import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.getSystemService
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.floe.app.BuildConfig
import com.floe.app.FloeApp
import com.floe.app.MainActivity
import com.floe.app.api.Subsonic
import com.floe.app.data.SavedQueue
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch

/**
 * Plays your music, in the background too, with the notification, lock screen and
 * headphone controls that come with a media session. Streams from the server through
 * the cache, tells the server what's playing, and keeps the queue for next time.
 */
/** Play log writes, one at a time and in order, off the main thread. */
private val logWriter = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val app get() = application as FloeApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val scrobbles = ScrobbleTracker { android.os.SystemClock.elapsedRealtime() }

    // The listen going on, for the play log: written as it goes, so a crash loses little.
    private var logSong: com.floe.app.api.Song? = null
    private var logStarted = 0L
    private var logSession = 0L
    /** Rows of listens still being written to, by session; only touched on [logWriter]. */
    private val logRows = HashMap<Long, Long>()

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Floe/${BuildConfig.VERSION_NAME}")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        val source = CacheDataSource.Factory()
            .setCache(app.musicCache)
            .setUpstreamDataSourceFactory(DefaultDataSource.Factory(this, http))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    source,
                    // Converted MP3 is constant bitrate, so seek by time even without an index.
                    DefaultExtractorsFactory()
                        .setConstantBitrateSeekingEnabled(true)
                        .setConstantBitrateSeekingAlwaysEnabled(true),
                ),
            )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus= */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(listener)

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_NOW_PLAYING, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, LoopingPlayer(player))
            .setSessionActivity(open)
            .setCallback(callback)
            .build()

        // Bring back what was playing last time, paused where it was.
        app.queueStore.load()?.let { restore(player, it) }
        handler.post(tick)
    }

    private fun restore(player: Player, saved: SavedQueue) {
        val items = playableItems(saved.songs.map { Items.of(it, app.settings.server.value) }) ?: return
        player.setMediaItems(items, saved.index, saved.positionMs)
        player.prepare()
    }

    /** The items with where to stream them from, or null when signed out. */
    private fun playableItems(items: List<MediaItem>): List<MediaItem>? {
        val server = app.settings.server.value ?: return null
        val metered = getSystemService<ConnectivityManager>()?.isActiveNetworkMetered ?: false
        val bitrate = if (metered) app.settings.mobileBitrate.value else app.settings.wifiBitrate.value
        return items.map { Items.playable(it, server, bitrate) }
    }

    private val callback = object : MediaSession.Callback {
        // Items from the app (and from other controllers) come without an address: add it here.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture((playableItems(mediaItems) ?: emptyList()).toMutableList())

        // "Play" on a headset or the system's media controls after Floe was closed.
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val saved = app.queueStore.load()
            val items = saved?.let { s -> playableItems(s.songs.map { Items.of(it, app.settings.server.value) }) }
            return if (saved != null && items != null) {
                Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(items, saved.index, saved.positionMs))
            } else {
                Futures.immediateFailedFuture(UnsupportedOperationException("Nothing to resume"))
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = session?.player ?: return
            if (mediaItem == null) return
            val song = Items.song(mediaItem)
            logListen(finished = true)
            logSong = song
            logStarted = System.currentTimeMillis()
            logSession++
            scrobbles.start(song.id, song.duration, logStarted, player.isPlaying)
            if (player.playWhenReady) nowPlaying(song.id)
            saveQueue()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            scrobbles.setPlaying(isPlaying)
            if (!isPlaying) { saveQueue(); logListen() }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) scrobbles.songId?.let(::nowPlaying)
        }

        override fun onPlaybackStateChanged(state: Int) {
            // An album or playlist that's played to its end goes back to its first song, paused.
            if (state == Player.STATE_ENDED) handler.post { (session?.player as? LoopingPlayer)?.takeIf { it.loops() }?.toFirst() }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) saveQueue()
        }
    }

    /** Every few seconds: submit a listen once it counts, and keep the saved position fresh. */
    private val tick = object : Runnable {
        private var n = 0
        override fun run() {
            scrobbles.due()?.let { id -> submit(id, scrobbles.startedAt) }
            if (++n % 6 == 0 && session?.player?.isPlaying == true) { saveQueue(); logListen() }
            handler.postDelayed(this, 5_000)
        }
    }

    /** Writes the listen going on to the play log (over its row, if it has one); [finished] lets the row go. */
    private fun logListen(finished: Boolean = false) {
        val song = logSong ?: return
        val session = logSession
        val listened = scrobbles.playedMs()
        if (app.settings.keepStats.value && listened >= 2_000) {
            val play = com.floe.app.data.Play(
                song.id, song.title, song.artist, song.artistId, song.album, song.albumId, song.coverArt, song.genre,
                song.duration, logStarted, listened, scrobbles.counts(),
            )
            app.scope.launch(logWriter) { runCatching { logRows[session] = app.plays.save(play, logRows[session]) } }
        }
        if (finished) app.scope.launch(logWriter) { logRows.remove(session) }
    }

    private fun nowPlaying(id: String) {
        if (!app.settings.scrobble.value) return
        val api = app.api ?: return
        scope.launch { runCatching { api.scrobble(id, submission = false) } }
    }

    private fun submit(id: String, startedAt: Long) {
        if (!app.settings.scrobble.value) return
        val api: Subsonic = app.api ?: return
        scope.launch { runCatching { api.scrobble(id, submission = true, time = startedAt) } }
    }

    private fun saveQueue(now: Boolean = false) {
        val player = session?.player ?: return
        val count = player.mediaItemCount
        if (count == 0) {
            app.queueStore.clear()
            return
        }
        val songs = (0 until count).map { Items.song(player.getMediaItemAt(it)) }
        val queue = SavedQueue(songs, player.currentMediaItemIndex.coerceIn(0, count - 1), player.currentPosition)
        if (now) app.queueStore.save(queue) else scope.launch(Dispatchers.IO) { app.queueStore.save(queue) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // Swiping Floe away from recents: keep playing if music is on, otherwise stop.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            saveQueue(now = true)
            stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        saveQueue(now = true)
        logListen(finished = true)
        logSong = null
        session?.run {
            ((player as? ForwardingPlayer)?.wrappedPlayer ?: player).removeListener(listener)
            player.release()
            release()
        }
        session = null
        scope.cancel()
        super.onDestroy()
    }

    /** Whether the queue came from an album or a playlist (liked songs too), as the app saved it. */
    private fun fromAlbumOrPlaylist(): Boolean =
        getSharedPreferences("player", MODE_PRIVATE).getString("sourceKind", null) in setOf("Album", "Playlist") ||
            getSharedPreferences("player", MODE_PRIVATE).getString("sourceName", null) == "Liked songs"

    /**
     * The player as everything outside sees it (the app, the notification, headphones): on the last
     * song of an album or playlist, with repeat off, skipping goes back to the first song, paused,
     * as it does at the end. Next stays available there so the buttons can do that.
     */
    private inner class LoopingPlayer(player: Player) : ForwardingPlayer(player) {
        private val wrapped = mutableMapOf<Player.Listener, Player.Listener>()

        fun loops(): Boolean = repeatMode == Player.REPEAT_MODE_OFF && mediaItemCount > 0 && fromAlbumOrPlaylist()
        private fun atEnd(): Boolean = loops() && !hasNextMediaItem()

        fun toFirst() {
            playWhenReady = false
            seekToDefaultPosition(currentTimeline.getFirstWindowIndex(shuffleModeEnabled).coerceAtLeast(0))
        }

        override fun getAvailableCommands(): Player.Commands {
            val commands = super.getAvailableCommands()
            return if (atEnd()) commands.buildUpon().addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM).build() else commands
        }

        override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

        override fun seekToNext() { if (atEnd()) toFirst() else super.seekToNext() }
        override fun seekToNextMediaItem() { if (atEnd()) toFirst() else super.seekToNextMediaItem() }

        // Pass on our commands, not the inner player's, whenever they change.
        override fun addListener(listener: Player.Listener) {
            val ours = object : Player.Listener by listener {
                override fun onAvailableCommandsChanged(availableCommands: Player.Commands) =
                    listener.onAvailableCommandsChanged(this@LoopingPlayer.availableCommands)
            }
            wrapped[listener] = ours
            super.addListener(ours)
        }

        override fun removeListener(listener: Player.Listener) {
            super.removeListener(wrapped.remove(listener) ?: listener)
        }
    }
}
