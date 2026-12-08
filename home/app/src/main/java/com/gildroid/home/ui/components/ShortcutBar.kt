package com.gildroid.home.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gildroid.home.data.BarSpot
import com.gildroid.home.ui.screens.wallpaperInk
import kotlin.math.roundToInt

/** A button on the shortcut bar: the phone, music or browser. */
@Immutable
data class Shortcut(
    /** Stable, for saving the order: one of IconOrder's. */
    val id: String,
    val glyph: Int,
    val label: String,
    val onClick: () -> Unit,
    val onHide: () -> Unit,
    /** The menu's words for [onHide]: hiding a built-in button, or removing an added app. */
    val hideLabel: String = "Hide ${label.lowercase()}",
    /** Choosing the app it opens (music, browser) or its icon (an added app): the menu's words and what it does. */
    val chooseLabel: String? = null,
    val onChoose: (() -> Unit)? = null,
)

/** How tall the bar is. */
val BAR_HEIGHT = 56.dp

/**
 * The phone, music and browser bar, over the whole home screen so it can go anywhere on
 * its grid. Tap a button to open it. Hold the bar and drag it to move it (dots show the
 * grid, and where it will land); hold it and let go without moving for a button's menu:
 * hide it, move it along, choose its app, or put the bar back under the Gildroid apps.
 *
 * [spot] is where it has been moved to; when it hasn't, it sits at [slotInRoot], the
 * space the home screen keeps for it under the Gildroid apps.
 */
