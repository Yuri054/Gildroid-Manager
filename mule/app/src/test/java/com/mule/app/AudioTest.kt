package com.mule.app

import com.mule.app.audio.Analyzer
import com.mule.app.audio.LowPitchDetector
import com.mule.app.audio.NoteTracker
import com.mule.app.audio.Notes
import com.mule.app.audio.PitchDetector
import com.mule.app.audio.TapTempo
import com.mule.app.audio.Tuning
import com.mule.app.audio.WavWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AudioTest {
    private val rate = 44100

    private fun tone(frequency: Double, samples: Int, harmonics: Int = 1, amplitude: Double = 0.5, phase: Double = 0.3) =
        FloatArray(samples) { i ->
            var v = 0.0
            for (h in 1..harmonics) v += sin(2 * PI * frequency * h * i / rate + phase * h) / h
            (amplitude * v / (if (harmonics > 1) 1.6 else 1.0)).toFloat()
        }

    @Test
    fun noteNamesAndFrequencies() {
        assertEquals("E2", Notes.label(40))
        assertEquals("A4", Notes.label(69))
        assertEquals("C♯4", Notes.label(61))
        assertEquals("C-1", Notes.label(0))
        assertEquals(440.0, Notes.frequency(69), 1e-9)
        assertEquals(82.4069, Notes.frequency(40), 1e-3)
        assertEquals(69.0, Notes.midi(440.0), 1e-9)
        assertEquals(69.0, Notes.midi(432.0, a4 = 432.0), 1e-9)
    }

    @Test
    fun findsThePitchOfEachOpenString() {
        val detector = PitchDetector(rate)
        for (midi in Tuning.STANDARD.strings + Tuning.DROP_C.strings + Tuning.SEVEN_STRING.strings + listOf(76, 81, 88)) {
            val f = Notes.frequency(midi)
            val found = detector.detect(tone(f, 2048))
            assertNotNull("No pitch for ${Notes.label(midi)}", found)
            val cents = 1200 * kotlin.math.log2(found!!.frequency / f)
            assertTrue("${Notes.label(midi)}: $cents cents off", abs(cents) < 3)
            assertTrue(found.clarity > 0.9f)
        }
    }

    @Test
    fun theDeepDetectorHearsBassStrings() {
        val low = LowPitchDetector(rate)
        for (midi in listOf(23) + Tuning.BASS.strings + listOf(36, 40)) {
            val f = Notes.frequency(midi)
            val found = low.detect(tone(f, LowPitchDetector.SIZE, harmonics = 6))
            assertNotNull("No pitch for ${Notes.label(midi)}", found)
            val cents = 1200 * kotlin.math.log2(found!!.frequency / f)
            assertTrue("${Notes.label(midi)}: $cents cents off", abs(cents) < 5)
        }
        assertTrue(LowPitchDetector.needed(Tuning.BASS.strings.min()))
        assertTrue(LowPitchDetector.needed(Tuning.SEVEN_STRING.strings.min()))
        assertTrue(!LowPitchDetector.needed(Tuning.STANDARD.strings.min()))
        assertTrue(!LowPitchDetector.needed(null))
    }

    @Test
    fun aStringRichInOvertonesIsNotAnOctaveOff() {
        val detector = PitchDetector(rate)
        for (midi in listOf(40, 45, 50, 57, 64)) {
            val f = Notes.frequency(midi)
            val found = detector.detect(tone(f, 2048, harmonics = 8))!!
            assertEquals("${Notes.label(midi)}", midi, Notes.midi(found.frequency).let { kotlin.math.round(it).toInt() })
        }
    }

    @Test
    fun hearsSilenceAndNoiseAsNoNote() {
        val detector = PitchDetector(rate)
        assertNull(detector.detect(FloatArray(2048)))
        val random = Random(4)
        val noise = FloatArray(2048) { (random.nextGaussian() * 0.2).toFloat() }
        assertNull(detector.detect(noise))
    }

    @Test
    fun nearestStringFollowsTheTuning() {
        assertEquals(0, Tuning.STANDARD.nearestString(40.3))
        assertEquals(5, Tuning.STANDARD.nearestString(63.6))
        assertEquals(0, Tuning.DROP_D.nearestString(37.2))
        assertEquals(-1, Tuning.CHROMATIC.nearestString(50.0))
        assertEquals("E A D G B E", Tuning.STANDARD.notes)
        assertEquals(6, Tuning.SEVEN_STRING.nearestString(64.2))
    }

    @Test
    fun customTuningsAreSavedAndReadBack() {
        val mine = listOf(
            Tuning.custom("Open C | low", listOf(36, 43, 48, 55, 60, 64)),
            Tuning.custom("Baritone", listOf(35, 40, 45, 50, 54, 59)),
        )
        val back = Tuning.decode(Tuning.encode(mine))
        assertEquals(mine.map { it.id }, back.map { it.id })
        assertEquals(listOf("Open C / low", "Baritone"), back.map { it.label })
        assertEquals(mine.map { it.strings }, back.map { it.strings })
        assertTrue(back.all { it.isCustom })
        assertEquals("C G C G C E", back[0].notes)
        // Bad lines, presets and out-of-range notes are skipped.
        assertEquals(emptyList<Tuning>(), Tuning.decode("STANDARD|Standard|40,45\nnonsense\ncustom:x|Empty|200"))
        assertEquals(emptyList<Tuning>(), Tuning.decode(null))
    }

    @Test
    fun trackerSplitsNotesAndIgnoresBlips() {
        val t = NoteTracker()
        var time = 0.0
        fun feed(midi: Double?, seconds: Double) {
            val end = time + seconds
            while (time < end - 1e-9) {
                t.add(time, midi)
                time += 0.023
            }
        }
        feed(40.1, 0.5)   // E2, a little sharp
        feed(40.55, 0.2)  // vibrato: still E2
        feed(47.0, 0.03)  // a blip
        feed(null, 0.2)
        feed(43.0, 0.4)   // G2
        feed(45.0, 0.4)   // A2
        val notes = t.finish(time)
        assertEquals(listOf(40, 43, 45), notes.map { it.midi })
        assertTrue(notes[0].seconds > 0.6)
    }

    @Test
    fun trackerJoinsANoteBrokenByAMomentOfSilence() {
        val t = NoteTracker()
        var time = 0.0
        repeat(20) { t.add(time, 50.0); time += 0.023 }
        t.add(time, null); time += 0.023
        repeat(20) { t.add(time, 50.0); time += 0.023 }
        assertEquals(1, t.finish(time).size)
    }

    @Test
    fun notesSurviveBeingStored() {
        val notes = listOf(NoteTracker.Note(40, 0.0, 0.5125), NoteTracker.Note(43, 0.6, 1.0))
        val back = NoteTracker.decode(NoteTracker.encode(notes))
        assertEquals(notes.map { it.midi }, back.map { it.midi })
        assertEquals(0.513, back[0].end, 1e-9)
        assertEquals(emptyList<NoteTracker.Note>(), NoteTracker.decode(""))
        assertEquals(emptyList<NoteTracker.Note>(), NoteTracker.decode("junk,1:2"))
    }

    @Test
    fun analysesARecordedRiff() {
        // E2, G2, A2 for 0.4 s each, as the pitch finder would have recorded them.
        val parts = listOf(40, 43, 45).map { tone(Notes.frequency(it), (rate * 0.4).toInt(), harmonics = 5) }
        val samples = FloatArray(parts.sumOf { it.size }).also { out ->
            var at = 0
            parts.forEach { it.copyInto(out, at); at += it.size }
        }
        val file = File.createTempFile("riff", ".wav")
        try {
            val pcm = ShortArray(samples.size) { (samples[it] * 32767).toInt().toShort() }
            WavWriter(file, rate).use { it.write(pcm, pcm.size) }
            val notes = Analyzer.notes(file, 440.0)!!
            assertEquals(listOf(40, 43, 45), notes.map { it.midi })
            val (r, back) = WavWriter.read(file)!!
            assertEquals(rate, r)
            assertEquals(samples.size, back.size)
        } finally {
            file.delete()
        }
    }

    @Test
    fun peaksAreScaledToTheLoudest() {
        val p = Analyzer.peaks(floatArrayOf(0.1f, -0.5f, 0.25f, 0f), 2)
        assertEquals(1f, p[0], 1e-6f)
        assertEquals(0.5f, p[1], 1e-6f)
        assertEquals(3, Analyzer.peaks(FloatArray(0), 3).size)
    }

    @Test
    fun tapTempo() {
        val taps = TapTempo()
        assertNull(taps.tap(0))
        assertEquals(120, taps.tap(500))
        assertEquals(120, taps.tap(1000))
        // A long pause starts over.
        assertNull(taps.tap(10_000))
        assertEquals(60, taps.tap(11_000))
    }
}
