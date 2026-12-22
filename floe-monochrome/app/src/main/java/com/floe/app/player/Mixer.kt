@file:OptIn(UnstableApi::class)

package com.floe.app.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import com.floe.app.api.Audiobooks
import com.floe.app.api.Song
import com.floe.app.data.Settings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** How loud Floe aims to play, for [loudnessVolume]: Settings > Playback > Volume levelling. */
enum class Loudness(val label: String, val lufs: Float?) {
    OFF("Off", null), LOUD("Loud", -11f), NORMAL("Normal", -14f), QUIET("Quiet", -19f);

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

/** What ReplayGain's numbers aim at, in LUFS: a song with a gain of 0 dB is this loud. */
private const val REPLAY_GAIN_LUFS = -18f

/**
 * The volume, 0 to 1, that plays a song whose ReplayGain is [gain] dB at [aim]. Only ever turns
 * down: a song quieter than the aim stays as it is, so nothing clips. Without a gain, or with
 * levelling off, 1.
 */
fun loudnessVolume(gain: Float?, aim: Loudness): Float {
    val lufs = aim.lufs ?: return 1f
    if (gain == null || !gain.isFinite()) return 1f
    val db = gain + (lufs - REPLAY_GAIN_LUFS)
    return if (db >= 0f) 1f else 10f.pow(db / 20f)
}

/**
 * How loud the player plays: volume levelling, crossfade and making room for the DJ's voice all
 * meet here, as [player]'s one volume.
 *
 * Crossfade: ExoPlayer plays one song at a time. Near the end of a song a second, hidden player
 * ([tail]) starts on its last seconds; once it sounds, [player] goes on to the next song and
 * fades in while the tail fades out. Everything else (the session, the queue, the notification)
 * only ever sees [player]. The two share an audio session, so the equalizer covers both.
 * Everything here runs on the main thread.
 */
class Mixer(
    private val context: Context,
    private val player: ExoPlayer,
    private val sources: MediaSource.Factory,
    private val settings: Settings,
    /** Whether the queue is an album played as an album. */
    private val albumPlaying: () -> Boolean,
    /** Whether the sleep timer stops the music when this song ends. */
    private val stopsAtEnd: () -> Boolean,
) {
    private enum class Stage { IDLE, READYING, OVERLAPPING, FADING }

    private val handler = Handler(Looper.getMainLooper())
    private var tail: ExoPlayer? = null
    private var stage = Stage.IDLE
    /** Set while the mixer itself moves [player] on, so that isn't taken for someone skipping. */
    private var moving = false
    /** The crossfade under way, in ms. */
    private var fadeMs = 0L
    private var tailLevel = 1f
    private var startedAt = 0L
    /** How long the tail takes to sound after it's told to play, learnt as it goes. */
    private var lagMs = 120L
    /** The song a crossfade was given up on, so it isn't tried again and again. */
    private var gaveUpOn: String? = null

    private var level = 1f
    private var fade = 1f
    private var duck = 1f

    private fun apply() { player.volume = (level * fade * duck).coerceIn(0f, 1f) }

    private fun levelOf(song: Song): Float {
        val gain = song.replayGain ?: return 1f
        // An album played as an album keeps its songs' balance; anything else, each song evened out.
        val album = albumPlaying() && !player.shuffleModeEnabled
        return loudnessVolume(if (album) gain.album ?: gain.track else gain.track ?: gain.album, Loudness.of(settings.loudness.value))
    }

    /** The song, the setting or the way it's played changed: work out its volume again. */
    fun relevel() {
        level = player.currentMediaItem?.let { levelOf(Items.song(it)) } ?: 1f
        apply()
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            if (!moving) stopFade()
            relevel()
            schedule()
        }

        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK && !moving) { stopFade(); gaveUpOn = null; schedule() }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = follow()
        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) = follow()
        override fun onIsPlayingChanged(isPlaying: Boolean) = schedule()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = relevel()
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = schedule()
        override fun onRepeatModeChanged(repeatMode: Int) = schedule()
    }

    init { player.addListener(listener) }

    /** The music pausing or going on: the song fading out does the same. */
    private fun follow() {
        if (stage == Stage.FADING || stage == Stage.OVERLAPPING) tail?.playWhenReady = sounding()
        else if (!sounding()) stopFade()
        schedule()
    }

    private fun sounding() = player.playWhenReady && player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE

    // Crossfade.

    /** The crossfade wanted between this song and the next, in ms; 0 for none. */
    private fun wanted(): Long {
        val ms = settings.crossfade.value * 1000L
        if (ms <= 0 || stopsAtEnd() || player.repeatMode == Player.REPEAT_MODE_ONE) return 0
        val next = player.nextMediaItemIndex
        val now = player.currentMediaItem ?: return 0
        if (next == C.INDEX_UNSET || next == player.currentMediaItemIndex || !player.isCurrentMediaItemSeekable) return 0
        // Too short to give up its start and its end.
        if (player.duration == C.TIME_UNSET || player.duration < ms * 2 + 15_000) return 0
        val a = Items.song(now)
        val b = Items.song(player.getMediaItemAt(next))
        if (a.id == gaveUpOn || Audiobooks.isSpoken(a.id) || Audiobooks.isSpoken(b.id)) return 0
        // One song after another on an album runs on as it was made to.
        val follows = a.albumId != null && a.albumId == b.albumId && !player.shuffleModeEnabled &&
            a.track != null && b.track != null && (b.track == a.track + 1 || b.track == 1)
        return if (follows) 0 else ms
    }

    private val stepper = Runnable { step() }

    /** Looks again when there's next something to do: not at all when the music's stopped. */
    fun schedule() {
        handler.removeCallbacks(stepper)
        if (stage != Stage.IDLE) { handler.postDelayed(stepper, STEP); return }
        if (!player.isPlaying) return
        val ms = wanted()
        if (ms == 0L) return
        val left = player.duration - player.currentPosition
        // Skipped to its last moments: this one ends without.
        if (left <= ms + lagMs + 200) return
        // Never long: a buffering pause or a wrong length moves the end.
        handler.postDelayed(stepper, (left - ms - READY).coerceIn(STEP, 20_000L))
    }

    private fun step() {
        when (stage) {
            Stage.IDLE -> {
                val ms = wanted()
                val left = player.duration - player.currentPosition
                if (ms > 0 && player.isPlaying && left <= ms + READY && left > ms + lagMs + 200) ready(ms)
            }
            Stage.READYING -> {
                val t = tail
                val at = player.duration - fadeMs
                if (t == null || wanted() != fadeMs) stopFade()
                else if (player.currentPosition >= at - lagMs) {
                    // Not there in time, or a stream that can't be skipped through, so it isn't at its end.
                    val there = t.playbackState == Player.STATE_READY && abs(t.currentPosition - at) < 1_500
                    if (!there) giveUp() else {
                        stage = Stage.OVERLAPPING
                        startedAt = SystemClock.elapsedRealtime()
                        t.play()
                    }
                }
            }
            Stage.OVERLAPPING -> {
                val t = tail
                val began = player.duration - fadeMs
                if (t == null) stopFade()
                else if (t.isPlaying && t.currentPosition > began + 20) {
                    // Both sound the same moment now: the tail takes over and the next song starts.
                    val behind = player.currentPosition - t.currentPosition
                    lagMs = (lagMs + behind.coerceIn(-100, 100)).coerceIn(0, 600)
                    stage = Stage.FADING
                    t.volume = (tailLevel * duck).coerceIn(0f, 1f)
                    fade = 0f
                    moving = true
                    try { player.seekToNextMediaItem() } finally { moving = false }
                    apply()
                } else if (SystemClock.elapsedRealtime() - startedAt > 1_500 && sounding()) giveUp()
            }
            Stage.FADING -> {
                val t = tail
                val left = if (t == null || t.playbackState == Player.STATE_ENDED || t.playbackState == Player.STATE_IDLE) 0L
                    else (t.duration - t.currentPosition).coerceAtLeast(0)
                val p = (1f - left.toFloat() / fadeMs).coerceIn(0f, 1f)
                // Equal power: the two add up to about the same loudness all the way.
                fade = sin(p * PI / 2).toFloat()
                t?.volume = (tailLevel * duck * cos(p * PI / 2).toFloat()).coerceIn(0f, 1f)
                apply()
                if (p >= 1f) stopFade()
            }
        }
        schedule()
    }

    private fun ready(ms: Long) {
        val item = player.currentMediaItem ?: return
        val t = tail ?: ExoPlayer.Builder(context)
            .setMediaSourceFactory(sources)
            // The main player holds the audio focus for both.
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus= */ false,
            )
            .build()
            .also { made ->
                made.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) = giveUp()
                })
                tail = made
            }
        fadeMs = ms
        tailLevel = level
        stage = Stage.READYING
        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) t.setAudioSessionId(player.audioSessionId)
        t.playWhenReady = false
        t.volume = 0f
        t.setMediaItem(item, (player.duration - ms).coerceAtLeast(0))
        t.prepare()
    }

    /** This song ends as it would without crossfade. */
    private fun giveUp() {
        if (stage != Stage.FADING) gaveUpOn = player.currentMediaItem?.mediaId
        stopFade()
    }

    private fun stopFade() {
        if (stage == Stage.IDLE) return
        stage = Stage.IDLE
        fade = 1f
        tail?.run { playWhenReady = false; stop(); clearMediaItems() }
        apply()
    }

    // The DJ talking over the music.

    private var duckTo = 1f
    private val ducking = object : Runnable {
        override fun run() {
            val d = duckTo - duck
            duck = if (abs(d) < 0.06f) duckTo else duck + if (d > 0) 0.05f else -0.09f
            apply()
            if (duck != duckTo) handler.postDelayed(this, STEP)
        }
    }

    /** Turns the music down for a voice over it ([on]), or back up. */
    fun talkOver(on: Boolean) {
        duckTo = if (on) 0.22f else 1f
        handler.removeCallbacks(ducking)
        handler.post(ducking)
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        player.removeListener(listener)
        stage = Stage.IDLE
        tail?.release()
        tail = null
    }

    private companion object {
        /** How often the volume moves while fading. */
        const val STEP = 40L
        /** How long before a crossfade the tail is made ready. */
        const val READY = 4_000L
    }
}
