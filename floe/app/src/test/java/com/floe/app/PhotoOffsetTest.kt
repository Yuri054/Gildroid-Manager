package com.floe.app

import com.floe.app.ui.components.photoOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoOffsetTest {
    @Test fun faceLowDownIsMovedUpIntoTheHeader() {
        // A face halfway down a 360-tall photo, in a 270 header: moved up so it sits at 42%.
        val shift = photoOffset(0.5f, 360f, 270f)
        assertEquals(270f * 0.42f - 180f, shift, 0.01f)
        assertEquals(270f * 0.42f, 180f + shift, 0.01f)
    }

    @Test fun neverLeavesAGapAtTheTop() {
        assertEquals(0f, photoOffset(0.05f, 360f, 270f), 0.01f)
    }

    @Test fun neverLeavesAGapInTheHeaderOrUnderIt() {
        // A face at the very bottom: moved only as far as keeps the header (and 60 under it) covered.
        assertEquals(270f + 60f - 360f, photoOffset(1f, 360f, 270f, below = 60f), 0.01f)
    }

    @Test fun withoutAFaceTheTopThirdShows() {
        assertEquals((270f * 0.42f - 0.3f * 360f).coerceIn(-90f, 0f), photoOffset(null, 360f, 270f), 0.01f)
    }
}
