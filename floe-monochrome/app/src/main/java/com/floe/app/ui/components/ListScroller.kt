package com.floe.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The scroll bar on a long album or playlist, as on Spotify's: a grey pill by the right edge that
 * shows while the list moves and fades soon after it stops. Hold it and it turns the accent, and
 * dragging it moves through the list as far as it goes down its track. Measured against Spotify:
 * 6dp wide, 52dp tall, 4dp in from the edge, #7C7C7C. It runs from [top] (below the page's bar,
 * in px) to [bottom] above the page's foot, and only lists of at least [minItems] items get one.
 */
@Composable
fun ListScroller(
    state: LazyListState,
    top: () -> Float,
    bottom: Dp,
    minItems: Int = 40,
    /** While true (the page's header still showing), the bar keeps out of sight, as Spotify's does. */
    hidden: () -> Boolean = { false },
) {
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val total by remember { derivedStateOf { state.layoutInfo.totalItemsCount } }
    if (total < minItems) return
    // How far down the list is, in pixels, so the bar glides with the page: every item's height
    // as it was last seen (the header is far taller than a song), the rest taken as the average.
    val heights = remember { HashMap<Int, Int>() }
    val fraction by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val visible = info.visibleItemsInfo
            val first = visible.firstOrNull() ?: return@derivedStateOf 0f
            visible.forEach { heights[it.index] = it.size }
            if (!state.canScrollForward) return@derivedStateOf 1f
            val average = heights.filterKeys { it > 0 }.values.average().takeIf { !it.isNaN() } ?: 1.0
            fun height(i: Int) = heights[i]?.toDouble() ?: average
            var above = 0.0
            for (i in 0 until first.index) above += height(i)
            var all = 0.0
            for (i in 0 until info.totalItemsCount) all += height(i)
            val scrolled = above + state.firstVisibleItemScrollOffset
            val range = all - (info.viewportEndOffset - info.viewportStartOffset)
            if (range <= 0) 0f else (scrolled / range).toFloat().coerceIn(0f, 1f)
        }
    }
    var shown by remember { mutableStateOf(false) }
    val away by remember { derivedStateOf { hidden() } }
    val moving = (state.isScrollInProgress && !away) || dragging
    LaunchedEffect(moving, away) {
        if (moving) shown = true else if (away) shown = false else { delay(1200); shown = false }
    }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 150 else 300), label = "list-scroller")
    val colour by animateColorAsState(
        if (dragging) MaterialTheme.colorScheme.primary else Color(0xFF7C7C7C),
        tween(150),
        label = "list-scroller-colour",
    )
    if (alpha == 0f && !shown) return

    val thumb = 52.dp
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = bottom)) {
        val topPx = top()
        val track = (with(density) { (maxHeight - thumb).toPx() } - topPx).coerceAtLeast(1f)
        val at = if (dragging) dragFraction else fraction
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, (topPx + at * track).roundToInt()) }
                .graphicsLayer { this.alpha = alpha }
                // A wider strip to catch the finger than the pill it holds.
                .size(width = 36.dp, height = thumb)
                .pointerInput(track) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true; dragFraction = fraction },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    ) { change, dy ->
                        change.consume()
                        dragFraction = (dragFraction + dy / track).coerceIn(0f, 1f)
                        // Moved by the pixels between where the list is and where the bar now
                        // stands for, as a finger on the list would move it, rather than by jumping
                        // to an item (jumps on every move left the list blank while dragging).
                        val info = state.layoutInfo
                        val average = heights.filterKeys { it > 0 }.values.average().takeIf { !it.isNaN() } ?: 1.0
                        fun height(i: Int) = heights[i]?.toDouble() ?: average
                        var all = 0.0
                        for (i in 0 until info.totalItemsCount) all += height(i)
                        val range = (all - (info.viewportEndOffset - info.viewportStartOffset)).coerceAtLeast(0.0)
                        var now = state.firstVisibleItemScrollOffset.toDouble()
                        for (i in 0 until state.firstVisibleItemIndex) now += height(i)
                        val delta = (dragFraction * range - now).toFloat()
                        if (delta != 0f) state.dispatchRawDelta(delta)
                    }
                }
                .clearAndSetSemantics { },
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
                    .size(width = 6.dp, height = thumb)
                    .background(colour, RoundedCornerShape(3.dp)),
            )
        }
    }
}