@Composable
fun ShortcutLayer(
    shortcuts: List<Shortcut>,
    spot: BarSpot?,
    slotInRoot: Offset?,
    darkText: Boolean,
    onMove: (BarSpot?) -> Unit,
    onMoveShortcut: (id: String, by: Int) -> Unit,
    onHeld: (Boolean) -> Unit,
    /** Adding an app to the bar, or null when it's full. */
    onAdd: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (shortcuts.isEmpty()) return
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    var layerInRoot by remember { mutableStateOf<Offset?>(null) }
    // The bar's top-left corner while it's being dragged.
    var dragged by remember { mutableStateOf<Offset?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { layerInRoot = it.positionInRoot() }) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val n = shortcuts.size
        // Each button takes a column; a bar wider than the grid makes its columns narrower.
        val cols = maxOf(BarSpot.COLUMNS, n)
        val cellW = w / cols
        val cellH = h / BarSpot.ROWS
        val barH = with(density) { BAR_HEIGHT.toPx() }
        val barW = cellW * n
        fun topLeft(s: BarSpot): Offset {
            val f = s.fitted(n)
            return Offset(f.column * cellW, f.row * cellH + (cellH - barH) / 2)
        }
        fun nearest(p: Offset) = BarSpot.nearest(p.x, p.y, cellW, cellH, barH, n)
        val layer = layerInRoot
        val resting: Offset? = when {
            spot != null -> topLeft(spot)
            slotInRoot != null && layer != null -> Offset((w - barW) / 2, slotInRoot.y - layer.y)
            else -> null
        }
        val ink = wallpaperInk(darkText)

        val moving = dragged
        if (moving != null) {
            val target = topLeft(nearest(moving))
            Canvas(Modifier.fillMaxSize()) {
                val dot = 2.5.dp.toPx()
                for (c in 0 until cols) for (r in 0 until BarSpot.ROWS) {
                    drawCircle(ink.copy(alpha = 0.4f), radius = dot, center = Offset((c + 0.5f) * cellW, (r + 0.5f) * cellH))
                }
                drawRoundRect(
                    ink.copy(alpha = 0.16f), topLeft = target, size = Size(barW, barH),
                    cornerRadius = CornerRadius(barH / 2, barH / 2),
                )
            }
        }

        val at = moving ?: resting ?: return@BoxWithConstraints
        val restingNow by rememberUpdatedState(resting ?: at)
        val list by rememberUpdatedState(shortcuts)
        Row(
            Modifier
                .offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }
                .size(with(density) { barW.toDp() }, BAR_HEIGHT)
                .pointerInput(n, cellW, cellH, w, h) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Ours: not the home screen's long-press menu.
                        down.consume()
                        val slop = viewConfiguration.touchSlop
                        val index = (down.position.x / cellW).toInt().coerceIn(0, n - 1)
                        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            upOrMoved(down.id, down.position, slop)
                        }
                        when (released) {
                            true -> list.getOrNull(index)?.onClick?.invoke()
                            false -> Unit // a swipe that started on the bar: not ours
                            null -> {
                                // Held: drag the bar, or let go for the menu.
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onHeld(true)
                                val start = restingNow
                                var total = Offset.Zero
                                try {
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) { change.consume(); break }
                                        total += change.positionChange()
                                        change.consume()
                                        if (dragged != null || total.getDistance() > slop) {
                                            dragged = Offset(
                                                (start.x + total.x).coerceIn(0f, (w - barW).coerceAtLeast(0f)),
                                                (start.y + total.y).coerceIn(0f, (h - barH).coerceAtLeast(0f)),
                                            )
                                        }
                                    }
                                } finally {
                                    onHeld(false)
                                }
                                val end = dragged
                                dragged = null
                                if (end == null) menuFor = list.getOrNull(index)?.id
                                else onMove(nearest(end))
                            }
                        }
                    }
                }
                .graphicsLayer { if (moving != null) { scaleX = 1.08f; scaleY = 1.08f } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            shortcuts.forEachIndexed { i, s ->
                Box(
                    Modifier
                        .width(with(density) { cellW.toDp() })
                        .fillMaxHeight()
                        .semantics {
                            contentDescription = s.label
                            role = Role.Button
                            onClick(label = "Open ${s.label.lowercase()}") { s.onClick(); true }
                            onLongClick(label = "Options") { menuFor = s.id; true }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(s.glyph), contentDescription = null, tint = ink,
                        modifier = Modifier.size(minOf(32.dp, with(density) { cellW.toDp() } - 12.dp)),
                    )
                    DropdownMenu(expanded = menuFor == s.id, onDismissRequest = { menuFor = null }, shape = RoundedCornerShape(20.dp)) {
                        val choose = s.onChoose
                        if (choose != null && s.chooseLabel != null) DropdownMenuItem(
                            text = { Text(s.chooseLabel) },
                            leadingIcon = { Icon(Icons.Outlined.Apps, contentDescription = null) },
                            onClick = { menuFor = null; choose() },
                        )
                        if (i > 0) DropdownMenuItem(
                            text = { Text("Move left") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null) },
                            onClick = { menuFor = null; onMoveShortcut(s.id, -1) },
                        )
                        if (i < n - 1) DropdownMenuItem(
                            text = { Text("Move right") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null) },
                            onClick = { menuFor = null; onMoveShortcut(s.id, 1) },
                        )
                        DropdownMenuItem(
                            text = { Text(s.hideLabel) },
                            leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                            onClick = { menuFor = null; s.onHide() },
                        )
                        if (onAdd != null) DropdownMenuItem(
                            text = { Text("Add an app") },
                            leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                            onClick = { menuFor = null; onAdd() },
                        )
                        if (spot != null) DropdownMenuItem(
                            text = { Text("Put the bar back under the apps") },
                            onClick = { menuFor = null; onMove(null) },
                        ) else DropdownMenuItem(
                            text = { Text("Hold and drag the bar to move it") },
                            onClick = {},
                            enabled = false,
                        )
                    }
                }
            }
        }
    }
}

/** True when the finger lifts, false when it moves past [slop] or goes away. */
private suspend fun AwaitPointerEventScope.upOrMoved(id: PointerId, start: Offset, slop: Float): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return false
        if (!change.pressed) { change.consume(); return true }
        if ((change.position - start).getDistance() > slop) return false
    }
}
