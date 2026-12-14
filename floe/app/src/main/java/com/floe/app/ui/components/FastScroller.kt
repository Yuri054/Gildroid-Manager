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
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A handle at the right edge that shows while a long list scrolls and fades soon after it stops,
 * as on Spotify's library: drag it to jump through the list, with a label beside it saying where
 * you are ([label] for an item's index; null for none).
 */
@Composable
fun FastScroller(state: LazyGridState, bottomInset: androidx.compose.ui.unit.Dp, label: (Int) -> String?) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val total by remember { derivedStateOf { state.layoutInfo.totalItemsCount } }
    val visibleCount by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.size } }
    // Only lists long enough to want it.
    if (total < 15 || total * 2 <= visibleCount * 3) return
    val fraction by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
            (state.firstVisibleItemIndex.toFloat() / last).coerceIn(0f, 1f)
        }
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
        val at = if (dragging) dragFraction else fraction
        val y = (at * track).roundToInt()
        val text = if (total > 0) label(((if (dragging) dragFraction else fraction) * (total - 1)).roundToInt()) else null
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, y) }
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
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        ) { change, dy ->
                            change.consume()
                            dragFraction = (dragFraction + dy / track).coerceIn(0f, 1f)
                            val target = (dragFraction * (state.layoutInfo.totalItemsCount - 1)).roundToInt()
                            scope.launch { state.scrollToItem(target.coerceAtLeast(0)) }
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
