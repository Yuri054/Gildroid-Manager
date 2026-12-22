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
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.SettableFuture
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Plays your music, in the background too, with the notification, lock screen and
 * headphone controls that come with a media session. Streams from the server through
 * the cache, tells the server what's playing, and keeps the queue for next time.
 */
/**
 * The player as other apps see it (cars, Android Auto, the notification): the playing song is
 * numbered by its place in the queue, "3 of 12", rather than by its album's track number, which
 * car players show as its place.
 */
private class NumberedPlayer(player: Player) : androidx.media3.common.ForwardingPlayer(player) {
    override fun getMediaMetadata(): androidx.media3.common.MediaMetadata {
        val count = mediaItemCount
        val base = super.getMediaMetadata()
        if (count == 0) return base
        return base.buildUpon()
            .setTrackNumber(currentMediaItemIndex.coerceIn(0, count - 1) + 1)
            .setTotalTrackCount(count)
            .build()
    }
}

/** Play log writes, one at a time and in order, off the main thread. */
private val logWriter = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()

class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private val library by lazy { AutoLibrary(app) }
    private var mixer: Mixer? = null
    private val app get() = application as FloeApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val scrobbles = ScrobbleTracker { android.os.SystemClock.elapsedRealtime() }

    // The listen going on, for the play log: written as it goes, so a crash loses little.
    private var logSong: com.floe.app.api.Song? = null
    private var logStarted = 0L
    private var logSession = 0L
    /** The last search from Android Auto and what it found, for its pages. */
    private var searched: Pair<String, List<MediaItem>>? = null
    /** Rows of listens still being written to, by session; only touched on [logWriter]. */
    private val logRows = HashMap<Long, Long>()

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Floe/${BuildConfig.VERSION_NAME}")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        // Monochrome's streams, like its web player's, are asked for with its browser User-Agent
        // (the web page sends no Referer).
        val mediaHttp = androidx.media3.datasource.ResolvingDataSource.Factory(http) { spec ->
            if (com.floe.app.api.Monochrome.isStreamUrl(spec.uri.toString())) {
                spec.withRequestHeaders(mapOf("User-Agent" to com.floe.app.api.Monochrome.BROWSER_UA))
            } else spec
        }
        val source = CacheDataSource.Factory()
            .setCache(app.musicCache)
            .setUpstreamDataSourceFactory(
                DefaultDataSource.Factory(this, MonochromeApiSource.Factory(mediaHttp) { app.say(it) }),
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // Downloaded songs first, read only: they're kept by Downloads, not as they play.
        val downloaded = CacheDataSource.Factory()
            .setCache(app.downloads.cache)
            .setCacheWriteDataSinkFactory(null)
            .setUpstreamDataSourceFactory(source)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val mediaSources = DefaultMediaSourceFactory(
            downloaded,
            // Converted MP3 is constant bitrate, so seek by time even without an index.
            DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .setConstantBitrateSeekingAlwaysEnabled(true),
        )
        // Internet radio goes round the cache: it's live, and never ends.
        val live = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http))
        val sources = object : androidx.media3.exoplayer.source.MediaSource.Factory by mediaSources {
            override fun createMediaSource(mediaItem: MediaItem) =
                if (com.floe.app.api.Stations.isStation(mediaItem.mediaId)) live.createMediaSource(mediaItem) else mediaSources.createMediaSource(mediaItem)
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(sources)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus= */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(listener)
        // Volume levelling and crossfade.
        val mixer = Mixer(
            this, player, sources, app.settings,
            albumPlaying = { getSharedPreferences("player", MODE_PRIVATE).getString("sourceKind", null) == "Album" },
            stopsAtEnd = { app.player.sleep.value?.endOfSong == true },
        )
        this.mixer = mixer
        app.talkOver = mixer::talkOver
        scope.launch { app.settings.loudness.collect { mixer.relevel() } }
        scope.launch { app.settings.crossfade.collect { mixer.schedule() } }
        // The equalizer, on the player's sound.
        Eq.attach(player.audioSessionId, app.settings)

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_NOW_PLAYING, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaLibrarySession.Builder(this, NumberedPlayer(player), callback)
            .setSessionActivity(open)
            .build()

        // Bring back what was playing last time, paused where it was.
        scope.launch { app.queueStore.load()?.let { restore(player, it) } }
        handler.post(tick)
    }

    private suspend fun restore(player: Player, saved: SavedQueue) {
        val items = playableItems(saved.songs.map { Items.of(it, app.settings.server.value) }) ?: return
        player.setMediaItems(items, saved.index, saved.positionMs)
        player.prepare()
    }

    /**
     * The items with where to stream them from, or null when signed out. Monochrome songs
     * are resolved to their current audio URL first (that needs its playback session), a few
     * at a time so a long queue doesn't ask for all of them at once.
     */
    private suspend fun playableItems(items: List<MediaItem>): List<MediaItem>? {
        val server = app.settings.server.value ?: return null
        val metered = getSystemService<ConnectivityManager>()?.isActiveNetworkMetered ?: false
        val bitrate = if (metered) app.settings.mobileBitrate.value else app.settings.wifiBitrate.value
        // A downloaded song plays at the quality it was kept at, from the phone.
        return coroutineScope {
            val gate = Semaphore(4)
            items.map { item ->
                async {
                    gate.withPermit {
                        val downloaded = app.downloads.bitrateOf(item.mediaId)
                        val quality = downloaded ?: bitrate
                        // A Monochrome song a server ranked above Monochrome has (Settings >
                        // Servers) plays from that server, unless it's downloaded from Monochrome.
                        val copy = if (downloaded == null && com.floe.app.api.Monochrome.isTrack(item.mediaId)) serverCopy(item) else null
                        if (copy != null) {
                            Items.playable(item, server, quality, server.streamUrl(copy.id, quality)).buildUpon()
                                .setCustomCacheKey("${copy.id}@$quality")
                                .build()
                        } else if (com.floe.app.api.Monochrome.isTrack(item.mediaId)) {
                            // A song downloaded to the phone has every byte under its own cache
                            // key already, so it can start without asking Monochrome for a URL.
                            // With Monochrome's API the link is asked for as the song opens
                            // (MonochromeApiSource): its links don't last long enough to wait in a queue.
                            val url = if (downloaded != null || com.floe.app.api.Monochrome.useApi()) {
                                com.floe.app.api.Monochrome.unresolvedStreamUrl(item.mediaId, if (downloaded != null) 0 else quality)
                            } else {
                                com.floe.app.api.Monochrome.resolveStream(item.mediaId, quality)
                            }
                            if (url == null) {
                                app.say(com.floe.app.api.Monochrome.cantStart("song"))
                                throw java.io.IOException("Monochrome couldn't resolve a stream")
                            }
                            Items.playable(item, server, quality, url)
                        } else {
                            Items.playable(item, server, quality)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * The same song as the Monochrome song [item] on one of your servers ranked above Monochrome
     * in Settings > Servers, the highest first; null when none has it. Found with one search for
     * its title, given a few seconds at most so playback isn't held up.
     */
    private suspend fun serverCopy(item: MediaItem): com.floe.app.api.Song? {
        val settings = app.settings
        val ranks = settings.serverRanks.value
        if (ranks.firstOrNull() == com.floe.app.data.MONOCHROME_RANK) return null
        val api = app.api ?: return null
        val song = Items.song(item)
        return kotlinx.coroutines.withTimeoutOrNull(4_000) {
            val found = runCatching { api.search(song.title, artists = 0, albums = 0, songs = 20).songs }.getOrNull().orEmpty()
                .filter { settings.aboveMonochrome(com.floe.app.api.ServerLinks.keyOf(it.id)) }
            com.floe.app.api.Monochrome.ServerLibrary(songs = found).copiesOf(song)
                .minByOrNull { settings.rankOf(com.floe.app.api.ServerLinks.keyOf(it.id)) }
        }
    }

    /** Runs [block] on the service's scope, as the future Media3 asks for. */
    private fun <T> future(block: suspend () -> T): ListenableFuture<T> {
        val result = SettableFuture.create<T>()
        scope.launch {
            try { result.set(block()) } catch (e: Throwable) { result.setException(e) }
        }
        return result
    }

    /** The page Android Auto asked for, out of all of [items]. */
    private fun pageOf(items: List<MediaItem>, page: Int, pageSize: Int): ImmutableList<MediaItem> =
        ImmutableList.copyOf(if (pageSize in 1 until Int.MAX_VALUE) items.drop(page * pageSize).take(pageSize) else items)

    /** Keeps where the queue came from, as the app does, so an album played to its end goes back to its start. */
    private fun saveSource(source: Pair<String, String>?) {
        getSharedPreferences("player", MODE_PRIVATE).edit().apply {
            if (source == null) remove("sourceKind").remove("sourceName")
            else putString("sourceKind", source.first).putString("sourceName", source.second)
        }.apply()
    }

    private val callback = object : MediaLibrarySession.Callback {
        // Android Auto and other apps browsing your music: see AutoLibrary.
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(library.root(), LibraryParams.Builder().setExtras(library.rootExtras()).build()))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
            val items = runCatching { library.children(parentId) }.getOrDefault(emptyList())
            LibraryResult.ofItemList(pageOf(items, page, pageSize), params)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = future {
            val items = runCatching { library.searchItems(query) }.getOrDefault(emptyList())
            searched = query to items
            session.notifySearchResultChanged(browser, query, items.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
            val items = searched?.takeIf { it.first == query }?.second
                ?: runCatching { library.searchItems(query) }.getOrDefault(emptyList())
            LibraryResult.ofItemList(pageOf(items, page, pageSize), params)
        }

        // A song picked in Android Auto plays its whole album or playlist from there; a spoken
        // "Play ... on Floe" plays what's found. Anything else (the app's own queue) as usual.
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val first = mediaItems.singleOrNull()
            val pick = first?.let { library.parsePick(it.mediaId) }
            val query = first?.requestMetadata?.searchQuery
            if (pick == null && query == null) return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            return future {
                val songs = runCatching { if (pick != null) library.songsOf(pick.list) else library.search(query.orEmpty()) }.getOrDefault(emptyList())
                val index = if (pick != null) songs.indexOfFirst { it.id == pick.songId }.coerceAtLeast(0) else 0
                saveSource(if (pick != null) library.sourceOf(pick.list) else null)
                val items = playableItems(songs.map { Items.of(it, app.settings.server.value) }) ?: emptyList()
                MediaSession.MediaItemsWithStartPosition(items, if (items.isEmpty()) 0 else index, C.TIME_UNSET)
            }
        }

        // Items from the app (and from other controllers) come without an address: add it here.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            future { (playableItems(mediaItems) ?: emptyList()).toMutableList() }

        // "Play" on a headset or the system's media controls after Floe was closed.
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = future {
            val saved = app.queueStore.load() ?: throw UnsupportedOperationException("Nothing to resume")
            val items = playableItems(saved.songs.map { Items.of(it, app.settings.server.value) })
                ?: throw UnsupportedOperationException("Nothing to resume")
            MediaSession.MediaItemsWithStartPosition(items, saved.index, saved.positionMs)
        }
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = session?.player ?: return
            if (mediaItem == null) return
            val song = Items.song(mediaItem)
            // Audiobooks play at their chosen speed; music always at normal speed.
            val speed = if (com.floe.app.api.Audiobooks.isSpoken(song.id) && !com.floe.app.api.Stations.isStation(song.id)) app.settings.bookSpeed.value else 1f
            if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
            // A song skipped just after passing the mark is still sent, before the next starts.
            scrobbles.due()?.let { id -> submit(id, scrobbles.startedAt) }
            logListen(finished = true)
            logSong = song
            logStarted = System.currentTimeMillis()
            logSession++
            scrobbles.start(song.id, song.duration, logStarted, player.isPlaying)
            if (player.playWhenReady) nowPlaying(song.id)
            saveQueue()
            updateWidget()
            app.dj.onSong(song.id)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateWidget()
            scrobbles.setPlaying(isPlaying)
            if (isPlaying) app.handOver.playedHere()
            if (!isPlaying) { saveQueue(share = true); logListen() }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) scrobbles.songId?.let(::nowPlaying) else app.dj.hush()
        }

        // An internet radio station saying what's on: shown as its artist.
        override fun onMetadata(metadata: androidx.media3.common.Metadata) {
            val player = session?.player ?: return
            val item = player.currentMediaItem?.takeIf { com.floe.app.api.Stations.isStation(it.mediaId) } ?: return
            val on = (0 until metadata.length()).firstNotNullOfOrNull { (metadata.get(it) as? androidx.media3.extractor.metadata.icy.IcyInfo)?.title }
                ?.trim()?.ifEmpty { null } ?: return
            if (item.mediaMetadata.artist?.toString() == on) return
            player.replaceMediaItem(
                player.currentMediaItemIndex,
                item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtist(on).build()).build(),
            )
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            Eq.attach(audioSessionId, app.settings)
        }

        override fun onPlaybackStateChanged(state: Int) {
            // An album or playlist that's played to its end goes back to its first song, paused.
            if (state == Player.STATE_ENDED) handler.post { session?.player?.takeIf { it.playbackState == Player.STATE_ENDED }?.let(::backToFirst) }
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
            if (++n % 6 == 0 && session?.player?.isPlaying == true) { saveQueue(share = true); logListen() }
            handler.postDelayed(this, 5_000)
        }
    }

    /** Writes the listen going on to the play log (over its row, if it has one); [finished] lets the row go. */
    /** Whether the queue came from a playlist you've left out of your taste. */
    private fun fromUntastedPlaylist(): Boolean {
        val p = getSharedPreferences("player", MODE_PRIVATE)
        if (p.getString("sourceKind", null) != "Playlist") return false
        val id = p.getString("sourceId", null) ?: return false
        return id in app.playlistPrefs.untasted.value
    }

    /** Who chose the song [id]: autoplay or Smart Shuffle, a radio or mix, or you ([com.floe.app.data.Play.context]). */
    private fun contextOf(id: String): String {
        val s = app.player.state.value
        return when {
            id in s.autoplay || id in s.smartIds -> "autoplay"
            getSharedPreferences("player", MODE_PRIVATE).getString("sourceKind", null) in setOf("Radio", "DJ") -> "radio"
            else -> "yours"
        }
    }

    private fun logListen(finished: Boolean = false) {
        val song = logSong ?: return
        // Audiobooks stay out of your listening stats.
        if (com.floe.app.api.Audiobooks.isSpoken(song.id)) return
        val session = logSession
        val listened = scrobbles.playedMs()
        if (app.settings.keepStats.value && listened >= 2_000 && !fromUntastedPlaylist()) {
            val play = com.floe.app.data.Play(
                song.id, song.title, song.artist, song.artistId, song.album, song.albumId, song.coverArt, song.tagGenre,
                song.duration, logStarted, listened, scrobbles.counts(),
                context = contextOf(song.id),
            )
            app.scope.launch(logWriter) { runCatching { logRows[session] = app.plays.save(play, logRows[session]) } }
        }
        if (finished) app.scope.launch(logWriter) { logRows.remove(session) }
    }

    private fun nowPlaying(id: String) {
        if (!app.settings.scrobble.value || com.floe.app.api.Audiobooks.isSpoken(id)) return
        // Monochrome's songs aren't on the server, so it has nothing to scrobble.
        if (com.floe.app.api.Monochrome.isId(id)) return
        val api = app.api ?: return
        scope.launch { runCatching { api.scrobble(id, submission = false) } }
    }

    private fun submit(id: String, startedAt: Long) {
        if (!app.settings.scrobble.value || com.floe.app.api.Audiobooks.isSpoken(id)) return
        if (com.floe.app.api.Monochrome.isId(id)) return
        val api: Subsonic = app.api ?: return
        scope.launch { runCatching { api.scrobble(id, submission = true, time = startedAt) } }
    }

    /** Keeps the queue for next time; with [share], on the server too, for your other devices ([com.floe.app.data.HandOver]). */
    private fun saveQueue(now: Boolean = false, share: Boolean = false) {
        val player = session?.player ?: return
        val count = player.mediaItemCount
        if (count == 0) {
            app.queueStore.clear()
            return
        }
        val songs = (0 until count).map { Items.song(player.getMediaItemAt(it)) }
        // In an audiobook, where you are in it, so it carries on there next time.
        songs.getOrNull(player.currentMediaItemIndex)?.let { now ->
            if (com.floe.app.api.Audiobooks.isBook(now.id)) {
                val last = !player.hasNextMediaItem()
                val ended = last && player.playbackState == Player.STATE_ENDED
                app.books.note(now, if (ended) 0 else player.currentPosition, ended)
            }
            // In a podcast's episode, likewise; one played to its end counts as heard.
            if (com.floe.app.api.Podcasts.isEpisode(now.id)) {
                val ended = player.playbackState == Player.STATE_ENDED
                val length = player.duration.takeIf { it > 0 } ?: (now.duration * 1000L)
                app.podcasts.note(now, if (ended) length else player.currentPosition, length)
            }
        }
        val queue = SavedQueue(songs, player.currentMediaItemIndex.coerceIn(0, count - 1), player.currentPosition)
        if (share) app.handOver.save(queue)
        if (now) app.queueStore.save(queue) else scope.launch(Dispatchers.IO) { app.queueStore.save(queue) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    // Swiping Floe away from recents: keep playing if music is on, otherwise stop.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            saveQueue(now = true)
            stopSelf()
        }
    }

    /** The home screen widget: what's on, and whether it's playing. */
    private fun updateWidget(stopping: Boolean = false) {
        val player = session?.player ?: return
        val item = player.currentMediaItem
        val m = item?.mediaMetadata
        com.floe.app.widget.WidgetState.save(
            app,
            com.floe.app.widget.WidgetState.Now(
                m?.title?.toString(), m?.artist?.toString(), m?.artworkUri?.toString(),
                playing = !stopping && player.isPlaying,
            ),
        )
    }

    override fun onDestroy() {
        updateWidget(stopping = true)
        handler.removeCallbacks(tick)
        saveQueue(now = true)
        logListen(finished = true)
        logSong = null
        app.talkOver = null
        app.dj.hush()
        mixer?.release()
        mixer = null
        session?.run {
            player.removeListener(listener)
            player.release()
            release()
        }
        session = null
        Eq.release()
        scope.cancel()
        super.onDestroy()
    }

    /** Whether the queue came from an album or a playlist (liked songs too), as the app saved it. */
    private fun fromAlbumOrPlaylist(): Boolean =
        getSharedPreferences("player", MODE_PRIVATE).getString("sourceKind", null) in setOf("Album", "Playlist") ||
            getSharedPreferences("player", MODE_PRIVATE).getString("sourceName", null) == "Liked songs"

    /** Back to the first song of an album or playlist that has played to its end, paused. */
    private fun backToFirst(player: Player) {
        if (player.repeatMode != Player.REPEAT_MODE_OFF || player.mediaItemCount == 0 || !fromAlbumOrPlaylist()) return
        player.playWhenReady = false
        player.seekToDefaultPosition(player.currentTimeline.getFirstWindowIndex(player.shuffleModeEnabled).coerceAtLeast(0))
    }
}
