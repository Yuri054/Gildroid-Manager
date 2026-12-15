package com.floe.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis

/**
 * Encore's start, timed frame by frame against Spotify's (filmed at 83 frames a second), from
 * when the bars show: Home's chips fade in from 120ms over 110ms, then the page from 165ms over
 * 125ms with its covers held back and grey shelves; at [COVERS] the covers and shelves arrive at
 * once, and at [MINI] the mini player. Once per run of the app; other themes skip it.
 */
object Intro {
    const val CHIPS = 120L
    const val PAGE = 165L
    const val COVERS = 300L
    const val MINI = 375L
    private const val DONE = Long.MAX_VALUE / 2

    /** Milliseconds since the start. */
    private val clock = mutableLongStateOf(DONE)
    private var ran = false

    /** Starts it, the first time only; call before Home is shown. */
    @Composable
    fun Start(enabled: Boolean) {
        if (!ran && enabled) {
            ran = true
            clock.longValue = 0L
        }
        LaunchedEffect(Unit) {
            if (clock.longValue == DONE) return@LaunchedEffect
            val start = withFrameMillis { it }
            while (true) {
                val t = withFrameMillis { it } - start
                if (t > MINI + 60) break
                clock.longValue = t
            }
            clock.longValue = DONE
        }
    }

    /** How far in a fade starting at [from] and lasting [length] is, 0 to 1; read it while drawing. */
    fun fade(from: Long, length: Long): Float = ((clock.longValue - from).toFloat() / length).coerceIn(0f, 1f)

    /** Whether it has got to [at]. */
    @Composable
    fun past(at: Long): Boolean {
        val reached by remember(at) { derivedStateOf { clock.longValue >= at } }
        return reached
    }
}
