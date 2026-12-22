package com.floe.app.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.floe.app.api.Server
import com.floe.app.api.Song
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerState(
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val error: String? = null,
    /** What the queue was started from, for "Playing from" (null when not known). */
    val source: PlaySource? = null,
    /** The queue's places in the order they play, which shuffle changes. */
    val order: List<Int> = emptyList(),
    /** Smart Shuffle: shuffle, with songs like these mixed in ([smartIds]). */
    val smart: Boolean = false,
    val smartIds: Set<String> = emptySet(),
    /** Songs autoplay added once the album or playlist ran out. */
    val autoplay: Set<String> = emptySet(),
) {
    val current: Song? get() = queue.getOrNull(index)
}

/** Where the music came from: [kind] like "Album" or "Playlist", and its [name]. */
data class PlaySource(val kind: String, val name: String, val id: String? = null)

/** When the sleep timer stops the music: at a time ([atMs], wall clock), or at the end of the song. */
data class SleepTimer(val atMs: Long?, val endOfSong: Boolean)

/** The app's handle on the player in [PlaybackService], and what it's doing. */
class PlayerConnection(
    private val context: Context,
    private val scope: CoroutineScope,
    private val server: () -> Server?,
) {
    // Where the queue came from outlives the app: the music can keep playing after Android closes it.
    private val saved = context.getSharedPreferences("player", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(PlayerState(source = savedSource()))
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var connecting: ListenableFuture<MediaController>? = null
    private val waiting = mutableListOf<(MediaController) -> Unit>()

    fun connect() {
        if (controller != null || connecting != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        connecting = future
        future.addListener({
            connecting = null
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            // Nothing queued any more: whatever it came from no longer applies (unless music's about to play).
            if (c.mediaItemCount == 0 && waiting.isEmpty() && _state.value.source != null) setSource(null)
            refresh(c, queueChanged = true)
            val todo = waiting.toList()
            waiting.clear()
            todo.forEach { it(c) }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withPlayer(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null && c.isConnected) block(c) else {
            if (c != null && !c.isConnected) { controller = null }
            waiting += block
            connect()
        }
    }

    private fun items(songs: List<Song>): List<MediaItem> = songs.map { Items.of(it, server()) }

    private fun savedSource(): PlaySource? {
        val kind = saved.getString("sourceKind", null) ?: return null
        return PlaySource(kind, saved.getString("sourceName", null) ?: return null, saved.getString("sourceId", null))
    }

    /** Remembers [source] as where the queue came from, in memory and across restarts. */
    private fun setSource(source: PlaySource?) {
        _state.update { it.copy(source = source) }
        saved.edit().apply {
            if (source == null) remove("sourceKind").remove("sourceName").remove("sourceId")
            else putString("sourceKind", source.kind).putString("sourceName", source.name).putString("sourceId", source.id)
        }.apply()
    }

    /**
     * Plays [songs] from [start] (or from a random one, shuffled), [startMs] into it; with
     * [playWhenReady] false, it's left paused there.
     */
    fun play(
        songs: List<Song>, start: Int = 0, shuffle: Boolean = false, source: PlaySource? = null,
        startMs: Long = 0, playWhenReady: Boolean = true,
    ) {
        if (songs.isEmpty()) return
        // Monochrome's songs (from listens brought in from Floe Monochrome) play as the server's
        // copies; ones it hasn't got are left out, and a tapped one plays in Floe Monochrome.
        val app = context.applicationContext as? com.floe.app.FloeApp
        if (app != null && songs.any { com.floe.app.data.OnlyOnMonochrome.isMonochrome(it.id) }) {
            scope.launch {
                val wanted = start.coerceIn(0, songs.lastIndex)
                val (mine, at) = com.floe.app.data.OnlyOnMonochrome.playable(app, songs, if (shuffle) -1 else wanted)
                when {
                    !shuffle && at < 0 -> com.floe.app.data.OnlyOnMonochrome.playThere(app, songs[wanted])
                    mine.isEmpty() -> app.say("Those songs are only on Monochrome. Floe Monochrome can play them")
                    else -> play(mine, at.coerceAtLeast(0), shuffle, source, if (at >= 0) startMs else 0, playWhenReady)
                }
            }
            return
        }
        // Offline, only what's downloaded can play: the rest is left out of the queue.
        val downloads = (context.applicationContext as? com.floe.app.FloeApp)?.downloads
        var queue = songs
        var at = start.coerceIn(0, songs.lastIndex)
        var from = startMs
        if (com.floe.app.api.Reach.offline.value && downloads != null) {
            val starting = songs[at].id
            queue = songs.filter { downloads.bitrateOf(it.id) != null }
            if (queue.isEmpty()) return
            at = queue.indexOfFirst { it.id == starting }.let { if (it < 0) { from = 0; 0 } else it }
        }
        setSource(source)
        (context.applicationContext as? com.floe.app.FloeApp)?.recents?.note(source, queue[at])
        _state.update { it.copy(smart = false, smartIds = emptySet(), autoplay = emptySet()) }
        triedFor = null
        withPlayer { c ->
            c.shuffleModeEnabled = shuffle
            val first = if (shuffle) queue.indices.random() else at
            c.setMediaItems(items(queue), first, from.coerceAtLeast(0))
            c.prepare()
            if (playWhenReady) c.play() else c.pause()
        }
    }

    fun playNext(songs: List<Song>) = withPlayer { c ->
        if (c.mediaItemCount == 0) {
            setSource(null)
            c.setMediaItems(items(songs)); c.prepare(); c.play()
        } else {
            c.addMediaItems(c.currentMediaItemIndex + 1, items(songs))
        }
    }

    fun addToQueue(songs: List<Song>) = withPlayer { c ->
        val wasEmpty = c.mediaItemCount == 0
        if (wasEmpty) setSource(null)
        c.addMediaItems(items(songs))
        if (wasEmpty) { c.prepare(); c.play() }
    }

    /** Plays on from where it was; with nothing queued, [orElse]. */
    fun resume(orElse: () -> Unit) = withPlayer { c ->
        if (c.mediaItemCount == 0) return@withPlayer orElse()
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition(0)
        c.play()
    }

    /** Whether the app itself is watching the player, and so keeps a radio going (see [autoplay]). */
    val connected: Boolean get() = controller?.isConnected == true

    /** The queue is being replaced from outside the app, by a car or by voice, with [source]'s music. */
    fun replacedBy(source: PlaySource?) {
        setSource(source)
        _state.update { it.copy(smart = false, smartIds = emptySet(), autoplay = emptySet()) }
        triedFor = null
    }

    fun toggle() = withPlayer { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition(0)
            c.play()
        }
    }

    fun next() = withPlayer { c ->
        // On the last song of an album or playlist, with repeat off, back to its first song, paused.
        val loops = _state.value.source?.let { it.kind == "Album" || it.kind == "Playlist" || it.name == "Liked songs" } == true
        if (loops && !c.hasNextMediaItem() && c.repeatMode == Player.REPEAT_MODE_OFF && c.mediaItemCount > 0) {
            c.pause()
            c.seekToDefaultPosition(c.currentTimeline.getFirstWindowIndex(c.shuffleModeEnabled).coerceAtLeast(0))
        } else c.seekToNext()
    }
    fun previous() = withPlayer { it.seekToPrevious() }
    fun seekTo(ms: Long) = withPlayer { c ->
        if (c.isCurrentMediaItemSeekable) c.seekTo(ms)
        else (context.applicationContext as? com.floe.app.FloeApp)?.say("Can't skip through this song: the server didn't say how long its stream is")
    }
    /** Goes to the song at [index]; with [play] false, it stays paused if it was. */
    fun skipTo(index: Int, play: Boolean = true) = withPlayer { c ->
        if (index in 0 until c.mediaItemCount) {
            c.seekToDefaultPosition(index)
            c.prepare()
            if (play) c.play()
        }
    }
    fun remove(index: Int) = withPlayer { c -> if (index in 0 until c.mediaItemCount) c.removeMediaItem(index) }
    fun move(from: Int, to: Int) = withPlayer { c ->
        if (from in 0 until c.mediaItemCount && to in 0 until c.mediaItemCount) c.moveMediaItem(from, to)
    }

    /** Empties the queue but the song that's on. */
    fun clearUpcoming() = withPlayer { c ->
        val i = c.currentMediaItemIndex
        if (i + 1 < c.mediaItemCount) c.removeMediaItems(i + 1, c.mediaItemCount)
        if (i > 0) c.removeMediaItems(0, i)
    }

    fun stopAndClear() = withPlayer { c -> c.stop(); c.clearMediaItems() }

    fun setShuffle(on: Boolean) {
        if (!on && _state.value.smart) stopSmart()
        withPlayer { it.shuffleModeEnabled = on }
    }

    /** Whether Smart Shuffle can be turned on for what's playing: playlists and Liked songs. */
    fun canSmartShuffle(source: PlaySource? = _state.value.source): Boolean =
        source != null && (source.kind == "Playlist" || source.name == "Liked songs")

    /** The shuffle button: off, shuffle, then Smart Shuffle where it can be, then off again. */
    fun cycleShuffle() {
        val s = _state.value
        when {
            !s.shuffle -> setShuffle(true)
            !s.smart && canSmartShuffle(s.source) -> startSmart()
            else -> setShuffle(false)
        }
    }

    /** Mixes songs like the playlist's into what's left of it, a few songs apart. */
    private fun startSmart() {
        val app = context.applicationContext as? com.floe.app.FloeApp ?: return
        val api = app.api ?: return
        val s = _state.value
        val source = s.source ?: return
        _state.update { it.copy(smart = true) }
        scope.launch {
            val left = s.order.drop(s.order.indexOf(s.index) + 1).size
            val more = runCatching {
                Radio.songs(api, Radio.of(source.name, s.queue), s.queue.mapTo(HashSet()) { it.id }, (left / 3).coerceIn(5, 30), app.plays)
            }.getOrDefault(emptyList())
            if (more.isEmpty()) app.say("Couldn't find songs like these for Smart Shuffle")
            withPlayer { c ->
                val now = _state.value
                if (!now.smart || now.source != source || !c.shuffleModeEnabled || more.isEmpty()) return@withPlayer
                _state.update { it.copy(smartIds = it.smartIds + more.map(Song::id)) }
                // Shuffle puts each new song somewhere random among the rest.
                c.addMediaItems(items(more))
            }
        }
    }

    /** Whether a Smart Shuffle song can be kept: in Liked songs, or a playlist Floe knows the id of. */
    fun canKeep(): Boolean = _state.value.source.let { it != null && (it.name == "Liked songs" || it.kind == "Playlist" && it.id != null) }

    /** Keeps Smart Shuffle's [song] where the music is from: Liked songs, or the playlist. */
    fun keepSmart(song: Song) {
        val app = context.applicationContext as? com.floe.app.FloeApp ?: return
        val source = _state.value.source ?: return
        if (source.name == "Liked songs") {
            app.setStarred(song.id, com.floe.app.api.StarKind.SONG, true, song)
            app.say("Added to Liked songs")
        } else {
            val id = source.id ?: return
            scope.launch {
                runCatching { app.api?.addToPlaylist(id, listOf(song.id)) }
                    .onSuccess { app.say("Added to ${source.name}") }
                    .onFailure { app.say("Couldn't add it to ${source.name}") }
            }
        }
        // It's one of the playlist's own now: no sparkle, and it stays if Smart Shuffle goes off.
        _state.update { it.copy(smartIds = it.smartIds - song.id) }
    }

    /** Takes Smart Shuffle's songs back out of the queue, but the one that's on. */
    private fun stopSmart() {
        val ids = _state.value.smartIds
        _state.update { it.copy(smart = false, smartIds = emptySet()) }
        if (ids.isEmpty()) return
        withPlayer { c ->
            for (i in c.mediaItemCount - 1 downTo 0) {
                if (i != c.currentMediaItemIndex && Items.song(c.getMediaItemAt(i)).id in ids) c.removeMediaItem(i)
            }
        }
    }

    // Autoplay: the song it last tried to go on from, so a miss isn't asked again and again.
    private var triedFor: String? = null

    /** Near the end of an album, playlist, Liked songs or a radio, adds similar music after it. */
    private fun autoplay(c: MediaController) {
        val s = _state.value
        val current = s.current ?: return
        if (triedFor == current.id || c.repeatMode != Player.REPEAT_MODE_OFF) return
        val app = context.applicationContext as? com.floe.app.FloeApp ?: return
        val source = s.source ?: return
        val radio = source.kind == "Radio"
        val endless = radio || app.settings.autoplay.value &&
            (source.kind == "Album" || source.kind == "Playlist" || source.name == "Liked songs")
        if (!endless || com.floe.app.api.Reach.offline.value || com.floe.app.api.Audiobooks.isSpoken(current.id)) return
        val at = s.order.indexOf(s.index)
        if (at < 0 || s.order.size - 1 - at > (if (c.shuffleModeEnabled) 0 else 1)) return
        val api = app.api ?: return
        triedFor = current.id
        val lately = s.order.take(at + 1).takeLast(8).mapNotNull { s.queue.getOrNull(it) }
        scope.launch {
            val more = runCatching {
                Radio.songs(api, Radio.of(source.name, lately), s.queue.mapTo(HashSet()) { it.id }, 20, app.plays)
            }.getOrDefault(emptyList())
            if (more.isEmpty()) return@launch
            withPlayer { p ->
                if (_state.value.source != source || p.mediaItemCount == 0) return@withPlayer
                if (p.shuffleModeEnabled) {
                    // Shuffle would scatter them among what's been heard: what's played goes, and
                    // the rest plays in order.
                    val i = p.currentMediaItemIndex
                    if (i + 1 < p.mediaItemCount) p.removeMediaItems(i + 1, p.mediaItemCount)
                    if (i > 0) p.removeMediaItems(0, i)
                    p.shuffleModeEnabled = false
                    _state.update { it.copy(smart = false, smartIds = emptySet()) }
                }
                if (!radio) _state.update { it.copy(autoplay = it.autoplay + more.map(Song::id)) }
                p.addMediaItems(items(more))
            }
        }
    }

    /** Plays audiobooks at [speed] from now on, starting with the chapter that's playing. */
    fun setBookSpeed(app: com.floe.app.FloeApp, speed: Float) {
        app.settings.setBookSpeed(speed)
        if (com.floe.app.api.Audiobooks.isSpoken(state.value.current?.id)) withPlayer { it.setPlaybackSpeed(speed) }
    }

    fun cycleRepeat() = withPlayer { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun retry() = withPlayer { c -> c.prepare(); c.play() }

    fun positionMs(): Long = controller?.currentPosition ?: 0
    fun durationMs(): Long = controller?.duration?.takeIf { it > 0 } ?: ((state.value.current?.duration ?: 0) * 1000L)
    fun bufferedMs(): Long = controller?.bufferedPosition ?: 0

    /** Changes the starred flag of a song in the queue, so the notification and screens agree. */
    fun updateSong(song: Song) {
        _state.update { s -> s.copy(queue = s.queue.map { if (it.id == song.id) song else it }) }
    }

    // The sleep timer.
    private val _sleep = MutableStateFlow<SleepTimer?>(null)
    val sleep: StateFlow<SleepTimer?> = _sleep.asStateFlow()
    private var sleepJob: Job? = null

    fun sleepIn(minutes: Int) {
        sleepJob?.cancel()
        val at = System.currentTimeMillis() + minutes * 60_000L
        _sleep.value = SleepTimer(at, endOfSong = false)
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            withPlayer { it.pause() }
            _sleep.value = null
        }
    }

    fun sleepAtEndOfSong() {
        sleepJob?.cancel()
        _sleep.value = SleepTimer(null, endOfSong = true)
    }

    fun cancelSleep() {
        sleepJob?.cancel()
        _sleep.value = null
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val c = controller ?: return
            refresh(
                c,
                queueChanged = events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_METADATA_CHANGED),
            )
            autoplay(c)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaItem?.let { Radio.heard(Items.song(it).id) }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && _sleep.value?.endOfSong == true) {
                controller?.pause()
                _sleep.value = null
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = describe(error)) }
        }
    }

    /** The queue's places in the order they will play, from the first. */
    private fun playOrder(c: MediaController): List<Int> {
        val t = c.currentTimeline
        if (t.isEmpty) return emptyList()
        val out = ArrayList<Int>(t.windowCount)
        var i = t.getFirstWindowIndex(c.shuffleModeEnabled)
        while (i != C.INDEX_UNSET && out.size < t.windowCount) {
            out += i
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
        }
        return out
    }

    private fun refresh(c: MediaController, queueChanged: Boolean) {
        _state.update { s ->
            s.copy(
                queue = if (queueChanged) (0 until c.mediaItemCount).map { Items.song(c.getMediaItemAt(it)) } else s.queue,
                index = if (c.mediaItemCount == 0) -1 else c.currentMediaItemIndex,
                playing = c.isPlaying,
                buffering = c.playbackState == Player.STATE_BUFFERING,
                shuffle = c.shuffleModeEnabled,
                repeat = c.repeatMode,
                order = playOrder(c),
                error = if (c.playerError == null) null else s.error ?: c.playerError?.let(::describe),
            )
        }
    }

    private fun describe(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Can't reach the server to play this song."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "The server wouldn't stream this song."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "This song isn't on the server any more."
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "This phone can't play this song's format. Try a lower quality in Settings, so the server converts it."
        else -> "Couldn't play this song (${e.errorCodeName})."
    }
}
