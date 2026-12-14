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
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The scroll bar on a long album or playlist, as on Spotify's: a grey pill by the right edge that
 * shows while the list moves and fades soon after it stops. Hold it and it turns the accent, and
 * dragging it moves through the list as far as it goes down its track. Measured against Spotify:
 * 6dp wide, 52dp tall, 4dp in from the edge, #7C7C7C. It runs from [top] (below the page's bar,
 * in px) to [bottom] above the page's foot, and only lists of at least [minItems] items get one.
 */
@Composable
fun ListScroller(state: LazyListState, top: () -> Float, bottom: Dp, minItems: Int = 40) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val total by remember { derivedStateOf { state.layoutInfo.totalItemsCount } }
    if (total < minItems) return
    // How far down the list is, from the first item showing and how much of it has gone.
    val fraction by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull() ?: return@derivedStateOf 0f
            val within = if (first.size > 0) state.firstVisibleItemScrollOffset.toFloat() / first.size else 0f
            val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
            if (!state.canScrollForward) 1f else ((first.index + within) / last).coerceIn(0f, 1f)
        }
    }
    var shown by remember { mutableStateOf(false) }
    val moving = state.isScrollInProgress || dragging
    LaunchedEffect(moving) {
        if (moving) shown = true else { delay(1200); shown = false }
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
                        val info = state.layoutInfo
                        val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
                        val exact = dragFraction * last
                        val index = exact.toInt().coerceIn(0, (info.totalItemsCount - 1).coerceAtLeast(0))
                        val size = info.visibleItemsInfo.firstOrNull { it.index == index }?.size ?: 0
                        scope.launch { state.scrollToItem(index, ((exact - index) * size).roundToInt()) }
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
