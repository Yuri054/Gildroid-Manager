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

/**
 * A tuning: the MIDI notes of the strings from the lowest up. The presets have fixed
 * [id]s (also what older versions saved); tunings you make start with "custom:".
 * No strings means chromatic: the tuner just names the nearest note.
 */
data class Tuning(val id: String, val label: String, val strings: List<Int>) {
    val isCustom: Boolean get() = id.startsWith(CUSTOM)

    /** "E A D G B E", or empty for chromatic. */
    val notes: String get() = strings.joinToString(" ") { Notes.name(it) }

    /** The index of the string nearest to [exactMidi], or -1 for chromatic. */
    fun nearestString(exactMidi: Double): Int =
        strings.indices.minByOrNull { abs(strings[it] - exactMidi) } ?: -1

    companion object {
        const val CUSTOM = "custom:"
        /** Lowest and highest note a string can be set to: a five-string bass's low B (B0) to C7. */
        const val LOWEST = 23
        const val HIGHEST = 96
        const val MAX_STRINGS = 12

        val CHROMATIC = Tuning("CHROMATIC", "Chromatic", emptyList())
        val STANDARD = Tuning("STANDARD", "Standard", listOf(40, 45, 50, 55, 59, 64))
        val DROP_D = Tuning("DROP_D", "Drop D", listOf(38, 45, 50, 55, 59, 64))
        val HALF_DOWN = Tuning("HALF_DOWN", "Half step down", listOf(39, 44, 49, 54, 58, 63))
        val D_STANDARD = Tuning("D_STANDARD", "D standard", listOf(38, 43, 48, 53, 57, 62))
        val DROP_C = Tuning("DROP_C", "Drop C", listOf(36, 43, 48, 53, 57, 62))
        val DADGAD = Tuning("DADGAD", "DADGAD", listOf(38, 45, 50, 55, 57, 62))
        val OPEN_G = Tuning("OPEN_G", "Open G", listOf(38, 43, 50, 55, 59, 62))
        val OPEN_D = Tuning("OPEN_D", "Open D", listOf(38, 45, 50, 54, 57, 62))
        val OPEN_E = Tuning("OPEN_E", "Open E", listOf(40, 47, 52, 56, 59, 64))
        val SEVEN_STRING = Tuning("SEVEN_STRING", "7-string standard", listOf(35, 40, 45, 50, 55, 59, 64))
        val BASS = Tuning("BASS", "Bass standard", listOf(28, 33, 38, 43))

        val PRESETS = listOf(
            CHROMATIC, STANDARD, DROP_D, HALF_DOWN, D_STANDARD, DROP_C, DADGAD, OPEN_G, OPEN_D, OPEN_E,
            SEVEN_STRING, BASS,
        )

        /** A new tuning of your own. */
        fun custom(label: String, strings: List<Int>): Tuning =
            Tuning(CUSTOM + java.util.UUID.randomUUID(), label, strings)

        /** Your tunings as text for saving: one per line, "id|label|40,45,50,…". */
        fun encode(tunings: List<Tuning>): String = tunings.joinToString("\n") { t ->
            t.id + "|" + t.label.replace('|', '/').replace('\n', ' ') + "|" + t.strings.joinToString(",")
        }

        fun decode(text: String?): List<Tuning> = text.orEmpty().lines().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size != 3 || !parts[0].startsWith(CUSTOM)) return@mapNotNull null
            val strings = parts[2].split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in LOWEST..HIGHEST }
            if (strings.isEmpty()) null else Tuning(parts[0], parts[1].ifBlank { "My tuning" }, strings.take(MAX_STRINGS))
        }
    }
}
