package com.mule.app.data

import com.mule.app.audio.NoteTracker
import kotlin.math.sqrt

/**
 * Guesses the key of a riff from its notes with the Krumhansl–Schmuckler method:
 * how long each pitch class sounds is compared with how strongly each note belongs
 * to each of the 24 major and minor keys, and the best match wins.
 */
object KeyFinder {
    data class Key(val tonic: Int, val minor: Boolean, val score: Double) {
        val label: String get() = KEY_NAMES[tonic] + if (minor) " minor" else " major"
    }

    /** Key names spelled the way guitarists usually see them. */
    private val KEY_NAMES = arrayOf("C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")

    // Krumhansl–Kessler key profiles, from the tonic up.
    private val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    fun of(notes: List<NoteTracker.Note>): Key? {
        val weights = DoubleArray(12)
        notes.forEach { weights[it.midi.mod(12)] += it.seconds.coerceAtLeast(0.05) }
        return of(weights)
    }

    /** The best key for how long each pitch class (C = 0) sounded, or null with too little to go on. */
    fun of(weights: DoubleArray): Key? {
        if (weights.count { it > 0 } < 3) return null
        var best: Key? = null
        for (tonic in 0 until 12) {
            for (minor in listOf(false, true)) {
                val profile = if (minor) MINOR else MAJOR
                val rotated = DoubleArray(12) { profile[(it - tonic).mod(12)] }
                val score = correlation(weights, rotated)
                if (best == null || score > best.score) best = Key(tonic, minor, score)
            }
        }
        return best
    }

    private fun correlation(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average()
        val mb = b.average()
        var num = 0.0
        var da = 0.0
        var db = 0.0
        for (i in a.indices) {
            num += (a[i] - ma) * (b[i] - mb)
            da += (a[i] - ma) * (a[i] - ma)
            db += (b[i] - mb) * (b[i] - mb)
        }
        return if (da == 0.0 || db == 0.0) 0.0 else num / sqrt(da * db)
    }
}
