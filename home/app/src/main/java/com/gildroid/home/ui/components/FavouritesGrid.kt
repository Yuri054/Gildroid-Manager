package com.gildroid.home.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.gildroid.home.data.Favourite
import com.gildroid.home.data.Favourites
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** A drawer favourite as shown: an installed app, or a group with its installed apps. */
sealed interface ShownFavourite {
    val id: String

    class App(val app: LaunchableApp) : ShownFavourite {
        override val id: String get() = app.key
    }

    class Group(val group: Favourite.Group, val apps: List<LaunchableApp>) : ShownFavourite {
        override val id: String get() = group.id
    }
}

/** The favourites that can be shown from [list], with the apps in [byKey]. */
fun shownFavourites(list: List<Favourite>, byKey: Map<String, LaunchableApp>): List<ShownFavourite> =
    list.mapNotNull { f ->
        when (f) {
            is Favourite.App -> byKey[f.key]?.let { ShownFavourite.App(it) }
            is Favourite.Group -> f.keys.mapNotNull { byKey[it] }.takeIf { it.isNotEmpty() }?.let { ShownFavourite.Group(f, it) }
        }
    }

private val CellHeight = 100.dp
private val IconSize = 52.dp
// From the top of a cell to the middle of its icon: tile padding, then half the icon.
private val IconCentreY = 4.dp + 6.dp + IconSize / 2

/**
 * The drawer's favourites, in a grid of [columns]. Tap to open; hold for the menu;
 * hold and move to drag, and let go between favourites to move it there or on top
 * of another app or group to put them together.
 */
