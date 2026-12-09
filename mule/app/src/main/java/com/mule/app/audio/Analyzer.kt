package com.mule.app.audio

import java.io.File

/** Finds the notes in a recorded .wav, the same way the pitch finder does while listening. */
object Analyzer {
    fun notes(file: File, a4: Double): List<NoteTracker.Note>? {
        val (rate, samples) = WavWriter.read(file) ?: return null
        return notes(samples, rate, a4)
    }

    fun notes(samples: FloatArray, rate: Int, a4: Double): List<NoteTracker.Note> {
        val window = Frames.WINDOW
        val hop = Frames.HOP
        val detector = PitchDetector(rate, window)
        val tracker = NoteTracker()
        var at = 0
        while (at + window <= samples.size) {
            val level = PitchDetector.rms(samples, at + window - hop, hop)
            val found = if (level >= Frames.GATE) detector.detect(samples, at) else null
            val time = (at + window).toDouble() / rate
            tracker.add(time, found?.let { Notes.midi(it.frequency, a4) })
            at += hop
        }
        return tracker.finish(samples.size.toDouble() / rate)
    }

    /**
     * The loudness of [samples] in [buckets] slices, 0..1, for drawing a waveform.
     */
    fun peaks(samples: FloatArray, buckets: Int): FloatArray {
        if (samples.isEmpty()) return FloatArray(buckets)
        val out = FloatArray(buckets)
        for (b in 0 until buckets) {
            val from = (samples.size.toLong() * b / buckets).toInt()
            val to = (samples.size.toLong() * (b + 1) / buckets).toInt().coerceAtLeast(from + 1).coerceAtMost(samples.size)
            var peak = 0f
            for (i in from until to) {
                val v = kotlin.math.abs(samples[i])
                if (v > peak) peak = v
            }
            out[b] = peak
        }
        val loudest = out.maxOrNull()?.takeIf { it > 0f } ?: return out
        for (i in out.indices) out[i] /= loudest
        return out
    }
}
