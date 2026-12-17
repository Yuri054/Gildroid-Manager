package com.floe.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The full player as a sheet over the screens, as Spotify's: it follows the finger up from the
 * mini player and down from the player, and on letting go carries on with the finger's speed,
 * open or closed. [hidden] is how far down it is: 0 open, 1 out of sight.
 */
@Stable
class PlayerSheet(private val scope: CoroutineScope) {
    val hidden = Animatable(1f)
    var height by mutableFloatStateOf(1f)
    /** Where the last settle or open sent the sheet: open or not. */
    internal var aimedOpen = false
        private set
    internal var onOpen: () -> Unit = {}
    internal var onClose: () -> Unit = {}
    /**
     * Encore: a tap opens it as Spotify's does, measured from a 120fps recording (2026-12-17):
     * up from the bottom in 140ms, quick at first and slowing in, where the spring took 300ms
     * with a long tail. Flings and closing keep the spring, which carries the finger's speed.
     */
    var quickOpen = false
    /** Whether a tap (or the back button) moved it last, not a finger dragging it. */
    var tapped = true
        private set
    private var dragging = false
    private var at = 1f
    private var wasOpen = false

    /** Whether the sheet is held below its open place by a drag still going on. */
    val pulledDown get() = dragging && at > 0f
    val pulledPx get() = if (dragging) at * height else 0f

    fun dragBy(px: Float) {
        if (!dragging) {
            dragging = true
            tapped = false
            at = hidden.value
            wasOpen = aimedOpen
        }
        at = (at + px / height).coerceIn(0f, 1f)
        val to = at
        scope.launch { hidden.snapTo(to) }
    }

    /** Let go, moving at [velocityPx] per second (down positive). */
    fun settle(velocityPx: Float) {
        if (!dragging) return
        dragging = false
        val open = when {
            velocityPx < -900f -> true
            velocityPx > 900f -> false
            // A little way is enough, either way.
            wasOpen -> at < 0.3f
            else -> at < 0.7f
        }
        go(open, velocityPx / height)
        if (open != wasOpen) if (open) onOpen() else onClose()
    }

    fun animateTo(open: Boolean, velocity: Float = 0f) {
        tapped = true
        go(open, velocity)
    }

    private fun go(open: Boolean, velocity: Float) {
        aimedOpen = open
        scope.launch {
            if (open && quickOpen && tapped) {
                hidden.animateTo(0f, tween(140, easing = CubicBezierEasing(0.5f, 1f, 0.89f, 1f)))
            } else {
                hidden.animateTo(if (open) 0f else 1f, spring(dampingRatio = 1f, stiffness = 420f), initialVelocity = velocity)
            }
        }
    }
}

val LocalPlayerSheet = staticCompositionLocalOf<PlayerSheet?> { null }
