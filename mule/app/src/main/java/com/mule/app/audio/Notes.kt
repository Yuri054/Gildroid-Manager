package com.mule.app.audio

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/** Note names and the arithmetic between MIDI note numbers and frequencies. */
object Notes {
    private val NAMES = arrayOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")

    /** "C♯" for any C♯, whatever the octave. */
    fun name(midi: Int): String = NAMES[midi.mod(12)]

    /** Scientific octave number: middle C (60) is C4, the low E string (40) is E2. */
    fun octave(midi: Int): Int = Math.floorDiv(midi, 12) - 1

    /** "E2", "C♯4". */
    fun label(midi: Int): String = name(midi) + octave(midi)

    fun frequency(midi: Double, a4: Double = 440.0): Double = a4 * 2.0.pow((midi - 69) / 12)

    fun frequency(midi: Int, a4: Double = 440.0): Double = frequency(midi.toDouble(), a4)

    /** The (fractional) MIDI note number of a frequency: 69.0 for A4, 69.5 for a quarter tone above. */
    fun midi(frequency: Double, a4: Double = 440.0): Double = 69 + 12 * log2(frequency / a4)
}

/**
 * A detected pitch: its frequency, the nearest note, and how far off that note it is
 * in cents (-50 to +50). [clarity] runs from 0 (noise) to 1 (a pure tone).
 */
data class Pitch(val frequency: Double, val exactMidi: Double, val clarity: Float) {
    val midi: Int get() = exactMidi.roundToInt()
    val cents: Double get() = (exactMidi - midi) * 100

    companion object {
        fun of(frequency: Double, a4: Double, clarity: Float) = Pitch(frequency, Notes.midi(frequency, a4), clarity)
    }
}

/** Guitar tunings, as the MIDI notes of the strings from the low (6th) string up. */
enum class Tuning(val label: String, val strings: IntArray) {
    CHROMATIC("Chromatic", intArrayOf()),
    STANDARD("Standard", intArrayOf(40, 45, 50, 55, 59, 64)),
    DROP_D("Drop D", intArrayOf(38, 45, 50, 55, 59, 64)),
    HALF_DOWN("Half step down", intArrayOf(39, 44, 49, 54, 58, 63)),
    D_STANDARD("D standard", intArrayOf(38, 43, 48, 53, 57, 62)),
    DROP_C("Drop C", intArrayOf(36, 43, 48, 53, 57, 62)),
    DADGAD("DADGAD", intArrayOf(38, 45, 50, 55, 57, 62)),
    OPEN_G("Open G", intArrayOf(38, 43, 50, 55, 59, 62)),
    OPEN_D("Open D", intArrayOf(38, 45, 50, 54, 57, 62)),
    OPEN_E("Open E", intArrayOf(40, 47, 52, 56, 59, 64)),
    ;

    /** "E A D G B E", or empty for chromatic. */
    val notes: String get() = strings.joinToString(" ") { Notes.name(it) }

    /** The index of the string nearest to [exactMidi], or -1 for chromatic. */
    fun nearestString(exactMidi: Double): Int =
        strings.indices.minByOrNull { abs(strings[it] - exactMidi) } ?: -1
}