@Composable
fun FavouritesGrid(
    items: List<ShownFavourite>,
    columns: Int,
    settings: Settings,
    labelStyle: TextStyle,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onOpenGroup: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val bounds = remember { HashMap<String, ScreenBounds>() }
    var menuFor by remember { mutableStateOf<String?>(null) }
    // The favourite being dragged, where the finger is, and where the finger took hold of it.
    var dragId by remember { mutableStateOf<String?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    // Where the dragged favourite would go (shown by the others making room), and
    // what it's held over to group with.
    var dropAt by remember { mutableStateOf(0) }
    val open by rememberUpdatedState(onOpen)
    val openGroup by rememberUpdatedState(onOpenGroup)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellW = with(density) { (maxWidth / columns).toPx() }
        val cellH = with(density) { CellHeight.toPx() }
        val iconCentreY = with(density) { IconCentreY.toPx() }
        // How close the dragged icon must come to another's to group with it, and how far
        // it can then wander before it lets go: a generous target that doesn't flicker.
        val reachX = cellW * 0.34f
        val reachY = with(density) { (IconSize * 0.65f).toPx() }
        val rows = (items.size + columns - 1) / columns

        val dragged = dragId?.let { id -> items.firstOrNull { it.id == id } }
        // The order shown: while dragging, the dragged one at dropAt.
        val order = if (dragged == null) items else (items - dragged).toMutableList().apply {
            add(dropAt.coerceIn(0, size), dragged)
        }
        val latestOrder by rememberUpdatedState(order)
        val latestItems by rememberUpdatedState(items)

        fun slot(i: Int) = Offset((i % columns) * cellW, (i / columns) * cellH)
        fun cellAt(p: Offset, count: Int): Int? {
            if (p.x < 0 || p.y < 0) return null
            val col = (p.x / cellW).toInt().coerceIn(0, columns - 1)
            val row = (p.y / cellH).toInt()
            val i = row * columns + col
            return i.takeIf { it < count }
        }

        // Where the dragged icon is (not the finger, which may hold it by an edge): over
        // another icon, it groups with it; elsewhere in a cell, after a pause, it moves there.
        val lastGroup = remember { arrayOf<String?>(null) }
        var groupWith: String? = null
        var hovering: Int? = null
        if (dragged == null) {
            lastGroup[0] = null
        } else {
            val held = finger - grab + Offset(cellW / 2, iconCentreY)
            fun near(i: Int, scale: Float): Boolean {
                val c = slot(i) + Offset(cellW / 2, iconCentreY)
                return abs(held.x - c.x) < reachX * scale && abs(held.y - c.y) < reachY * scale
            }
            val sticky = lastGroup[0]?.let { id -> order.indexOfFirst { it.id == id } }?.takeIf { it >= 0 && near(it, 1.35f) }
            val overIndex = cellAt(held, order.size) ?: (order.size - 1).takeIf { held.y >= rows * cellH }
            val over = overIndex?.let { order[it] }
            groupWith = when {
                dragged !is ShownFavourite.App -> null
                sticky != null -> order[sticky].id
                over != null && overIndex != null && over.id != dragged.id && near(overIndex, 1f) -> over.id
                else -> null
            }
            lastGroup[0] = groupWith
            hovering = if (groupWith != null) null else overIndex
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
                settings.updateDrawerFavourites { Favourites.group(it, d, target, "g" + System.currentTimeMillis()) }
            } else {
                val ids = latestOrder.map { it.id }
                settings.updateDrawerFavourites { Favourites.reorder(it, ids) }
            }
            dragId = null
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(CellHeight * rows.coerceAtLeast(1))
                .pointerInput(columns, cellW) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val now = latestItems
                        val i = cellAt(down.position, now.size) ?: return@awaitEachGesture
                        val item = now[i]
                        val slop = viewConfiguration.touchSlop
                        // Before the long press: a tap opens it, a move leaves it to the list.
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
                        // Held: the menu, until the finger moves.
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuFor = item.id
                        var dragging = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            if (!dragging && (change.position - down.position).getDistance() > slop) {
                                dragging = true
                                menuFor = null
                                grab = down.position - slot(i)
                                dropAt = i
                                dragId = item.id
                            }
                            if (dragging) finger = change.position
                        }
                        if (dragging) drop()
                    }
                },
        ) {
            order.forEachIndexed { index, item ->
                key(item.id) {
                    val isDragged = item.id == dragId
                    val target = slot(index)
                    val animated by animateIntOffsetAsState(
                        IntOffset(target.x.roundToInt(), target.y.roundToInt()),
                        label = "favourite",
                    )
                    val at = if (isDragged) {
                        val p = finger - grab
                        IntOffset(p.x.roundToInt(), p.y.roundToInt())
                    } else animated
                    val lift by animateFloatAsState(if (isDragged) 1.1f else 1f, label = "lift")
                    val cellBounds = bounds.getOrPut(item.id) { ScreenBounds() }
                    Box(
                        Modifier
                            .offset { at }
                            .zIndex(if (isDragged) 1f else 0f)
                            .width(with(density) { cellW.toDp() })
                            .height(CellHeight)
                            .scale(lift)
                            .semantics(mergeDescendants = true) {
                                onClick(label = "Open") {
                                    when (item) {
                                        is ShownFavourite.App -> onOpen(item.app, cellBounds.rect())
                                        is ShownFavourite.Group -> onOpenGroup(item.id)
                                    }
                                    true
                                }
                                customActions = listOf(CustomAccessibilityAction("Options") { menuFor = item.id; true })
                            },
                    ) {
                        FavouriteCell(item, labelStyle, highlighted = item.id == groupWith, onIconPlaced = { cellBounds.coordinates = it })
                        if (menuFor == item.id) {
                            when (item) {
                                is ShownFavourite.App -> AppMenu(item.app, cellBounds, settings, inDrawer = true, onDismiss = { menuFor = null })
                                is ShownFavourite.Group -> DropdownMenu(
                                    expanded = true,
                                    onDismissRequest = { menuFor = null },
                                    shape = RoundedCornerShape(20.dp),
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                        onClick = { menuFor = null; onOpenGroup(item.id) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Ungroup") },
                                        leadingIcon = { Icon(Icons.Outlined.FolderOff, contentDescription = null) },
                                        onClick = {
                                            menuFor = null
                                            settings.updateDrawerFavourites { Favourites.ungroup(it, item.id) }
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
}

@Composable
private fun FavouriteCell(
    item: ShownFavourite,
    labelStyle: TextStyle,
    highlighted: Boolean,
    onIconPlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (highlighted) {
                Box(Modifier.size(IconSize + 14.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.25f)))
            }
            when (item) {
                is ShownFavourite.App -> AppIconImage(item.app, IconSize, Modifier.onPlaced(onIconPlaced))
                is ShownFavourite.Group -> GroupIcon(item.apps, Modifier.onPlaced(onIconPlaced))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when (item) {
                is ShownFavourite.App -> item.app.label
                is ShownFavourite.Group -> item.group.name
            },
            style = labelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    if (item is ShownFavourite.Group) contentDescription = "${item.group.name}, group of ${item.apps.size} apps"
                },
        )
    }
}

/** A group's icon: up to four of its apps' icons on a rounded square. */
@Composable
fun GroupIcon(apps: List<LaunchableApp>, modifier: Modifier = Modifier, size: Dp = IconSize) {
    val mini = (size - 12.dp) / 2
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            apps.take(4).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    pair.forEach { AppIconImage(it, mini) }
                    if (pair.size == 1) Spacer(Modifier.size(mini))
                }
            }
        }
    }
}
