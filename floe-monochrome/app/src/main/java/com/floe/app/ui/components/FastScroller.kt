package com.floe.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A handle at the right edge that shows while a long list scrolls and fades soon after it stops,
 * as on Spotify's library: drag it to jump through the list, with a label beside it saying where
 * you are ([label] for an item's index; null for none).
 */
@Composable
fun FastScroller(state: LazyGridState, bottomInset: androidx.compose.ui.unit.Dp, label: (Int) -> String?) {
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val total by remember { derivedStateOf { state.layoutInfo.totalItemsCount } }
    val visibleCount by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.size } }
    // Only lists long enough to want it.
    if (total < 15 || total * 2 <= visibleCount * 3) return
    // Where the list is, smoothly: part-way through its top row counts, so the handle glides
    // with the list instead of jumping a row at a time.
    val fraction by remember { derivedStateOf { scrollFraction(state) } }
    // While dragging, the list follows the handle: one job scrolls to the latest place asked for,
    // skipping any it hadn't got to, rather than a new one for every move of the finger.
    var wanted by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(state) {
        snapshotFlow { wanted }.collect { f -> if (f != null) scrollTo(state, f) }
    }
    var shown by remember { mutableStateOf(false) }
    val moving = state.isScrollInProgress || dragging
    LaunchedEffect(moving) {
        if (moving) shown = true else { delay(1500); shown = false }
    }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 120 else 260), label = "fast-scroller")
    if (alpha == 0f && !shown) return

    // Measured against Spotify: a 47dp handle, 14dp of it off the edge, the label 56dp before it.
    val thumb = 47.dp
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = bottomInset)) {
        val track = with(density) { (maxHeight - thumb).toPx() }.coerceAtLeast(1f)
        // The label changes only when the item it names does, not on every frame.
        val labelIndex by remember(total) {
            derivedStateOf { if (total > 0) ((if (dragging) dragFraction else fraction) * (total - 1)).roundToInt() else -1 }
        }
        val text = if (labelIndex >= 0) label(labelIndex) else null
        Row(
            Modifier
                .align(Alignment.TopEnd)
                // Read as it's placed, so moving the handle redraws nothing else.
                .offset { IntOffset(0, ((if (dragging) dragFraction else fraction) * track).roundToInt()) }
                .graphicsLayer { this.alpha = alpha },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (text != null) {
                Text(
                    text.uppercase(),
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .shadow(6.dp, CircleShape)
                        .background(MaterialTheme.colorScheme.inverseSurface, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .clearAndSetSemantics { },
                )
                Spacer(Modifier.width(42.dp))
            }
            // The handle: a white circle half off the edge, with arrows up and down.
            val arrows = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.45f)
            Box(
                Modifier
                    .offset(x = 14.dp)
                    .size(thumb)
                    .shadow(6.dp, CircleShape)
                    .background(MaterialTheme.colorScheme.inverseSurface, CircleShape)
                    .pointerInput(track) {
                        detectVerticalDragGestures(
                            onDragStart = { dragging = true; dragFraction = fraction },
                            onDragEnd = { dragging = false; wanted = null },
                            onDragCancel = { dragging = false; wanted = null },
                        ) { change, dy ->
                            change.consume()
                            dragFraction = (dragFraction + dy / track).coerceIn(0f, 1f)
                            wanted = dragFraction
                        }
                    }
                    .clearAndSetSemantics { },
            ) {
                Canvas(Modifier.size(16.dp).align(Alignment.Center).offset(x = (-7).dp)) {
                    val w = size.width
                    val h = size.height
                    val up = Path().apply { moveTo(w * 0.15f, h * 0.42f); lineTo(w * 0.5f, h * 0.05f); lineTo(w * 0.85f, h * 0.42f); close() }
                    val down = Path().apply { moveTo(w * 0.15f, h * 0.58f); lineTo(w * 0.5f, h * 0.95f); lineTo(w * 0.85f, h * 0.58f); close() }
                    drawPath(up, arrows)
                    drawPath(down, arrows)
                }
            }
        }
    }
}

/** The first visible row: how many items across it has and how tall it is (with the gap under it), in pixels. */
private fun topRow(state: LazyGridState): Pair<Int, Float>? {
    val info = state.layoutInfo
    val first = info.visibleItemsInfo.firstOrNull() ?: return null
    val across = info.visibleItemsInfo.count { it.offset.y == first.offset.y }.coerceAtLeast(1)
    val tall = (first.size.height + info.mainAxisItemSpacing).toFloat().coerceAtLeast(1f)
    return across to tall
}

/** How far down the list is, from 0 to 1, counting how far its top row has gone under the top. */
private fun scrollFraction(state: LazyGridState): Float {
    val info = state.layoutInfo
    val (across, tall) = topRow(state) ?: return 0f
    val at = state.firstVisibleItemIndex + state.firstVisibleItemScrollOffset / tall * across
    val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
    return (at / last).coerceIn(0f, 1f)
}

/** Scrolls to [fraction] of the way down, part-way into a row where it falls between rows. */
private suspend fun scrollTo(state: LazyGridState, fraction: Float) {
    val info = state.layoutInfo
    val (across, tall) = topRow(state) ?: return
    val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
    val at = fraction * last
    val row = floor(at / across).toInt() * across
    val into = ((at - row) / across * tall).roundToInt()
    state.scrollToItem(row.coerceIn(0, (info.totalItemsCount - 1).coerceAtLeast(0)), into)
}
