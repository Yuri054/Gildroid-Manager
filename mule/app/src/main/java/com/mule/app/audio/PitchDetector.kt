package com.mule.app.audio

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Finds the pitch of a short stretch of sound with the YIN method
 * (de Cheveigné and Kawahara, 2002), which suits a guitar or a voice: it rarely
 * jumps an octave, and it tells noise from a note.
 *
 * Not thread-safe: each thread needs its own detector.
 */
class PitchDetector(
    val sampleRate: Int,
    /** How many samples each call looks at. 2048 at 44.1 kHz is 46 ms, enough for a drop-C string. */
    val size: Int = 2048,
    private val threshold: Float = 0.12f,
    minFrequency: Double = 60.0,
    maxFrequency: Double = 1400.0,
) {
    data class Result(val frequency: Double, val clarity: Float)

    private val half = size / 2
    private val minLag = max(2, (sampleRate / maxFrequency).toInt())
    private val maxLag = min(half - 1, (sampleRate / minFrequency).toInt() + 1)
    private val d = FloatArray(maxLag + 2)

    /** The pitch of [samples] (`size` of them from [offset], each -1..1), or null if there's no clear note. */
    fun detect(samples: FloatArray, offset: Int = 0): Result? {
        require(samples.size - offset >= size) { "Need $size samples" }
        if (rms(samples, offset, size) < SILENCE) return null

        // Difference function, then each lag's difference over the average of the shorter ones.
        d[0] = 1f
        var running = 0f
        for (lag in 1..maxLag + 1) {
            var sum = 0f
            var i = offset
            val end = offset + half
            while (i < end) {
                val delta = samples[i] - samples[i + lag]
                sum += delta * delta
                i++
            }
            running += sum
            d[lag] = if (running == 0f) 1f else sum * lag / running
        }

        // The first dip under the threshold, followed down to its bottom; failing that, the deepest dip.
        var lag = -1
        var l = minLag
        while (l <= maxLag) {
            if (d[l] < threshold) {
                while (l + 1 <= maxLag && d[l + 1] < d[l]) l++
                lag = l
                break
            }
            l++
        }
        if (lag == -1) {
            lag = minLag
            for (k in minLag..maxLag) if (d[k] < d[lag]) lag = k
            if (d[lag] > UNSURE) return null
        }

        // Fit a parabola through the dip and its neighbours for a lag between whole samples.
        val a = d[lag - 1]
        val b = d[lag]
        val c = d[lag + 1]
        val denominator = a - 2 * b + c
        val shift = if (denominator > 1e-9f) ((a - c) / (2 * denominator)).coerceIn(-1f, 1f) else 0f
        val period = lag + shift
        return Result(sampleRate / period.toDouble(), (1f - b).coerceIn(0f, 1f))
    }

    companion object {
        /** Quieter than this (RMS, about -54 dBFS) is treated as silence. */
        const val SILENCE = 0.002f
        /** The deepest dip has to be at least this deep (0 is a perfect repeat) to count as a note. */
        private const val UNSURE = 0.35f

        fun rms(samples: FloatArray, offset: Int, count: Int): Float {
            var sum = 0.0
            for (i in offset until offset + count) sum += samples[i] * samples[i]
            return sqrt(sum / count).toFloat()
        }
    }
}

/**
 * For bass strings, below what [PitchDetector] hears in its 46 ms: looks at twice as much
 * sound (93 ms), averaged down to half the sample rate so it costs no more. Hears from
 * 28 Hz, below a five-string bass's low B, up to 700 Hz.
 */
class LowPitchDetector(sampleRate: Int) {
    private val inner = PitchDetector(sampleRate / 2, SIZE / 2, minFrequency = 28.0, maxFrequency = 700.0)
    private val halved = FloatArray(SIZE / 2)

    /** The pitch of [SIZE] samples from [offset], or null if there's no clear note. */
    fun detect(samples: FloatArray, offset: Int = 0): PitchDetector.Result? {
        require(samples.size - offset >= SIZE) { "Need $SIZE samples" }
        for (i in halved.indices) halved[i] = (samples[offset + 2 * i] + samples[offset + 2 * i + 1]) / 2
        return inner.detect(halved)
    }

    companion object {
        const val SIZE = 4096

        /** True when a tuning's lowest string needs this detector (about C2, 65 Hz, or lower). */
        fun needed(lowestString: Int?): Boolean = lowestString != null && lowestString <= 36
    }
}
