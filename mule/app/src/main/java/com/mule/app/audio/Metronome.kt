package com.mule.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * A metronome that writes its clicks straight into an audio stream, sample by sample,
 * so the beat stays steady however busy the phone is. The first beat of each bar is
 * a higher click. Changing the tempo takes effect from the next beat.
 */
class Metronome {
    @Volatile var bpm = 100
    @Volatile var beatsPerBar = 4

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private var thread: Thread? = null
    private var startedAt = 0L

    /** Told how long each run lasted (in milliseconds) when it stops, to count as practice. */
    var onStopped: ((Long) -> Unit)? = null
    @Volatile private var generation = 0
    private val running get() = _playing.value
    @Volatile private var track: AudioTrack? = null

    /** Beats written to the stream: (sample they start at, beat in the bar), for [beatNow]. */
    private val scheduled = ConcurrentLinkedQueue<Pair<Long, Int>>()
    private var shown = -1

    fun start() {
        if (running) return
        shown = -1
        scheduled.clear()
        _playing.value = true
        startedAt = android.os.SystemClock.elapsedRealtime()
        val me = ++generation
        thread = Thread({ play(me) }, "Mule metronome").apply { start() }
    }

    fun stop() {
        if (!running) return
        generation++
        thread = null
        _playing.value = false
        onStopped?.invoke(android.os.SystemClock.elapsedRealtime() - startedAt)
    }

    fun toggle() = if (running) stop() else start()

    /** The beat in the bar (0 is the accent) that can be heard right now, or -1 before the first. */
    fun beatNow(): Int {
        val heard = track?.let { runCatching { it.playbackHeadPosition.toLong() and 0xffffffffL }.getOrNull() } ?: return shown
        while (true) {
            val next = scheduled.peek() ?: break
            if (next.first > heard) break
            shown = next.second
            scheduled.poll()
        }
        return shown
    }

    private fun play(me: Int) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(min, CHUNK * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        }.getOrNull()
        if (t == null) {
            if (generation == me) _playing.value = false
            return
        }
        track = t
        val buffer = ShortArray(CHUNK)
        var sample = 0L
        var nextBeat = (RATE / 20).toLong() // a short lead-in, so the first click isn't clipped
        var beat = 0
        var click: ShortArray? = null
        var clickAt = 0
        try {
            t.play()
            while (generation == me) {
                for (i in 0 until CHUNK) {
                    if (sample == nextBeat) {
                        val inBar = beat % beatsPerBar.coerceAtLeast(1)
                        click = if (inBar == 0) ACCENT else CLICK
                        clickAt = 0
                        scheduled.add(sample to inBar)
                        beat++
                        nextBeat += (60.0 * RATE / bpm.coerceIn(MIN_BPM, MAX_BPM)).toLong()
                    }
                    val c = click
                    buffer[i] = if (c != null && clickAt < c.size) c[clickAt++] else 0
                    sample++
                }
                if (t.write(buffer, 0, CHUNK) < 0) break
            }
        } finally {
            if (track === t) track = null
            runCatching { t.pause(); t.flush(); t.stop() }
            t.release()
        }
    }

    companion object {
        const val MIN_BPM = 30
        const val MAX_BPM = 300
        private const val RATE = 44100
        private const val CHUNK = 256

        private fun click(frequency: Double, volume: Double) = ShortArray(RATE * 30 / 1000) { i ->
            val t = i.toDouble() / RATE
            (sin(2 * PI * frequency * t) * exp(-t * 160) * volume * Short.MAX_VALUE).toInt().toShort()
        }

        private val ACCENT = click(1600.0, 0.9)
        private val CLICK = click(1000.0, 0.6)

        /** The Italian name for a tempo, for a hint under the number. */
        fun tempoName(bpm: Int): String = when {
            bpm < 60 -> "Largo"
            bpm < 66 -> "Larghetto"
            bpm < 76 -> "Adagio"
            bpm < 108 -> "Andante"
            bpm < 120 -> "Moderato"
            bpm < 168 -> "Allegro"
            bpm < 200 -> "Presto"
            else -> "Prestissimo"
        }
    }
}
