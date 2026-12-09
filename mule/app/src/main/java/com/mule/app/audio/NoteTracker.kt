package com.mule.app.audio

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Turns a stream of pitch readings into the notes that were played or sung: a note
 * starts when the pitch settles on it and ends when it moves to another note or stops.
 * Blips shorter than [minSeconds] are ignored, and a pitch must stray more than
 * [hysteresis] semitones from the current note before it counts as a new one, so
 * vibrato and a slightly sharp string don't split a note in two.
 */
class NoteTracker(
    private val minSeconds: Double = 0.08,
    private val hysteresis: Double = 0.7,
    /** A note that stops and starts again within this gap is one note. */
    private val joinGap: Double = 0.1,
) {
    data class Note(val midi: Int, val start: Double, val end: Double) {
        val seconds: Double get() = end - start
    }

    private val done = mutableListOf<Note>()
    private var current: Int? = null
    private var start = 0.0
    private var last = 0.0

    /** The notes finished so far. */
    val notes: List<Note> get() = done

    /** The note being held now, if any. */
    val holding: Int? get() = current

    /** A reading at [time] seconds: the pitch as a fractional MIDI number, or null for silence. */
    fun add(time: Double, exactMidi: Double?) {
        val held = current
        if (exactMidi != null && held != null && abs(exactMidi - held) < hysteresis) {
            last = time
            return
        }
        close(time)
        if (exactMidi == null) return
        val midi = exactMidi.roundToInt()
        val previous = done.lastOrNull()
        if (previous != null && previous.midi == midi && time - previous.end < joinGap) {
            done.removeAt(done.lastIndex)
            start = previous.start
        } else {
            start = time
        }
        current = midi
        last = time
    }

    /** Ends the note being held (at [time]) and returns every note. */
    fun finish(time: Double): List<Note> {
        close(time)
        return done.toList()
    }

    fun clear() {
        done.clear()
        current = null
    }

    private fun close(time: Double) {
        val midi = current ?: return
        current = null
        // A note ends when the next reading shows it gone, or at its last reading if that was long ago.
        val end = if (time - last > 0.1) last else time
        if (end - start >= minSeconds) done += Note(midi, start, end)
    }

    companion object {
        /** "40:0.000:0.512,43:0.600:1.020", for keeping notes with a riff. */
        fun encode(notes: List<Note>): String =
            notes.joinToString(",") { "${it.midi}:${"%.3f".format(java.util.Locale.ROOT, it.start)}:${"%.3f".format(java.util.Locale.ROOT, it.end)}" }

        fun decode(text: String?): List<Note> =
            text.orEmpty().split(',').mapNotNull { part ->
                val bits = part.split(':')
                if (bits.size != 3) return@mapNotNull null
                val midi = bits[0].toIntOrNull() ?: return@mapNotNull null
                val start = bits[1].toDoubleOrNull() ?: return@mapNotNull null
                val end = bits[2].toDoubleOrNull() ?: return@mapNotNull null
                Note(midi, start, end)
            }
    }
}
