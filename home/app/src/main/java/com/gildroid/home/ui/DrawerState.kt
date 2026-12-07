package com.gildroid.home.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * How far the app drawer is open, from 0 (home) to 1 (drawer). It follows your
 * finger while you drag and springs open or shut when you let go. Everything that
 * moves with it reads [progress] in a draw or layout block, so dragging redraws
 * without recomposing.
 */
@Stable
class DrawerState(private val scope: CoroutineScope) {
    val progress = Animatable(0f)

    /** How far a drag goes to open it all the way, in pixels. Set from layout. */
    var dragDistance = 1000f

    /** Opened from the search bar: show the keyboard. */
    var wantsKeyboard by mutableStateOf(false)

    val isClosed: Boolean get() = progress.value == 0f

    /** Moves with a drag of [dy] pixels (negative is up, opening). */
    fun dragBy(dy: Float) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            progress.snapTo((progress.value - dy / dragDistance).coerceIn(0f, 1f))
        }
    }

    /** Springs open or shut after a drag, by [velocity] (pixels a second, negative is up). */
    fun settle(velocity: Float) {
        val target = when {
            velocity < -FLING -> 1f
            velocity > FLING -> 0f
            progress.value > 0.5f -> 1f
            else -> 0f
        }
        animateTo(target, velocity)
    }

    fun open(keyboard: Boolean = false) {
        wantsKeyboard = keyboard
        animateTo(1f, 0f)
    }

    fun close() = animateTo(0f, 0f)

    fun snapClosed() {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { progress.snapTo(0f) }
    }

    private fun animateTo(target: Float, velocity: Float) {
        scope.launch {
            progress.animateTo(target, spring(dampingRatio = 1f, stiffness = 600f), initialVelocity = -velocity / dragDistance)
        }
    }

    private companion object {
        const val FLING = 900f
    }
}
