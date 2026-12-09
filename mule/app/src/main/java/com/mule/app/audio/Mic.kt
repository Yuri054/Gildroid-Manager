package com.mule.app.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * The microphone, shared by the tuner and the pitch finder. It listens on its own
 * thread while anything holds it ([acquire]/[release]), finds the pitch every 23 ms,
 * and can write what it hears to a .wav file at the same time.
 */
class Mic(
    private val context: Context,
    private val a4: () -> Double,
    /** True while the tuning has bass strings, which need the slower, deeper detector. */
    private val deep: () -> Boolean,
) {
    /** What the mic hears right now. [time] counts seconds since listening started. */
    data class Reading(val pitch: Pitch?, val level: Float, val time: Double)

    private val _reading = MutableStateFlow<Reading?>(null)
    val reading: StateFlow<Reading?> = _reading.asStateFlow()

    private val _failed = MutableStateFlow(false)
    /** True when the mic couldn't be opened (another app has it, or no permission). */
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    private val lock = Object()
    private var users = 0
    private var thread: Thread? = null
    /** Each listening thread runs until this changes, so an old one never outlives a restart. */
    @Volatile private var generation = 0
    private var writer: WavWriter? = null
    private var listener: ((Reading) -> Unit)? = null

    fun acquire() = synchronized(lock) {
        users++
        if (thread == null) start()
    }

    fun release() = synchronized(lock) {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) stop()
    }

    /** Starts writing what the mic hears to [file]; [onReading] hears every reading while it does. */
    fun startRecording(file: File, onReading: (Reading) -> Unit) = synchronized(lock) {
        writer?.runCatching { close() }
        writer = WavWriter(file, SAMPLE_RATE)
        listener = onReading
    }

    val isRecording: Boolean get() = synchronized(lock) { writer != null }

    /** Stops recording and returns its length in milliseconds, or -1 if nothing was recording. */
    fun stopRecording(): Long = synchronized(lock) {
        val w = writer ?: return -1
        writer = null
        listener = null
        runCatching { w.close() }
        w.durationMs
    }

    private fun start() {
        // Let the last thread close its AudioRecord first: only one may hold the mic.
        stopped?.join(500)
        stopped = null
        val me = ++generation
        _failed.value = false
        thread = Thread({ listen(me) }, "Mule mic").apply { start() }
    }

    private var stopped: Thread? = null

    private fun stop() {
        generation++
        stopped = thread
        thread = null
        stopRecording()
        _reading.value = null
    }

    @SuppressLint("MissingPermission") // the screens only acquire the mic once it's allowed
    private fun listen(me: Int) {
        fun running() = generation == me
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = runCatching {
            AudioRecord(source(), SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, HOP * 8))
        }.getOrNull()
        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            record?.release()
            _failed.value = true
            return
        }
        val detector = PitchDetector(SAMPLE_RATE, WINDOW)
        val low = LowPitchDetector(SAMPLE_RATE)
        val pcm = ShortArray(HOP)
        // Enough for the deep detector; the usual one looks at the newest part.
        val window = FloatArray(LowPitchDetector.SIZE)
        var total = 0L
        try {
            record.startRecording()
            while (running()) {
                var got = 0
                while (got < HOP && running()) {
                    val n = record.read(pcm, got, HOP - got)
                    if (n < 0) {
                        _failed.value = true
                        return
                    }
                    got += n
                }
                if (!running()) break
                // Slide the window along by one hop.
                val size = window.size
                System.arraycopy(window, HOP, window, 0, size - HOP)
                for (i in 0 until HOP) window[size - HOP + i] = pcm[i] / 32768f
                total += HOP
                val level = PitchDetector.rms(window, size - HOP, HOP)
                val found = when {
                    level < GATE -> null
                    deep() -> low.detect(window)
                    else -> detector.detect(window, size - WINDOW)
                }
                val pitch = found?.let { Pitch.of(it.frequency, a4(), it.clarity) }
                val reading = Reading(pitch, level, total.toDouble() / SAMPLE_RATE)
                _reading.value = reading
                synchronized(lock) {
                    writer?.let { w ->
                        runCatching { w.write(pcm, HOP) }
                        listener?.invoke(reading)
                    }
                }
            }
        } catch (_: Exception) {
            _failed.value = true
        } finally {
            runCatching { record.stop() }
            record.release()
        }
    }

    private fun source(): Int {
        val audio = context.getSystemService(AudioManager::class.java)
        val unprocessed = audio?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        // Unprocessed sound (no noise suppression or automatic gain) keeps a string's pitch true.
        return if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION
    }

    companion object {
        const val SAMPLE_RATE = Frames.SAMPLE_RATE
        const val WINDOW = Frames.WINDOW
        const val HOP = Frames.HOP
        const val GATE = Frames.GATE
    }
}
