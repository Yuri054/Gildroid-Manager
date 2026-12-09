package com.gildroid.home.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gildroid.home.data.BarSpot
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings
import com.gildroid.home.ui.screens.wallpaperInk
import kotlin.math.roundToInt

private val MAX_TILE = 60.dp

/** How wide each Gildroid app's tile is, and how big its icon, for [count] of them across [width]. */
fun familyTile(width: Dp, count: Int, simpleIcons: Boolean): Pair<Dp, Dp> {
    val tile = minOf(MAX_TILE, width / count.coerceAtLeast(1))
    val icon = if (simpleIcons) minOf(34.dp, tile - 6.dp) else minOf(40.dp, tile - 6.dp)
    return tile to icon
}

/** How tall the row of Gildroid apps is: the icon and the tile's padding. */
fun familyRowHeight(width: Dp, count: Int, simpleIcons: Boolean): Dp = familyTile(width, count, simpleIcons).second + 12.dp

/**
 * The row of Gildroid apps, over the whole home screen so it can sit on any row of the
 * same grid as the shortcut bar. [spot] is the grid row it has been moved to; when it
 * hasn't, it sits at [slotInRoot], the space the home screen keeps for it at the bottom.
 *
 * Hold an app for its menu, which can hide it from the row or start [moving] the row:
 * then drag anywhere to move it up or down, and let go to drop it on the nearest row.
 */
@Composable
fun FamilyLayer(
    family: List<LaunchableApp>,
    spot: Int?,
    slotInRoot: Offset?,
    darkText: Boolean,
    simpleIcons: Boolean,
    settings: Settings,
    moving: Boolean,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onStartMoving: () -> Unit,
    onMoved: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (family.isEmpty()) return
    val density = LocalDensity.current
    var layerInRoot by remember { mutableStateOf<Offset?>(null) }
    var rowHeight by remember { mutableIntStateOf(0) }
    // The row's top while it's being dragged.
    var dragged by remember { mutableStateOf<Float?>(null) }
    val ink = wallpaperInk(darkText)

    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { layerInRoot = it.positionInRoot() }) {
        val h = constraints.maxHeight.toFloat()
        val cellH = h / BarSpot.ROWS
        val rowH = rowHeight.toFloat()
        fun top(row: Int) = row.coerceIn(0, BarSpot.ROWS - 1) * cellH + (cellH - rowH) / 2
        fun nearest(y: Float) = Math.round((y - (cellH - rowH) / 2) / cellH).coerceIn(0, BarSpot.ROWS - 1)
        val layer = layerInRoot
        val resting: Float? = when {
            spot != null -> top(spot)
            slotInRoot != null && layer != null -> slotInRoot.y - layer.y
            else -> null
        }
        val restingNow by rememberUpdatedState(resting)
        val spotNow by rememberUpdatedState(spot)
        val onMovedNow by rememberUpdatedState(onMoved)

        if (moving) {
            val now = dragged ?: resting ?: 0f
            Canvas(Modifier.fillMaxSize()) {
                // Where it can go, and where it will land.
                for (r in 0 until BarSpot.ROWS) {
                    drawCircle(ink.copy(alpha = 0.4f), radius = 2.5.dp.toPx(), center = Offset(size.width / 2, (r + 0.5f) * cellH))
                }
                drawRoundRect(
                    ink.copy(alpha = 0.16f), topLeft = Offset(0f, top(nearest(now))), size = Size(size.width, rowH),
                    cornerRadius = CornerRadius(rowH / 2, rowH / 2),
                )
            }
            // Drag anywhere to move the row; a tap leaves it where it is.
            Box(
                Modifier.fillMaxSize().pointerInput(cellH, rowH, h) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val start = restingNow ?: 0f
                        var total = 0f
                        var moved = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) { change.consume(); break }
                            total += change.positionChange().y
                            change.consume()
                            if (moved || kotlin.math.abs(total) > viewConfiguration.touchSlop) {
                                moved = true
                                dragged = (start + total).coerceIn(0f, (h - rowH).coerceAtLeast(0f))
                            }
                        }
                        val end = dragged
                        dragged = null
                        onMovedNow(if (end != null) nearest(end) else spotNow)
                    }
                },
            )
        }

        val at = (if (moving) dragged ?: resting else resting) ?: return@BoxWithConstraints
        val (tile, icon) = familyTile(maxWidth, family.size, simpleIcons)
        Row(
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, at.roundToInt()) }
                .onSizeChanged { rowHeight = it.height }
                .graphicsLayer { if (moving) { scaleX = 1.04f; scaleY = 1.04f } },
            horizontalArrangement = Arrangement.Center,
        ) {
            for (app in family) {
                AppTile(
                    app,
                    iconSize = icon,
                    labelStyle = null,
                    onOpen = onOpen,
                    modifier = Modifier.width(tile),
                    simpleTint = if (simpleIcons) ink else null,
                    menu = { bounds, dismiss ->
                        AppMenu(
                            app, bounds, settings, inDrawer = false, onDismiss = dismiss,
                            rowActions = RowActions(
                                onHide = { settings.setFamilyShown(app.packageName, false) },
                                onMoveRow = onStartMoving,
                                onRowBack = if (spot != null) ({ onMoved(null) }) else null,
                            ),
                        )
                    },
                )
            }
        }
        if (moving) {
            // What to do, just above (or, at the top, below) the row.
            val above = at > 40 * density.density
            Text(
                "Drag the row, then let go",
                style = TextStyle(color = Color.White, fontSize = 13.sp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, (if (above) at - 36 * density.density else at + rowH + 8 * density.density).roundToInt()) }
                    .background(Color(0xCC000000), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

/** What a Gildroid app's menu adds when it's in the row along the bottom. */
class RowActions(
    val onHide: () -> Unit,
    val onMoveRow: () -> Unit,
    /** Back to the usual place at the bottom; null when it's there already. */
    val onRowBack: (() -> Unit)?,
)
