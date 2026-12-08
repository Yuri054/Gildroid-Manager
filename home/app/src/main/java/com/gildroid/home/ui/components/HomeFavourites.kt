package com.gildroid.home.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.gildroid.home.data.Favourites
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The favourites in the middle of the home screen, one per line: icons and names, or
 * names alone ([iconSize] null), centred. Tap to open; hold for the menu; hold and move
 * to drag one, then let go between lines to move it there, or over another line to
 * group them.
 */
@Composable
fun HomeFavourites(
    items: List<ShownFavourite>,
    iconSize: androidx.compose.ui.unit.Dp?,
    labelStyle: TextStyle,
    settings: Settings,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onOpenGroup: (String) -> Unit,
    /** Whether one is held: the home screen's swipes leave it alone meanwhile. */
    onHeld: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val centred = iconSize == null
    // Every line the same height, from the text (which follows the font size setting) or the icon.
    val lineH = with(density) {
        val text = labelStyle.lineHeight.toDp() + 16.dp
        maxOf(text, (iconSize ?: 0.dp) + 14.dp).toPx()
    }
    val bounds = remember { HashMap<String, ScreenBounds>() }
    // Each line's own extent, at rest, inside this list: only those take touches, so a
    // hold beside a name still opens the home screen's menu.
    val hitAreas = remember { HashMap<String, Rect>() }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var fingerY by remember { mutableStateOf(0f) }
    var grabY by remember { mutableStateOf(0f) }
    var dropAt by remember { mutableStateOf(0) }
    val open by rememberUpdatedState(onOpen)
    val openGroup by rememberUpdatedState(onOpenGroup)
    val held by rememberUpdatedState(onHeld)

    val dragged = dragId?.let { id -> items.firstOrNull { it.id == id } }
    val order = if (dragged == null) items else (items - dragged).toMutableList().apply { add(dropAt.coerceIn(0, size), dragged) }
    val latestOrder by rememberUpdatedState(order)
    val latestItems by rememberUpdatedState(items)

    // Held over the middle of another line (an app, or a group) groups with it; held
    // between lines for a moment, the others make room.
    // Judged by the middle of the dragged line, not the finger, with a target that
    // holds on a little once reached so it doesn't flicker.
    val lastGroup = remember { arrayOf<String?>(null) }
    var groupWith: String? = null
    var hovering: Int? = null
    if (dragged == null || order.isEmpty()) {
        lastGroup[0] = null
    } else {
        val held = fingerY - grabY + lineH / 2
        fun near(i: Int, reach: Float) = abs(held - (i * lineH + lineH / 2)) < lineH * reach
        val sticky = lastGroup[0]?.let { id -> order.indexOfFirst { it.id == id } }?.takeIf { it >= 0 && near(it, 0.5f) }
        val over = (held / lineH).toInt().coerceIn(0, order.lastIndex)
        val target = order[over]
        groupWith = when {
            dragged !is ShownFavourite.App -> null
            sticky != null -> order[sticky].id
            target.id != dragged.id && near(over, 0.34f) -> target.id
            else -> null
        }
        lastGroup[0] = groupWith
        hovering = if (groupWith != null) null else over
    }
    val latestGroupWith by rememberUpdatedState(groupWith)
    LaunchedEffect(hovering, dragId) {
        val h = hovering ?: return@LaunchedEffect
        delay(350)
        if (dragId != null) dropAt = h
    }

    fun drop() {
        val d = dragId ?: return
        val target = latestGroupWith
        if (target != null) {
            settings.updateDock { Favourites.group(it, d, target, "g" + System.currentTimeMillis()) }
        } else {
            val ids = latestOrder.map { it.id }
            settings.updateDock { Favourites.reorder(it, ids) }
        }
        dragId = null
    }

    Box(
        modifier
            .then(if (centred) Modifier.fillMaxWidth() else Modifier)
            .height(with(density) { (lineH * items.size).toDp() })
            .pointerInput(lineH) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val now = latestItems
                    val i = now.indexOfFirst { hitAreas[it.id]?.contains(down.position) == true }
                    if (i < 0) return@awaitEachGesture
                    // Ours, like a button's: the home screen's own long press leaves it alone.
                    down.consume()
                    val item = now[i]
                    val slop = viewConfiguration.touchSlop
                    val early = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                            if (!change.pressed) return@withTimeoutOrNull true
                            if (change.isConsumed || (change.position - down.position).getDistance() > slop) return@withTimeoutOrNull false
                        }
                        false
                    }
                    when (early) {
                        true -> {
                            when (item) {
                                is ShownFavourite.App -> open(item.app, bounds[item.id]?.rect())
                                is ShownFavourite.Group -> openGroup(item.id)
                            }
                            return@awaitEachGesture
                        }
                        false -> return@awaitEachGesture
                        null -> Unit
                    }
                    held(true)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuFor = item.id
                    var dragging = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        if (!dragging && (change.position - down.position).getDistance() > slop) {
                            dragging = true
                            menuFor = null
                            grabY = down.position.y - i * lineH
                            dropAt = i
                            dragId = item.id
                        }
                        if (dragging) fingerY = change.position.y
                    }
                    if (dragging) drop()
                    held(false)
                }
            },
    ) {
        order.forEachIndexed { index, item ->
            key(item.id) {
                val isDragged = item.id == dragId
                val restY by animateIntAsState((index * lineH).roundToInt(), label = "favourite")
                val y = if (isDragged) (fingerY - grabY).roundToInt() else restY
                val lift by animateFloatAsState(if (isDragged) 1.08f else 1f, label = "lift")
                val rowBounds = bounds.getOrPut(item.id) { ScreenBounds() }
                val highlighted = item.id == groupWith
                Box(
                    Modifier
                        .align(if (centred) Alignment.TopCenter else Alignment.TopStart)
                        .offset { IntOffset(0, y) }
                        .zIndex(if (isDragged) 1f else 0f)
                        .scale(lift)
                        .onPlaced { c ->
                            if (!isDragged && dragId == null) {
                                val b = c.boundsInParent()
                                hitAreas[item.id] = Rect(b.left, index * lineH, b.right, index * lineH + lineH)
                            }
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (highlighted) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                        .semantics(mergeDescendants = true) {
                            onClick(label = "Open") {
                                when (item) {
                                    is ShownFavourite.App -> open(item.app, rowBounds.rect())
                                    is ShownFavourite.Group -> openGroup(item.id)
                                }
                                true
                            }
                            customActions = listOf(CustomAccessibilityAction("Options") { menuFor = item.id; true })
                        },
                ) {
                    Row(
                        Modifier
                            .height(with(density) { lineH.toDp() })
                            .then(
                                if (iconSize != null) Modifier.padding(start = 4.dp, end = 12.dp)
                                else Modifier.padding(horizontal = 16.dp),
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val place = Modifier.onPlaced { rowBounds.coordinates = it }
                        if (iconSize != null) {
                            when (item) {
                                is ShownFavourite.App -> AppIconImage(item.app, iconSize, place)
                                is ShownFavourite.Group -> GroupIcon(item.apps, place, size = iconSize)
                            }
                        }
                        Text(
                            when (item) {
                                is ShownFavourite.App -> item.app.label
                                is ShownFavourite.Group -> item.group.name
                            },
                            style = labelStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (iconSize != null) Modifier.padding(start = 16.dp) else place,
                        )
                    }
                    if (menuFor == item.id) {
                        when (item) {
                            is ShownFavourite.App -> AppMenu(item.app, rowBounds, settings, inDrawer = false, onDismiss = { menuFor = null })
                            is ShownFavourite.Group -> DropdownMenu(
                                expanded = true,
                                onDismissRequest = { menuFor = null },
                                shape = RoundedCornerShape(20.dp),
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                    onClick = { menuFor = null; openGroup(item.id) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Ungroup") },
                                    leadingIcon = { Icon(Icons.Outlined.FolderOff, contentDescription = null) },
                                    onClick = { menuFor = null; settings.updateDock { Favourites.ungroup(it, item.id) } },
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove from home screen") },
                                    leadingIcon = { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = null) },
                                    onClick = {
                                        menuFor = null
                                        settings.updateDock { list -> list.filterNot { it.id == item.id } }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
