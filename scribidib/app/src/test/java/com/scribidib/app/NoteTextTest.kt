package com.scribidib.app

import com.scribidib.app.data.Ink
import com.scribidib.app.data.NoteText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteTextTest {
    @Test fun wrapsAndUnwraps() {
        assertEquals(Triple("a **bc** d", 4, 6), NoteText.toggleWrap("a bc d", 2, 4, "**"))
        assertEquals(Triple("a bc d", 2, 4), NoteText.toggleWrap("a **bc** d", 4, 6, "**"))
        assertEquals(Triple("a bc d", 2, 4), NoteText.toggleWrap("a **bc** d", 2, 8, "**"))
        assertEquals(Triple("x~~~~", 3, 3), NoteText.toggleWrap("x", 1, 1, "~~"))
    }

    @Test fun linePrefixes() {
        assertEquals(Pair("one\n☐ two", 9), NoteText.toggleLinePrefix("one\ntwo", 7, "☐ "))
        assertEquals(Pair("one\ntwo", 7), NoteText.toggleLinePrefix("one\n☐ two", 9, "☐ "))
        assertEquals(Pair("one\ntwo", 5), NoteText.toggleLinePrefix("one\n☑ two", 7, "☐ "))
        assertEquals(Pair("# hi", 4), NoteText.toggleLinePrefix("hi", 2, "# "))
    }

    @Test fun ticksBoxes() {
        assertEquals("a\n☑ milk", NoteText.toggleBox("a\n☐ milk", 2))
        assertEquals("☐ milk", NoteText.toggleBox("☑ milk", 0))
        assertNull(NoteText.toggleBox("milk", 1))
    }

    @Test fun continuesLists() {
        assertEquals(Pair("☐ eggs\n☐ ", 9), NoteText.continueList("☐ eggs\n", 7))
        assertEquals(Pair("☐ eggs\n", 7), NoteText.continueList("☐ eggs\n☐ \n", 10))
        assertNull(NoteText.continueList("eggs\n", 5))
    }

    @Test fun plainDropsMarks() {
        assertEquals("Big\nbold and it and gone", NoteText.plain("# Big\n**bold** and *it* and ~~gone~~"))
    }

    @Test fun inkRoundTrips() {
        val strokes = listOf(Ink.Stroke(listOf(Ink.Point(0.25f, 10f), Ink.Point(0.5f, 42.5f))), Ink.Stroke(listOf(Ink.Point(1f, 3f))))
        val text = Ink.encode(strokes)
        assertEquals("0.2500,10.0 0.5000,42.5;1.0000,3.0", text)
        assertEquals(strokes, Ink.decode(text))
        assertEquals(42.5f, Ink.bottom(strokes))
        assertEquals(emptyList<Ink.Stroke>(), Ink.decode(""))
    }
}
