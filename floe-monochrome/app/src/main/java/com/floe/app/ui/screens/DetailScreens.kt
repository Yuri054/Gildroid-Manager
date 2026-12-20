package com.floe.app.ui.screens

import com.floe.app.ui.components.datedWith
import androidx.activity.compose.BackHandler
import com.floe.app.ui.components.songPress
import com.floe.app.ui.components.AddToPlaylistDialog

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import com.floe.app.ui.components.PlayingBars
import androidx.compose.foundation.layout.RowScope
import com.floe.app.ui.components.isSource
import com.floe.app.ui.components.shelfTitleStyle
import androidx.compose.ui.graphics.lerp
import com.floe.app.ui.components.LikedCover
import com.floe.app.ui.components.BarHeightSlim
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.rememberModalBottomSheetState
import com.floe.app.ui.components.coverTint
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.Arrangement
import com.floe.app.ui.components.CompactButtonPadding
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.saveable.rememberSaveable
import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.ui.components.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.AlbumList
import com.floe.app.api.Song
import com.floe.app.api.StarKind
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.AlbumCard
import com.floe.app.ui.components.AlbumGrid
import com.floe.app.ui.components.ArtistCard
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.IconCover
import com.floe.app.ui.components.LibraryRow
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.PlayFab
import com.floe.app.ui.components.SectionHeader
import com.floe.app.ui.components.SheetAction
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Movie
import com.floe.app.ui.components.SongRow
import com.floe.app.ui.components.SongSheet
import com.floe.app.ui.components.coverGradient
import com.floe.app.ui.components.formatLength
import com.floe.app.ui.components.releaseText
import com.floe.app.ui.components.plural
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.components.shelf
import com.floe.app.ui.components.starred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * A page that scrolls under a see-through bar; the bar fills in, with [title], once the
 * header has scrolled away.
 */
@Composable
private fun ScrollPage(
    title: String,
    state: LazyListState = rememberLazyListState(),
    coverArt: String? = null,
    dock: Boolean = true,
    barActions: @Composable RowScope.() -> Unit = {},
    /** How far above the bar the header's foot is when the bar starts filling in, and over how far it fills. */
    barFadeFrom: Dp = 110.dp,
    barFadeOver: Dp = 50.dp,
    /** The item, by key, that stops under the bar once it reaches it, drawn again there by [pinned]. */
    pinnedKey: String? = null,
    pinned: (@Composable () -> Unit)? = null,
    /** A colour the filled bar runs from, strong at its top and fading down, as on Spotify's Liked Songs. */
    barWash: Color? = null,
    content: LazyListScope.() -> Unit,
) {
    if (LocalFloeStyle.current.layout.listHeader == "find") {
        MovingPage(title, state, coverArt, dock, barActions, barFadeFrom, barFadeOver, pinnedKey, pinned, barWash, content)
        return
    }
    val scrolled by remember { derivedStateOf { state.firstVisibleItemIndex > 0 } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current), content = content)
        BackBar(if (scrolled) title else "", transparent = !scrolled)
        // A long album or playlist: a bar to drag through it, below the top bar.
        val barTop = with(LocalDensity.current) { (androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(this) + 64.dp.roundToPx()).toFloat() }
        com.floe.app.ui.components.ListScroller(state, { barTop }, LocalBottomInset.current, hidden = { state.firstVisibleItemIndex == 0 })
    }
}

/** The play button of a page whose button docks under its top bar as you scroll. */
private class DockedPlay {
    var source by mutableStateOf<PlaySource?>(null)
    var enabled by mutableStateOf(false)
    var play by mutableStateOf<(Boolean) -> Unit>({})
    var end by mutableStateOf(14.dp)
    /** Whether the button has stopped under the bar, where the page draws it; until then its row does, so it moves (and stretches) with the page. */
    var docked by mutableStateOf<() -> Boolean>({ false })
    /** How big the button is drawn, as it shrinks reaching the bar. */
    var scale by mutableStateOf<() -> Float>({ 1f })
}

private val LocalDockedPlay = compositionLocalOf<DockedPlay?> { null }
private val LocalPageScroll = compositionLocalOf<LazyListState?> { null }

/**
 * Spotify never leaves its find field half shown: let go with less than half of it out and it
 * tucks away, more and it comes all the way down, in about 200ms (measured). Further down the
 * page stays where you leave it.
 */
@Composable
private fun SnapFind(scroll: LazyListState, findHeight: Int) {
    LaunchedEffect(scroll, findHeight) {
        if (findHeight <= 0) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { scroll.isScrollInProgress }.collect { moving ->
            if (moving || scroll.firstVisibleItemIndex != 0) return@collect
            val at = scroll.firstVisibleItemScrollOffset
            if (at in 1 until findHeight) {
                val to = if (at < findHeight / 2) 0 else findHeight
                scroll.animateScrollBy((to - at).toFloat(), androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
        }
    }
}

/**
 * A page that moves as it scrolls: the cover stays under the bar, shrinking and fading, the bar
 * fills in the cover's colour with the title as the page's own title passes under it, and the
 * play button stops under the bar.
 */
@Composable
private fun MovingPage(
    title: String,
    state: LazyListState,
    coverArt: String?,
    dock: Boolean,
    barActions: @Composable RowScope.() -> Unit,
    barFadeFrom: Dp,
    barFadeOver: Dp,
    pinnedKey: String?,
    pinned: (@Composable () -> Unit)?,
    barWash: Color?,
    content: LazyListScope.() -> Unit,
) {
    val app = LocalFloe.current
    val density = LocalDensity.current
    val dockedPlay = remember { DockedPlay() }
    val statusTop = WindowInsets.statusBars.getTop(density)
    val barBottom = statusTop + with(density) { BarHeightSlim.toPx() }
    val fadeFrom = with(density) { barFadeFrom.toPx() }
    val fadeOver = with(density) { barFadeOver.toPx() }
    val fabSize = with(density) { com.floe.app.ui.components.playFabSize().toPx() }
    // Docked, the button sits across the bar's lower edge, a little smaller.
    val dockAt = barBottom
    val shrinkOver = with(density) { 48.dp.toPx() }
    // How far the bar has filled in: as the bottom of the header, below the title, rises to it.
    val filled by remember(barBottom) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) 1f
            else {
                val header = state.layoutInfo.visibleItemsInfo.firstOrNull() ?: return@derivedStateOf 0f
                val bottom = header.size - state.firstVisibleItemScrollOffset
                ((barBottom + fadeFrom - bottom) / fadeOver).coerceIn(0f, 1f)
            }
        }
    }
    // Where the play button's middle is: with its row, until the row reaches the bar.
    val fabAt by remember(dockAt) {
        derivedStateOf {
            val row = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "actions" }
            when {
                row != null -> maxOf(row.offset + row.size / 2f, dockAt)
                state.firstVisibleItemIndex > 0 -> dockAt
                else -> null
            }
        }
    }
    // Whether the pinned item has reached the bar: it then stays there, under it, as on Spotify's
    // playlists (not its Liked songs, whose genres scroll away).
    val pinnedIndex = remember { intArrayOf(-1) }
    val pinnedNow by remember(barBottom, pinnedKey) {
        derivedStateOf {
            if (pinnedKey == null) return@derivedStateOf false
            val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == pinnedKey }
            if (item != null) {
                pinnedIndex[0] = item.index
                item.offset < barBottom
            } else pinnedIndex[0] >= 0 && state.firstVisibleItemIndex > pinnedIndex[0]
        }
    }
    val barColour = if (coverArt != null && com.floe.app.ui.theme.LocalFloeStyle.current.layout.listHeader == "find") {
        // Encore: the header's own deep colour, a shade darker, as Spotify's bar.
        androidx.compose.ui.graphics.lerp(com.floe.app.ui.components.coverHeaderTop(coverArt), MaterialTheme.colorScheme.surface, 0.15f)
    } else {
        val tint = if (coverArt != null) coverTint(coverArt, MaterialTheme.colorScheme.surface, strength = 1.2f) else MaterialTheme.colorScheme.tertiaryContainer
        androidx.compose.ui.graphics.lerp(tint, MaterialTheme.colorScheme.surface, 0.5f)
    }
    val surface = MaterialTheme.colorScheme.surface
    val barBrush = remember(barWash, barColour, surface) {
        if (barWash == null) androidx.compose.ui.graphics.SolidColor(barColour)
        else androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(
                androidx.compose.ui.graphics.lerp(surface, barWash, 0.6f),
                androidx.compose.ui.graphics.lerp(surface, barWash, 0.36f),
            ),
        )
    }
    val pinnedHeight = remember { mutableIntStateOf(0) }
    // The row draws the button until it stops under the bar, so pulling the page down past its
    // top stretches the button along with it; from there the page draws it, above the list.
    val toggleShuffleHere = shuffleToggle()
    val dockedNow: () -> Boolean = { fabAt.let { it != null && it <= dockAt + 0.5f } }
    val fabScale: () -> Float = {
        val y = fabAt
        val docking = if (y == null || toggleShuffleHere) 0f else ((dockAt + shrinkOver - y) / shrinkOver).coerceIn(0f, 1f)
        1f - docking / 7f
    }
    SideEffect {
        dockedPlay.docked = dockedNow
        dockedPlay.scale = fabScale
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDockedPlay provides dockedPlay.takeIf { dock }, LocalPageScroll provides state) {
            LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current), content = content)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(with(density) { barBottom.toDp() })
                .graphicsLayer { alpha = filled }
                .background(barBrush),
        )
        if (pinned != null && pinnedNow) {
            // On the page's own colour, as on Spotify, so the row stops under the bar with nothing
            // about it changing; the bar's tint stays above it.
            Box(
                Modifier
                    .onSizeChanged { pinnedHeight.intValue = it.height }
                    .fillMaxWidth()
                    .offset { IntOffset(0, barBottom.roundToInt()) }
                    .background(MaterialTheme.colorScheme.surface),
            ) { pinned() }
        }
        CompositionLocalProvider(
            com.floe.app.ui.components.LocalBarScrim provides true,
            com.floe.app.ui.components.LocalBarFilled provides { filled },
        ) {
            // The bar's menu fades out as it fills in, as on Spotify, leaving the corner to the
            // docked play button; with no button docking there (an artist), it stays in the bar.
            BackBar(title, transparent = true, titleAlpha = { filled }, centred = true, actions = {
                // It also eases 7dp toward the edge, as the back arrow does the other way.
                val shift = with(density) { 7.dp.toPx() }
                Row(Modifier.graphicsLayer { alpha = if (dock) 1f - filled else 1f; translationX = shift * filled }, verticalAlignment = Alignment.CenterVertically) { barActions() }
            })
        }
        val source = dockedPlay.source.takeIf { dock }
        if (source != null) {
            val playing = playingFrom(source)
            val toggleShuffle = shuffleToggle()
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = if (toggleShuffle) dockedPlay.end else 16.dp)
                    .offset { IntOffset(0, ((fabAt ?: -10_000f) - fabSize / 2).roundToInt()) }
                    .graphicsLayer {
                        alpha = if (dockedNow()) 1f else 0f
                        // Shrinks as it reaches the bar, from full size to six-sevenths; Encore's,
                        // as on Spotify, keeps its size.
                        val scale = fabScale()
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                if (dockedNow()) PlayFab(onClick = { if (playing) app.player.toggle() else dockedPlay.play(toggleShuffle && app.player.state.value.shuffle) }, playing = playing, enabled = dockedPlay.enabled)
            }
        }
        // A long album or playlist, as on Spotify: a bar to drag through it, from below the top
        // bar (and the tools stopped under it) down to the player.
        com.floe.app.ui.components.ListScroller(
            state,
            { barBottom + if (pinned != null && pinnedNow) pinnedHeight.intValue else 0 },
            LocalBottomInset.current,
            // Out of sight while the header shows: until the tools stop under the bar, or with
            // none, until the header has gone.
            hidden = { if (pinned != null) !pinnedNow else state.firstVisibleItemIndex == 0 },
        )
    }
}

/** The cover-coloured top of an album or playlist: the cover, then the name and who made it. */
@Composable
private fun CollectionHeader(
    coverArt: String?,
    title: String,
    details: String,
    by: String? = null,
    byCoverArt: String? = null,
    onBy: (() -> Unit)? = null,
    cover: (@Composable (Modifier) -> Unit)? = null,
    find: (@Composable () -> Unit)? = null,
    owner: String? = null,
) {
    val scroll = LocalPageScroll.current
    var findHeight by remember { mutableIntStateOf(0) }
    // How far the header has scrolled, or far enough when it has gone.
    fun scrolled(): Float = when {
        scroll == null -> 0f
        scroll.firstVisibleItemIndex == 0 -> scroll.firstVisibleItemScrollOffset.toFloat()
        else -> 100_000f
    }
    // Encore, measured against Spotify: with no find field, the cover starts just under the status
    // bar, between the round back and menu buttons, and is 69% of the width.
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    val tight = encore && find == null
    // Encore's playlists, measured against Spotify: a 35dp find field 62dp under the status bar,
    // then 41dp to the cover, 64.5% of the width. Scrolled past, the field and the room around it
    // go together, leaving the cover 21dp under the status bar.
    val tucked = encore && find != null
    // Spotify opens a playlist with its find field just out of sight above, the cover straight
    // under the bar, so the cover shrinks from the first move; pulling down brings the field back.
    if (tucked && scroll != null) {
        LaunchedEffect(findHeight) {
            if (findHeight > 0 && scroll.firstVisibleItemIndex == 0 && scroll.firstVisibleItemScrollOffset == 0) scroll.scrollToItem(0, findHeight)
        }
        SnapFind(scroll, findHeight)
    }
    Column(Modifier.fillMaxWidth().coverGradient(coverArt, below = if (encore) 40.dp else 0.dp).statusBarsPadding().padding(top = if (tight) 19.dp else if (tucked) 21.dp else 64.dp, bottom = if (tight) 15.dp else if (encore) 12.dp else 0.dp)) {
        if (find != null) {
            Box(
                Modifier
                    .onSizeChanged { findHeight = it.height }
                    .graphicsLayer { alpha = if (findHeight == 0) 1f else (1f - scrolled() / (findHeight * 0.7f)).coerceIn(0f, 1f) }
                    .padding(start = 16.dp, end = 16.dp, top = if (tucked) 41.dp else 0.dp, bottom = if (tucked) 41.dp else 20.dp),
            ) { find() }
        }
        val coverModifier = Modifier
            .align(Alignment.CenterHorizontally)
            .fillMaxWidth(if (tight) 0.69f else if (tucked) 0.645f else 0.62f)
            .widthIn(max = if (tight) 300.dp else 280.dp)
            .aspectRatio(1f)
            .then(
                if (scroll == null) Modifier
                else Modifier.graphicsLayer {
                    // Once the find field has gone, the cover stays under the bar and shrinks as fast
                    // as the page moves, so the name keeps its distance below it (measured against
                    // Spotify: 184px of scroll took 184px off the cover). Small, it fades out.
                    val pinned = (scrolled() - findHeight).coerceIn(0f, size.height * 2)
                    val s = (1f - pinned / size.height).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = pinned
                    scaleX = s
                    scaleY = s
                    alpha = ((s - 0.3f) / 0.35f).coerceIn(0f, 1f)
                },
            )
        if (cover != null) cover(coverModifier) else Cover(coverArt, null, coverModifier, shape = MaterialTheme.shapes.small)
        // Spotify's playlists bring the name 8dp closer to the cover than its albums do.
        Spacer(Modifier.height(if (tucked) 14.dp else if (encore) 22.dp else 18.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (!by.isNullOrEmpty() && owner != null) {
            Text(
                by,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp),
            )
        } else if (!by.isNullOrEmpty()) {
            // Measured against Spotify's albums: the artist's picture 31px under the name's
            // baseline, the "Album" line 68px under the picture's top, and 15dp on to the actions.
            Row(
                Modifier
                    .padding(top = if (tight) 10.33.dp else 8.dp, start = 16.dp, end = 16.dp)
                    .then(if (onBy != null) Modifier.clickable(onClick = onBy) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (byCoverArt != null) {
                    Cover(byCoverArt, if (encore) 20.dp else 22.dp, shape = CircleShape)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    by,
                    style = if (encore) MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp) else MaterialTheme.typography.titleSmall,
                    fontWeight = if (encore) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!owner.isNullOrEmpty()) {
            // Who made it, with their initial.
            Row(Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Text(owner.first().uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(8.dp))
                Text(owner, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(
            details,
            style = if (encore) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = if (tight) 15.33.dp else if (encore) 13.dp else 4.dp, start = 16.dp, end = 16.dp),
        )
    }
}

/** A field to find within a list, on a pane of light over the page's colour. */
@Composable
private fun FindField(query: String, onQuery: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().height(if (LocalFloeStyle.current.layout.listHeader == "find") 35.dp else 40.dp).clip(MaterialTheme.shapes.small).background(Color.White.copy(alpha = if (LocalFloeStyle.current.layout.listHeader == "find") 0.09f else 0.14f)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            androidx.compose.foundation.text.BasicTextField(
                query, onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface, fontWeight = FontWeight.SemiBold),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.onSurface),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(20.dp).clickable { onQuery("") })
        }
    }
}

/** Whether a song has [query] in its title, artist or album. */
private fun matches(song: Song, query: String): Boolean {
    val q = query.trim()
    return q.isEmpty() || listOf(song.title, song.artist, song.album).any { it.contains(q, ignoreCase = true) }
}

/** Like [Loaded], with a way back while it loads or if it fails. */
@Composable
private fun <T> PageLoaded(loader: com.floe.app.ui.components.Loader<T>, content: @Composable (T) -> Unit) {
    if (loader.value == null) {
        Column(Modifier.fillMaxSize()) {
            BackBar("")
            Loaded(loader, Modifier.weight(1f), content = content)
        }
    } else {
        Loaded(loader, Modifier, content = content)
    }
}

/** Whether the player is playing what [source] names right now. */
@Composable
private fun playingFrom(source: PlaySource): Boolean {
    val state by LocalFloe.current.player.state.collectAsState()
    return state.playing && state.source == source
}

/** Star, menu, then shuffle and the big play button at the end. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun Actions(
    app: FloeApp,
    songs: List<Song>,
    source: PlaySource,
    leading: @Composable () -> Unit = {},
    play: (shuffle: Boolean) -> Unit = { app.player.play(songs, shuffle = it, source = source) },
    enabled: Boolean = songs.isNotEmpty(),
    /** How far Play sits from the edge on Encore: 14dp on albums, 20dp on playlists, as on Spotify. */
    end: Dp = 14.dp,
) {
    val playing = playingFrom(source)
    val toggle = shuffleToggle()
    val shuffleOn = app.player.state.collectAsState().value.shuffle
    // As on Spotify, no ripple circle on these buttons: shuffle has its own push, the plus its
    // fold, and Share nothing at all.
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) {
    Row(
        // Encore, measured against Spotify: Play 14dp from the edge, shuffle's centre 50dp from Play's.
        Modifier.fillMaxWidth().then(
            // Encore: a 40dp row, its buttons spilling over, so the songs start where Spotify's do.
            if (toggle) Modifier.padding(start = 8.dp, end = end).height(40.dp) else Modifier.padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.weight(1f))
        if (toggle) {
            // Shuffle is a switch, as in the player: on, Play starts somewhere random and keeps shuffling.
            // Toggling: the arrows dip and spring back as their new colour flows through, and the dot
            // pops in under them (or shrinks away).
            val press = remember { androidx.compose.animation.core.Animatable(1f) }
            val scope = rememberCoroutineScope()
            val dot by androidx.compose.animation.core.animateFloatAsState(
                if (shuffleOn) 1f else 0f,
                if (shuffleOn) androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f) else androidx.compose.animation.core.tween(150),
                label = "shuffle-dot",
            )
            IconButton(onClick = {
                app.player.setShuffle(!shuffleOn)
                scope.launch {
                    press.animateTo(0.82f, androidx.compose.animation.core.tween(90))
                    press.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 600f))
                }
            }) {
                // Measured against Spotify: the arrows 22dp across in a 1.7dp line, and while on, a
                // dot 5dp under them.
                Box(contentAlignment = Alignment.Center) {
                    com.floe.app.ui.components.FlowingShuffleIcon(
                        on = shuffleOn,
                        onColor = MaterialTheme.colorScheme.primary,
                        offColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        contentDescription = if (shuffleOn) "Turn shuffle off" else "Turn shuffle on",
                        modifier = Modifier.size(28.dp).graphicsLayer { scaleX = press.value; scaleY = press.value },
                    )
                    if (dot > 0.01f) Box(
                        Modifier.align(Alignment.BottomCenter).offset(y = 5.dp).size(4.dp)
                            .graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot.coerceIn(0f, 1f) }
                            .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        } else IconButton(onClick = { play(true) }, enabled = enabled) {
            Icon(com.floe.app.ui.components.FloeIcons.Shuffle, contentDescription = "Shuffle", modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(if (toggle) 2.dp else 8.dp))
        val dock = LocalDockedPlay.current
        if (dock != null) {
            // The page draws the button, so it can stop under the bar.
            SideEffect {
                dock.source = source
                dock.enabled = enabled
                dock.play = play
                dock.end = end
            }
            Box(Modifier.size(com.floe.app.ui.components.playFabSize()), contentAlignment = Alignment.Center) {
                Box(Modifier.graphicsLayer { val k = dock.scale(); scaleX = k; scaleY = k; alpha = if (dock.docked()) 0f else 1f }) {
                    PlayFab(onClick = { if (playing) app.player.toggle() else play(toggle && shuffleOn) }, playing = playing, enabled = enabled)
                }
            }
        } else {
            PlayFab(onClick = { if (playing) app.player.toggle() else play(toggle && shuffleOn) }, playing = playing, enabled = enabled)
        }
    }
    }
}

/** Whether the shuffle button beside Play is a switch (Encore's pages) rather than "play shuffled". */
@Composable
internal fun shuffleToggle(): Boolean = LocalFloeStyle.current.layout.listHeader == "find"

@Composable
private fun StarButton(isStarred: Boolean, what: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            if (isStarred) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = if (isStarred) "Unlike the $what" else "Like the $what",
            tint = if (isStarred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** An album, with more by its artist and the artist's picture as their own server gives it. */
private class AlbumPage(val album: Album, val songs: List<Song>, val more: List<Album>, val artistCover: String? = null)

@Composable
fun AlbumScreen(id: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    // Music from Monochrome opens here too, fetched from its API rather than the server.
    val mono = com.floe.app.api.Monochrome.isAlbum(id)
    val loader = rememberLoader(id) {
        if (mono) {
            val detail = com.floe.app.api.Monochrome.release(id)
            val artist = detail.album.artistId?.let { a -> runCatching { com.floe.app.api.Monochrome.artist(a) }.getOrNull() }
            val more = artist?.detail?.albums?.filter { it.id != id && !it.name.trim().equals(detail.album.name.trim(), ignoreCase = true) }.orEmpty()
            AlbumPage(detail.album, detail.songs, more, artist?.detail?.artist?.coverArt)
        } else {
            val api = app.api ?: error("Not signed in.")
            val detail = api.album(id)
            val artist = detail.album.artistId?.let { a -> runCatching { api.artist(a) }.getOrNull() }
            val more = artist?.albums?.filter { it.id != id && !it.name.trim().equals(detail.album.name.trim(), ignoreCase = true) }.orEmpty()
            AlbumPage(detail.album, detail.songs, more, artist?.artist?.coverArt)
        }
    }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var genreEdit by remember { mutableStateOf(false) }
    val hiddenAlbums by app.library.hidden.collectAsState()
    // Monochrome gives no album genres; with Floe genres on, its album gets the same Last.fm
    // and Deezer look-up the rest of the library gets. The page shows first, then fills in.
    LaunchedEffect(id, loader.value?.album?.id) {
        if (!mono || !app.settings.floeGenres.value) return@LaunchedEffect
        val album = loader.value?.album ?: return@LaunchedEffect
        if (com.floe.app.api.FloeGenres.set(album.id)) return@LaunchedEffect
        if (runCatching { app.genreTagger.tag(album) }.getOrNull() != null) loader.reload()
    }
    PageLoaded(loader) { page ->
        com.floe.app.api.Renames.version.collectAsState().value
        val named = page.album.copy(name = com.floe.app.api.Renames.album(page.album.id, page.album.name))
        // A Bandcamp album comes without a date: one found elsewhere stands in.
        val found = com.floe.app.ui.components.rememberFoundDates(listOf(named))
        val album = named.datedWith(found)
        val songs = page.songs
        val discs = songs.mapNotNull { it.disc }.distinct()
        val source = PlaySource("Album", album.name)
        val encore = shuffleToggle()
        val extra by app.settings.extraDetails.collectAsState()
        // Encore: the album's menu sits in the bar, in a round button, as on Spotify.
        ScrollPage(album.name, coverArt = album.coverArt, barActions = { if (encore) com.floe.app.ui.components.BarButton(Icons.Rounded.MoreVert, "More for the album") { menu = true } }) {
            item(key = "header") {
                CollectionHeader(
                    album.coverArt, album.name,
                    listOfNotNull(if (encore) releaseNoun(album) else "Album", com.floe.app.ui.components.releaseShort(album.releaseDate, album.year), album.genre?.takeIf { extra }).joinToString(if (encore) " • " else " · "),
                    by = album.artist,
                    byCoverArt = page.artistCover ?: album.artistId?.takeUnless { com.floe.app.api.Monochrome.isId(it) }?.let(com.floe.app.api.ServerLinks::artistCover),
                    onBy = album.artistId?.let { a -> { nav.artist(a) } },
                )
            }
            item(key = "actions") {
                val isStarred = starred(album.id, album.starred)
                Actions(app, songs, source, leading = {
                    if (encore) {
                        // Encore, as on Spotify: the cover as a small card, then a plus in a ring that
                        // saves it to Your Library and turns to a filled tick. Monochrome's own
                        // likes, downloads and shares are kept by Floe on the phone too.
                        Spacer(Modifier.width(8.dp))
                        // Spotify sits the card 4dp above the buttons' middle line.
                        com.floe.app.ui.components.PreviewCard(listOf(album.coverArt) + songs.map { it.coverArt }, Modifier.offset(y = (-4.33).dp).clip(RoundedCornerShape(5.dp)).clickable { nav.albumPreview(album.id) })
                        Spacer(Modifier.width(16.dp))
                        IconButton(onClick = {
                            app.setStarred(album.id, StarKind.ALBUM, !isStarred, album = album)
                            app.say(if (isStarred) "Removed from Your Library" else "Added to Your Library")
                        }) { com.floe.app.ui.components.PlusCheck(isStarred, size = 22.dp, contentDescription = if (isStarred) "Remove from Your Library" else "Add to Your Library") }
                        // Measured against Spotify: the download ring's centre 48dp after the plus's.
                        com.floe.app.ui.components.DownloadButton("album:${album.id}", songs, title = album.name, cover = album.coverArt)
                        // Then Share, as on Spotify, another 48dp along.
                        val shareContext = androidx.compose.ui.platform.LocalContext.current
                        IconButton(onClick = { com.floe.app.ui.components.shareAlbum(app, shareContext, album) }) {
                            Icon(com.floe.app.ui.components.FloeIcons.Share, contentDescription = "Share", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        StarButton(isStarred, "album") { app.setStarred(album.id, StarKind.ALBUM, !isStarred, album = album) }
                        IconButton(onClick = { menu = true }) { com.floe.app.ui.components.MoreDots("More for the album") }
                        com.floe.app.ui.components.DownloadButton("album:${album.id}", songs, title = album.name, cover = album.coverArt)
                    }
                })
            }
            // Spotify's first song starts 3dp further below the buttons (its own item, so Play stays
            // in the middle of the actions row).
            if (encore) item(key = "actions-gap") { Spacer(Modifier.height(3.dp)) }
            var lastDisc: Int? = null
            songs.forEachIndexed { i, song ->
                if (discs.size > 1 && song.disc != lastDisc) {
                    lastDisc = song.disc
                    item(key = "disc-${song.disc}-$i") { SectionHeader("Disc ${song.disc}") }
                }
                item(key = "song-$i-${song.id}") {
                    SongRow(song, onClick = { app.player.play(songs, i, source = source) }, showAlbum = false, showCover = false, showSaved = true, flash = true)
                }
            }
            if (songs.isEmpty()) item { Empty("No songs", "This album has no songs on the server.") }
            item(key = "footer") {
                // The full release date, when the server has it, over the count and length (classic look).
                // Encore, measured against Spotify: "3 songs • 8 min" in white at 16sp, its capitals
                // 46dp under the last song's artist line.
                Column(Modifier.padding(start = 16.dp, top = if (encore) 14.dp else 16.dp)) {
                    val released = releaseText(album.releaseDate, album.year)
                    // Encore has it in the header now, as Spotify does, so only the classic look repeats it here.
                    if (!encore && released != null && (extra || album.releaseDate?.contains('-') == true)) {
                        Text(released, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text(
                        listOf(plural(songs.size, "song"), formatLength(songs.sumOf { it.duration })).joinToString(if (encore) " • " else " · "),
                        style = if (encore) MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp) else MaterialTheme.typography.bodyMedium,
                        color = if (encore) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (page.more.isNotEmpty() && encore) {
                // Encore, measured against Spotify: the heading with Show all at its end, then
                // cards two to a screen (156dp on a 360dp phone) 13dp under it, each with its
                // name on up to two lines and "2011 • Album" under it.
                val showAll = album.artistId?.let { a -> { nav.releases(a) } }
                item(key = "more-h") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 25.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("More by ${album.artist}", style = shelfTitleStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (showAll != null) {
                            Text(
                                "Show all",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp).clickable(interactionSource = null, indication = null, onClick = showAll),
                            )
                        }
                    }
                }
                item(key = "more-r") {
                    val found = com.floe.app.ui.components.rememberFoundDates(page.more)
                    val width = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 48.dp) / 2
                    androidx.compose.foundation.lazy.LazyRow(
                        Modifier.padding(top = 13.dp, bottom = 15.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(page.more, key = { it.id }) { a -> MoreByCard(a.datedWith(found), width) }
                    }
                }
            } else if (page.more.isNotEmpty()) {
                shelf("more", "More by ${album.artist}", onShowAll = album.artistId?.let { a -> { nav.artist(a) } }) {
                    items(page.more, key = { it.id }) { AlbumCard(it, width = com.floe.app.ui.components.shelfCardWidth()) }
                }
            }
            // Quietly, at the very end: which of your servers the album comes from, once you have more than one.
            if (!mono && app.settings.otherServers.value.isNotEmpty()) {
                val from = serverName(app.settings, com.floe.app.api.ServerLinks.keyOf(album.id).ifEmpty { com.floe.app.data.HOME })
                if (from != null) item(key = "source") {
                    Text(
                        "From $from",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
                    )
                }
            }
        }
        if (menu) {
            val context = androidx.compose.ui.platform.LocalContext.current
            // A background video for the whole album, behind the player for each of its songs.
            val canvasKey = com.floe.app.data.Canvases.albumKey(album.id)
            com.floe.app.data.Canvases.version.collectAsState().value
            val albumCanvasActions = if (!app.settings.canvas.collectAsState().value) emptyList() else {
                val has = com.floe.app.data.Canvases.has(context, canvasKey)
                listOfNotNull(
                    SheetAction(if (has) "Change background video" else "Add background video", Icons.Outlined.Movie) { com.floe.app.data.Canvases.request.value = canvasKey },
                    if (has) SheetAction("Remove background video", Icons.Outlined.Movie) { com.floe.app.data.Canvases.remove(context, canvasKey); app.say("Background video removed") } else null,
                )
            }
            SongSheet(
                songs, title = album.name, subtitle = album.artist, coverArt = album.coverArt, onDismiss = { menu = false }, album = album,
                extraActions = listOf(
                    SheetAction("Share", Icons.Outlined.Share) { com.floe.app.ui.components.shareAlbum(app, context, album) },
                    SheetAction("Change the cover", Icons.Outlined.Image) { nav.artwork("album", album.id) },
                    SheetAction("Rename", Icons.Outlined.Edit) { renaming = true },
                    // With Floe genres on, an album's genre can be set by hand, on this phone only.
                    if (app.settings.floeGenres.value) SheetAction("Set genre", Icons.Outlined.Edit) { genreEdit = true } else null,
                    // Hiding is a server-library filter; Monochrome albums aren't in it.
                    if (!mono) {
                        if (album.id in hiddenAlbums) SheetAction("Unhide album", Icons.Outlined.Visibility) { app.hideAlbum(album, hide = false) }
                        else SheetAction("Hide album", Icons.Outlined.VisibilityOff) { app.hideAlbum(album) }
                    } else null,
                ).filterNotNull() + albumCanvasActions,
            )
        }
        if (genreEdit) {
            com.floe.app.ui.components.RenameDialog("Album genre", album.genre.orEmpty(), com.floe.app.api.FloeGenres.set(album.id), onDismiss = { genreEdit = false }) { g ->
                com.floe.app.api.FloeGenres.set(album, g)
                app.refreshApi()
                genreEdit = false
                loader.reload()
            }
        }
        if (renaming) {
            com.floe.app.ui.components.RenameDialog("Rename album", album.name, com.floe.app.api.Renames.albumRenamed(album.id), onDismiss = { renaming = false }) { name ->
                com.floe.app.api.Renames.renameAlbum(album.id, album.name, name)
                renaming = false
                loader.reload()
            }
        }
    }
}

private class ArtistExtras(
    val popular: List<Song>,
    val similar: List<com.floe.app.api.Artist>,
    val info: com.floe.app.api.ArtistInfo?,
    val counts: com.floe.app.api.GlobalCounts? = null,
)

/**
 * A server artist's releases with Monochrome on: Monochrome's releases of the artist with the
 * same name are added where the server doesn't have them, or, with Monochrome above the
 * artist's server in Settings > Servers, shown in place of the server's copies. Not while
 * reading from the phone alone, so the page still opens at once.
 */
internal suspend fun withMonochromeReleases(app: FloeApp, detail: com.floe.app.api.ArtistDetail): com.floe.app.api.ArtistDetail {
    if (!app.settings.monochrome.value) return detail
    if (kotlinx.coroutines.currentCoroutineContext()[com.floe.app.api.FromPhoneOnly.Key] != null) return detail
    val mc = com.floe.app.api.Monochrome
    val theirs = runCatching { mc.findArtist(detail.artist.name)?.let { mc.artist(it.id).detail.albums } }.getOrNull()
    if (theirs.isNullOrEmpty()) return detail
    val hidden = app.library.hidden.value.values.map { Album(it.id, it.name, it.artist) }
    val serverFirst = app.settings.aboveMonochrome(com.floe.app.api.ServerLinks.keyOf(detail.artist.id))
    val albums = if (serverFirst) {
        val have = com.floe.app.api.Monochrome.ServerLibrary(albums = detail.albums + hidden)
        detail.albums + theirs.filterNot { have.hasAlbum(it) }
    } else {
        val monoHas = com.floe.app.api.Monochrome.ServerLibrary(albums = theirs, keep = { true })
        val shown = com.floe.app.api.Monochrome.ServerLibrary(albums = hidden)
        theirs.filterNot { shown.hasAlbum(it) } + detail.albums.filterNot { monoHas.hasAlbum(it) }
    }
    return com.floe.app.api.ArtistDetail(detail.artist, albums)
}

/**
 * A server artist's Popular and Fans also like with Monochrome on: Monochrome's popular songs of
 * the artist with the same name join the server's (each song once, from whichever source comes
 * first in Settings > Servers), ranked by plays around the world where they're known; and its
 * similar artists stand in when the server has none.
 */
private suspend fun withMonochromeExtras(app: FloeApp, id: String, name: String, own: ArtistExtras): ArtistExtras {
    val mc = com.floe.app.api.Monochrome
    val them = runCatching { mc.findArtist(name) }.getOrNull() ?: return own
    val page = runCatching { mc.artist(them.id) }.getOrNull() ?: return own
    val theirs = runCatching { monochromePopular(app, them.id, name, page.detail.albums) }.getOrNull() ?: return own
    fun key(s: Song) = com.floe.app.api.PlayCounts.key(s.title).ifEmpty { s.id }
    val serverFirst = app.settings.aboveMonochrome(com.floe.app.api.ServerLinks.keyOf(id))
    val pool = (if (serverFirst) own.popular + theirs.popular else theirs.popular + own.popular).distinctBy(::key)
    // Plays by song title, from both lookups.
    val plays = HashMap<String, Long>()
    for ((list, counts) in listOf(own.popular to own.counts, theirs.popular to theirs.counts)) {
        list.forEach { s -> counts?.songs?.get(s.id)?.let { n -> plays[key(s)] = maxOf(plays[key(s)] ?: 0L, n) } }
    }
    val ranked = if (plays.isEmpty()) pool.take(10)
        else (pool.filter { key(it) in plays }.sortedByDescending { plays[key(it)] } + pool.filter { key(it) !in plays }).take(10)
    val counts = own.counts?.takeIf { (it.listeners ?: 0L) > 0L } ?: theirs.counts
    return ArtistExtras(
        ranked,
        own.similar.ifEmpty { theirs.similar },
        own.info ?: monochromeInfo(name, theirs.similar, page.bio),
        counts,
    )
}

private class ArtistPage(
    val detail: com.floe.app.api.ArtistDetail,
    val popular: List<Song>,
    val similar: List<com.floe.app.api.Artist>,
    val info: com.floe.app.api.ArtistInfo?,
)

/**
 * A Monochrome artist's Popular, made as a server artist's is. Monochrome lists only a few top
 * songs, often from compilations or remasters ("Peace Sells - 2004 Remaster" on a hits album),
 * with no album name, so: its top songs and a search for the artist are pooled; each song is
 * kept once, in its own album's version where there is one (else the original, unremastered,
 * earliest); album names and covers are filled in from their releases; and with online play
 * counts on, they're ranked by how often they're played around the world, which also gives
 * the artist's listeners.
 */
private suspend fun monochromePopular(app: FloeApp, id: String, name: String, albums: List<Album>): ArtistExtras = coroutineScope {
    val mc = com.floe.app.api.Monochrome
    val page = async { runCatching { mc.artist(id) }.getOrNull() }
    val searched = async { runCatching { mc.artistSongs(id, name) }.getOrDefault(emptyList()) }
    val similar = async { monochromeSimilar(app, id, name) }
    val byId = albums.associateBy { it.id }
    // Their own albums, singles and EPs: not compilations.
    val own = albums.filterNot { it.compilation }.map { it.id }.toSet()
    fun filled(s: Song): Song {
        val a = s.albumId?.let(byId::get) ?: return s
        return s.copy(album = s.album.ifBlank { a.name }, year = s.year ?: a.year)
    }
    fun key(s: Song) = com.floe.app.api.PlayCounts.key(s.title).ifEmpty { s.id }
    val topSongs = page.await()?.topSongs.orEmpty()
    val firstPool = (topSongs + searched.await()).map(::filled)
    // A top song found only on a compilation or as a remaster: look for its album version.
    val wanting = firstPool.distinctBy(::key).take(10).filter { s ->
        firstPool.none { key(it) == key(s) && it.albumId in own && !remastered(it) }
    }
    val more = wanting.map { s ->
        async { runCatching { mc.artistSongs(id, name, "$name ${com.floe.app.api.LyricsSources.bareTitle(s.title)}") }.getOrDefault(emptyList()) }
    }.flatMap { it.await() }.map(::filled)
    val all = firstPool + more
    val order = all.map(::key).distinct()
    val pool = all.groupBy(::key).values.map { same ->
        same.withIndex().minWith(
            compareBy<IndexedValue<Song>>(
                { if (it.value.albumId in own) 0 else 1 },
                { if (remastered(it.value)) 1 else 0 },
                { it.value.year ?: 9999 },
                { it.index },
            ),
        ).value
    }.sortedBy { order.indexOf(key(it)) }
    val counts = runCatching { app.globalCounts.of(id, name, pool, null) }.getOrNull()
    val ranked = if (counts == null || counts.songs.isEmpty()) pool.take(10)
        else {
            val counted = pool.filter { counts.songs[it.id] != null }.sortedByDescending { counts.songs[it.id] }
            val have = counted.map(::key).toSet()
            (counted + pool.filter { key(it) !in have }).take(10)
        }
    ArtistExtras(ranked, similar.await(), monochromeInfo(name, bio = page.await()?.bio), counts)
}

/**
 * Fans also like, for a Monochrome artist: Deezer's related artists found on Monochrome
 * ([com.floe.app.api.Monochrome.similar]), each swapped for your server's artist of that name
 * when you have them, so their page is your own.
 */
private suspend fun monochromeSimilar(app: FloeApp, id: String, name: String): List<com.floe.app.api.Artist> = coroutineScope {
    val found = runCatching { com.floe.app.api.Monochrome.similar(id, name) }.getOrDefault(emptyList())
    val api = app.api ?: return@coroutineScope found
    found.map { a ->
        async {
            val want = com.floe.app.api.ArtworkSources.plainName(a.name)
            runCatching { api.search(a.name, artists = 3, albums = 0, songs = 0).artists }.getOrNull()
                ?.firstOrNull { com.floe.app.api.ArtworkSources.plainName(it.name) == want } ?: a
        }
    }.map { it.await() }.distinctBy { it.id }
}

/**
 * What stands in for the server's artist info for a Monochrome artist: the biography Monochrome's
 * API gives, if any (otherwise the About card finds one on Last.fm, Wikipedia or Bandcamp by
 * name) and a Last.fm link.
 */
internal fun monochromeInfo(name: String, similar: List<com.floe.app.api.Artist> = emptyList(), bio: String? = null) =
    com.floe.app.api.ArtistInfo(
        biography = bio,
        lastFmUrl = "https://www.last.fm/music/" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20"),
        musicBrainzId = null,
        similar = similar,
    )

/** Whether [s] is a remastered or otherwise later version ("Peace Sells - 2004 Remaster"). */
private fun remastered(s: Song): Boolean = com.floe.app.api.LyricsSources.bareTitle(s.title) != s.title

@Composable
fun ArtistScreen(id: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    // Monochrome artists open here too, fetched from its API rather than the server.
    val mono = com.floe.app.api.Monochrome.isArtist(id)
    // The page shows once the artist and albums come; Popular and Similar artists (which the
    // server may look up on the internet) fill in after.
    val loader = rememberLoader(id) {
        if (mono) com.floe.app.api.Monochrome.artist(id).detail
        else {
            val api = app.api ?: error("Not signed in.")
            withMonochromeReleases(app, api.artist(id))
        }
    }
    val name = loader.value?.artist?.name
    val extras = rememberLoader(id, name) {
        if (name == null) return@rememberLoader ArtistExtras(emptyList(), emptyList(), null)
        if (mono) return@rememberLoader monochromePopular(app, id, name, loader.value?.albums.orEmpty())
        val api = app.api ?: error("Not signed in.")
        coroutineScope {
            val popular = async { runCatching { api.topSongs(name, 10) }.getOrDefault(emptyList()) }
            // The server's top songs may come without your likes on them: ask which songs you've liked.
            val liked = async { runCatching { api.starred().songs.map { it.id }.toSet() }.getOrNull() }
            val info = async { runCatching { api.artistInfo(id, 12) }.getOrNull() }
            val about = info.await()
            val likedIds = liked.await()
            fun liked(s: Song) = if (likedIds != null && s.id in likedIds && !s.starred) s.copy(starred = true) else s
            val songs = popular.await().map(::liked)
            // With online play counts on, every song of theirs you have is weighed, not just the
            // server's top songs (which may come from your own plays).
            val everything = if (!app.settings.globalCounts.value) emptyList()
                else runCatching { api.searchSongs(name, 500) }.getOrDefault(emptyList())
                    .filter { it.artistId == id || it.artist.equals(name, ignoreCase = true) }.map(::liked)
            // One of each song, the server's top songs first (so they're asked about first).
            val pool = (songs + everything).distinctBy { com.floe.app.api.PlayCounts.key(it.title).ifEmpty { it.id } }
            // How often they're played around the world, from Last.fm or ListenBrainz; the most
            // played go first, as on Spotify.
            val counts = runCatching { app.globalCounts.of(id, name, pool, about?.musicBrainzId) }.getOrNull()
            val ranked = if (counts == null || counts.songs.isEmpty()) songs
                else {
                    val counted = pool.filter { counts.songs[it.id] != null }.sortedByDescending { counts.songs[it.id] }
                    // Fewer than ten known: the server's top songs fill the rest.
                    val have = counted.map { com.floe.app.api.PlayCounts.key(it.title) }.toSet()
                    (counted + songs.filter { com.floe.app.api.PlayCounts.key(it.title) !in have }).take(10)
                }
            val own = ArtistExtras(ranked, about?.similar.orEmpty(), about, counts)
            if (app.settings.monochrome.value) withMonochromeExtras(app, id, name, own) else own
        }
    }
    PageLoaded(loader) { detail ->
        val page = ArtistPage(detail, extras.value?.popular.orEmpty(), extras.value?.similar.orEmpty(), extras.value?.info)
        val counts = extras.value?.counts
        val artist = page.detail.artist
        // Albums without a date (Bandcamp's) get one found elsewhere, so they sort into place.
        val found = com.floe.app.ui.components.rememberFoundDates(page.detail.albums)
        val albums = page.detail.albums.map { it.datedWith(found) }
            .sortedWith(compareByDescending<Album> { it.releaseDate ?: it.year?.toString() ?: "" }.thenBy { it.name })
        // With full discographies on: what Deezer has of theirs that your server doesn't, greyed.
        // Off for Monochrome's own artists, and while Monochrome is on.
        val worldOn by app.settings.worldDiscography.collectAsState()
        val monoOn by app.settings.monochrome.collectAsState()
        val world by androidx.compose.runtime.produceState<List<com.floe.app.api.WorldAlbum>?>(null, artist.name, worldOn, monoOn, mono) {
            value = if (!worldOn || monoOn || mono) null else runCatching { com.floe.app.api.WorldSearch.discography(artist.name) }.getOrNull()
        }
        val hiddenNow by app.library.hidden.collectAsState()
        val missing = remember(world, albums, hiddenNow) {
            // Hidden albums are yours too: they don't come back here as missing.
            val have = (albums.map { it.name } + hiddenNow.values.map { it.name }).map { com.floe.app.api.PlayCounts.key(it) }.toSet()
            world.orEmpty().filter { com.floe.app.api.PlayCounts.key(it.title).let { k -> k.isNotEmpty() && k !in have } }
        }
        var moreMissing by rememberSaveable(id) { mutableStateOf(false) }
        var openWorld by remember { mutableStateOf<com.floe.app.api.WorldAlbum?>(null) }
        openWorld?.let { com.floe.app.ui.components.WorldAlbumSheet(it) { openWorld = null } }
        val isStarred = starred(artist.id, artist.starred)
        val source = PlaySource("Artist", artist.name)
        val find = LocalFloeStyle.current.layout.listHeader == "find"
        var morePopular by rememberSaveable(id) { mutableStateOf(false) }
        // Encore, as on Spotify, shows a sixth song fading out under See more until it's tapped.
        val peek = find && !morePopular && page.popular.size > 5
        val popular = page.popular.take(if (find && morePopular) 10 else if (peek) 6 else 5)
        var photoMenu by remember { mutableStateOf(false) }
        var movingPhoto by remember { mutableStateOf(false) }
        val songTotal = albums.sumOf { it.songCount }
        // The artist's menu: in the bar on a moving page, or beside the star.
        val artistMenu: @Composable () -> Unit = {
            Box {
                // In the bar of a moving page, in a circle that fades as the bar fills.
                if (find) com.floe.app.ui.components.BarButton(Icons.Rounded.MoreVert, "More for the artist") { photoMenu = true }
                else IconButton(onClick = { photoMenu = true }) { com.floe.app.ui.components.MoreDots("More for the artist") }
                DropdownMenu(expanded = photoMenu, onDismissRequest = { photoMenu = false }) {
                    // For a Monochrome artist, the radio comes from Monochrome's recommendations.
                    DropdownMenuItem(
                        text = { Text("Go to artist radio") },
                        leadingIcon = { com.floe.app.ui.components.MenuGlyphIcon(com.floe.app.ui.components.MenuGlyph.RADIO) },
                        onClick = { photoMenu = false; com.floe.app.player.Radio.play(app, com.floe.app.player.Radio.of(artist)) },
                    )
                    // As Spotify's "Don't play this artist": kept out of radio, mixes and recommendations.
                    val blocked = com.floe.app.data.NotInterested.isArtist(artist.name)
                    DropdownMenuItem(
                        text = { Text(if (blocked) "Recommend this artist again" else "Don't recommend this artist") },
                        leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null) },
                        onClick = {
                            photoMenu = false
                            com.floe.app.data.NotInterested.setArtist(artist.name, !blocked)
                            app.say(if (blocked) "Floe can recommend ${artist.name} again" else "Got it. Floe won't pick ${artist.name} for you")
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Change the photo") },
                        leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                        onClick = { photoMenu = false; nav.artwork("artist", artist.id) },
                    )
                    // Encore cuts the photo off: drag it to show the part you want.
                    if (find) DropdownMenuItem(
                        text = { Text("Move the photo") },
                        leadingIcon = { Icon(Icons.Rounded.OpenWith, contentDescription = null) },
                        onClick = { photoMenu = false; movingPhoto = true },
                    )
                }
                // Here, beside the menu, so it opens however far down the page is.
                if (movingPhoto) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    remember { com.floe.app.ui.components.PhotoMoves.load(context) }
                    val photo = artist.coverArt ?: albums.firstOrNull()?.coverArt
                    val focus = com.floe.app.ui.components.rememberPhotoFocus(photo)
                    MovePhotoDialog(
                        photo, focus?.aspect, artistHeaderHeight(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp),
                        com.floe.app.ui.components.PhotoMoves.of(artist.id) ?: focus?.y,
                        onDismiss = { movingPhoto = false },
                        onSave = { y -> com.floe.app.ui.components.PhotoMoves.set(artist.id, y); movingPhoto = false },
                    )
                }
            }
        }
        ScrollPage(
            artist.name, coverArt = artist.coverArt, dock = !find, barActions = { if (find) artistMenu() },
            // The bar only fills in as the last of the photo goes under it, as on Spotify.
            barFadeFrom = 36.dp, barFadeOver = 36.dp,
        ) {
            item(key = "header") {
                // On Encore, as on Spotify, the photo stays put as the page slides up over it,
                // darkening into the bar's colour, while the name rides up with the page and fades.
                val scroll = LocalPageScroll.current
                val density = LocalDensity.current
                // Encore's is shorter, as on Spotify, so the photo is cut off below the face and
                // runs on under the page.
                val headerH = if (find) artistHeaderHeight(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp) else 320.dp
                val headerPx = with(density) { headerH.toPx() }
                val photo = artist.coverArt ?: albums.firstOrNull()?.coverArt
                val surface = MaterialTheme.colorScheme.surface
                val wash = androidx.compose.ui.graphics.lerp(coverTint(photo, surface, strength = 1.2f), surface, 0.5f)
                // The band under the photo: a fifth of the way from the page's colour to the
                // photo's, as dark and muted as Spotify's.
                val band = androidx.compose.ui.graphics.lerp(coverTint(photo, surface, strength = 1.2f), surface, 0.67f)
                fun moved(): Float =
                    if (find && scroll != null && scroll.firstVisibleItemIndex == 0) scroll.firstVisibleItemScrollOffset.toFloat() else 0f
                Box(Modifier.fillMaxWidth().height(headerH).then(if (find) Modifier else Modifier.clipToBounds())) {
                    if (find) {
                        // The photo is cut off at the header's foot, as Spotify's is, darkening
                        // into a band of its own colour that runs down into the page. It's
                        // shown whole across (as tall as its shape makes it), and moved up so its
                        // face sits in the header. Moved by hand (Move the photo), it stays where
                        // you put it.
                        val context = androidx.compose.ui.platform.LocalContext.current
                        remember { com.floe.app.ui.components.PhotoMoves.load(context) }
                        val focus = com.floe.app.ui.components.rememberPhotoFocus(photo)
                        val placed = com.floe.app.ui.components.PhotoMoves.of(artist.id)
                        val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
                        val photoH = artistPhotoHeight(width, focus?.aspect, headerH)
                        val target = with(density) { com.floe.app.ui.components.photoOffset(placed ?: focus?.y, photoH.toPx(), headerPx) }

                        val shift by androidx.compose.animation.core.animateFloatAsState(target, androidx.compose.animation.core.tween(350), label = "photo")
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(headerH)
                                .graphicsLayer { translationY = moved() }
                                .clipToBounds(),
                        ) {
                            Cover(
                                photo, null,
                                Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight(Alignment.Top, unbounded = true)
                                    .height(photoH)
                                    .graphicsLayer { translationY = shift },
                                shape = RectangleShape,
                            )
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.35f),
                                        0.3f to Color.Transparent,
                                    ),
                                ),
                            )
                            Box(Modifier.fillMaxSize().graphicsLayer { alpha = (moved() / (headerPx * 0.7f)).coerceIn(0f, 1f) }.background(wash))
                        }
                        // The photo darkens into its own colour towards the band, as on Spotify.
                        // This goes with the page, not the photo, so as the page slides up the
                        // photo fades into it instead of meeting an edge.
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(headerH * 0.65f)
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.35f to band.copy(alpha = 0.6f),
                                        1f to band.copy(alpha = 0.92f),
                                    ),
                                ),
                        )
                        // The page itself, from the header's foot down: the photo's colour, fading
                        // into the page's over about 80dp, as on Spotify.
                        Box(
                            Modifier
                                .offset(y = headerH)
                                .fillMaxWidth()
                                .wrapContentHeight(Alignment.Top, unbounded = true)
                                .height(720.dp)
                                .background(
                                    Brush.verticalGradient(
                                        0f to band,
                                        0.11f to surface,
                                    ),
                                ),
                        )
                    } else {
                        Cover(photo, null, Modifier.fillMaxSize(), shape = RectangleShape)
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.35f),
                                    0.35f to Color.Transparent,
                                    1f to MaterialTheme.colorScheme.surface,
                                ),
                            ),
                        )
                    }
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .graphicsLayer { alpha = 1f - ((moved() / headerPx - 0.55f) / 0.18f).coerceIn(0f, 1f) }
                            .padding(horizontal = 16.dp, vertical = if (find) 12.dp else 8.dp),
                    ) {
                        Text(
                            artist.name,
                            style = if (find) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displaySmall,
                            fontWeight = if (find) FontWeight.ExtraBold else FontWeight.Bold,
                            lineHeight = if (find) 50.sp else TextUnit.Unspecified,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // Encore, as on Spotify: a seal with a tick under the name.
                        if (find) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                            // The same pale mint badge as beside artists in search.
                            com.floe.app.ui.components.VerifiedBadge(size = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Verified by Floe", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }
            }
            if (find) item(key = "counts") {
                Text(
                    // As on Spotify, listeners alone when they're known (online play counts on);
                    // else what's on your server.
                    counts?.listeners?.takeIf { it > 0 }?.let { "%,d listeners".format(it).let { full -> if (it >= 100_000) "${shortCount(it)} listeners" else full } }
                        ?: listOfNotNull(plural(albums.size, "album"), songTotal.takeIf { it > 0 }?.let { plural(it, "song") }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Spaced as Spotify's: 13dp under the photo, 15dp above the play button.
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                )
            }
            item(key = "actions") {
                Actions(
                    app, emptyList(), source,
                    enabled = albums.isNotEmpty(),
                    play = { shuffle -> playArtist(app, albums.map { it.id }, shuffle, source) },
                    leading = {
                        if (find) {
                            Spacer(Modifier.width(8.dp))
                            com.floe.app.ui.components.PreviewCard(
                                albums.map { it.coverArt }.ifEmpty { listOf(artist.coverArt) },
                                Modifier.clip(RoundedCornerShape(5.dp)).clickable { nav.preview(artist.id) },
                            )
                            Spacer(Modifier.width(16.dp))
                            FollowButton(isStarred) { app.setStarred(artist.id, StarKind.ARTIST, !isStarred, artist = artist) }
                        } else {
                            StarButton(isStarred, "artist") { app.setStarred(artist.id, StarKind.ARTIST, !isStarred, artist = artist) }
                            artistMenu()
                        }
                    },
                )
            }
            if (popular.isNotEmpty()) {
                item(key = "popular-h") { PageHeading("Popular") }
                itemsIndexed(popular, key = { i, s -> "pop-$i-${s.id}" }) { i, song ->
                    if (find) PopularRow(
                        song, i + 1, counts?.songs?.get(song.id),
                        Modifier.animateItem().then(
                            if (peek && i == 5) Modifier
                                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent)),
                                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                                    )
                                }
                            else Modifier,
                        ),
                    ) { app.player.play(page.popular, i, source = source) }
                    else SongRow(song, onClick = { app.player.play(page.popular, i, source = source) }, number = i + 1, flash = true)
                }
                if (find && page.popular.size > 5) item(key = "popular-more") {
                    SeeButton(if (morePopular) "See less" else "See more") { morePopular = !morePopular }
                }
            }
            if (albums.isNotEmpty() && find) {
                // The newest four; Show all and See discography open the rest.
                val shown = albums.take(4)
                item(key = "disco-h") { PageHeading("Popular releases", onShowAll = if (albums.size > 4) ({ nav.releases(artist.id) }) else null) }
                itemsIndexed(shown, key = { _, a -> "al-" + a.id }) { i, a ->
                    ReleaseRow(a, current = isSource("Album", a.name), modifier = Modifier.animateItem()) { nav.album(a.id) }
                }
                if (albums.size > 4) item(key = "disco-more") {
                    SeeButton("See discography") { nav.releases(artist.id) }
                }
            } else if (albums.isNotEmpty()) {
                item(key = "disco-h") { PageHeading("Discography") }
                items(albums, key = { "al-" + it.id }) { a ->
                    LibraryRow(a.name, listOfNotNull(a.year?.toString(), "Album").joinToString(" · "), onClick = { nav.album(a.id) }, current = isSource("Album", a.name)) {
                        Cover(a.coverArt, 72.dp, shape = MaterialTheme.shapes.small)
                    }
                }
            } else if (missing.isEmpty()) {
                item { Empty("No albums", if (mono) "Monochrome has no releases for this artist." else "This artist has no albums on the server.") }
            }
            if (missing.isNotEmpty()) {
                item(key = "missing-h") { PageHeading("Not in your library") }
                val shownMissing = if (moreMissing) missing else missing.take(6)
                items(shownMissing, key = { "w-" + it.id }) { w ->
                    com.floe.app.ui.components.WorldAlbumRow(w, cover = if (find) 88.dp else 72.dp) { openWorld = w }
                }
                if (missing.size > 6) item(key = "missing-more") {
                    SeeButton(if (moreMissing) "See less" else "See all ${missing.size}") { moreMissing = !moreMissing }
                }
            }
            if (page.similar.isNotEmpty()) {
                shelf("similar", if (find) "Fans also like" else "Similar artists") {
                    items(page.similar, key = { it.id }) { ArtistCard(it, width = if (find) 150.dp else 130.dp) }
                }
            }
            if (find) item(key = "about") {
                AboutCard(
                    artist, albums.firstOrNull()?.coverArt, page.info, isStarred,
                    summary = listOfNotNull(plural(albums.size, "album"), songTotal.takeIf { it > 0 }?.let { plural(it, "song") }).joinToString(" · "),
                    open = false,
                    onToggle = { nav.aboutArtist(artist.id) },
                    onFollow = { app.setStarred(artist.id, StarKind.ARTIST, !isStarred, artist = artist) },
                )
            }
        }
    }
}

/** A recommended song under a playlist: tap to hear it, the plus to add it. */
@Composable
private fun RecommendedRow(song: Song, modifier: Modifier, onPlay: () -> Unit, onAdd: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.coverArt, 48.dp, shape = MaterialTheme.shapes.extraSmall)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onAdd) {
            com.floe.app.ui.components.PlusCheck(false, size = 24.dp, contentDescription = "Add to this playlist")
        }
    }
}

/** "Follow" or "Following" in a slim outlined pill: liking the artist. */
@Composable
private fun FollowButton(following: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.height(32.dp),
    ) {
        Text(if (following) "Following" else "Follow", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** A centred outlined pill under a list: See more, See less, See discography. */
@Composable
private fun SeeButton(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        OutlinedButton(
            onClick = onClick,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.height(32.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * One of an artist's popular songs: its place, cover, title, and under it how often you've
 * played it (or its album), with a tick if it's liked and the song's menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PopularRow(song: Song, place: Int, plays: Long?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val app = LocalFloe.current
    val playerState by app.player.state.collectAsState()
    val isCurrent = playerState.current?.id == song.id
    // Saved, as on Spotify: liked, or in one of your own playlists.
    val inPlaylists by app.inPlaylists.collectAsState()
    LaunchedEffect(Unit) { app.loadInPlaylists() }
    val liked = starred(song.id, song.starred) || inPlaylists?.get(song.id).isNullOrEmpty() == false
    var menu by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Row(
        // Encore only: a tap flashes the row dark for an instant, as on Spotify's artist pages.
        modifier.fillMaxWidth().songPress(flash = true, onClick = onClick, onLongClick = { menu = true }).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.CenterStart) {
            if (isCurrent) PlayingBars(playerState.playing, scheme.primary, Modifier.size(14.dp))
            else Text("$place", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        Cover(song.coverArt, 48.dp, shape = RoundedCornerShape(2.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                // Plays around the world, as on Spotify, else yours, else the album.
                if (plays != null && plays > 0) "%,d".format(plays)
                else if (song.playCount > 0) "%,d".format(song.playCount) + (if (song.playCount == 1) " play" else " plays") else song.album,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (liked) com.floe.app.ui.components.PlusCheck(true, size = 16.dp, contentDescription = "Liked")
        IconButton(onClick = { menu = true }) { com.floe.app.ui.components.MoreDots("More for ${song.title}", muted = true) }
    }
    if (menu) SongSheet(listOf(song), title = song.title, subtitle = song.artist, coverArt = song.coverArt, single = song, onDismiss = { menu = false })
}

/**
 * The artist's About: their photo across the top of a card, their name, Follow, what's on your
 * server and the start of their biography. Tapping opens the whole biography and their links.
 */
@Composable
private fun AboutCard(
    artist: com.floe.app.api.Artist,
    fallbackCover: String?,
    info: com.floe.app.api.ArtistInfo?,
    following: Boolean,
    summary: String,
    open: Boolean,
    onToggle: () -> Unit,
    onFollow: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    fun browse(url: String) {
        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text("About", style = shelfTitleStyle(), modifier = Modifier.padding(top = 24.dp, bottom = 12.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(scheme.surfaceContainerHigh).clickable(onClick = onToggle).animateContentSize(),
        ) {
            Cover(artist.coverArt ?: fallbackCover, null, Modifier.fillMaxWidth().height(if (open) 320.dp else 200.dp), shape = RectangleShape)
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(artist.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("$summary on ${if (com.floe.app.api.Monochrome.isArtist(artist.id)) "Monochrome" else "your server"}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    FollowButton(following, onFollow)
                }
                // The server's, else one found on Last.fm, Wikipedia or Bandcamp.
                val bioLoad = com.floe.app.data.rememberBioLoad(artist.name, info?.biography, ready = info != null, mbid = info?.musicBrainzId)
                val bio = bioLoad.bio?.text
                if (bio != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        bio,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (open) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!open) Text("see more", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
                } else if (bioLoad.done) {
                    Spacer(Modifier.height(8.dp))
                    Text("No biography found for this artist.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                if (open) {
                    val links = listOfNotNull(
                        info?.lastFmUrl?.let { "Last.fm" to it },
                        info?.musicBrainzId?.let { "MusicBrainz" to "https://musicbrainz.org/artist/$it" },
                    )
                    if (links.isNotEmpty()) Spacer(Modifier.height(8.dp))
                    links.forEach { (label, url) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { browse(url) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(14.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageHeading(text: String, onShowAll: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = shelfTitleStyle(), modifier = Modifier.weight(1f))
        if (onShowAll != null) TextButton(onClick = onShowAll) { Text("Show all", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }
    }
}

/** Plays every song of an artist's albums, newest album first (or shuffled). */
private fun playArtist(app: FloeApp, albumIds: List<String>, shuffle: Boolean, source: PlaySource) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching {
            coroutineScope {
                albumIds.map { id ->
                    async {
                        // Monochrome's releases come from its API; the rest from the server.
                        if (com.floe.app.api.Monochrome.isAlbum(id)) com.floe.app.api.Monochrome.release(id).songs
                        else api.album(id).songs
                    }
                }.awaitAll().flatten()
            }
        }.onSuccess { app.player.play(it, shuffle = shuffle, source = source) }
            .onFailure { app.say(it.message ?: "Couldn't load the artist's songs.") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(id: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader(id) { app.api?.playlist(id) ?: error("Not signed in.") }
    var menu by remember { mutableStateOf(false) }
    var sortSheet by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    // Kept out here, so the page keeps its place when the playlist behind it reloads.
    val addPage = rememberAddPageState(adding) { loader.value?.songs.orEmpty().map { it.id }.toSet() }
    var reordering by remember { mutableStateOf(false) }
    var selecting by remember(id) { mutableStateOf(false) }
    val picked = remember(id) { androidx.compose.runtime.mutableStateListOf<Int>() }
    var addPicked by remember { mutableStateOf(false) }
    var query by rememberSaveable(id) { mutableStateOf("") }
    val find = LocalFloeStyle.current.layout.listHeader == "find"
    val sortPrefs = remember { app.getSharedPreferences("playlist_sort", android.content.Context.MODE_PRIVATE) }
    var sort by remember(id) { mutableStateOf(PlaylistSort.entries.firstOrNull { it.name == sortPrefs.getString(id, null) } ?: PlaylistSort.CUSTOM) }
    PageLoaded(loader) { detail ->
        val playlist = detail.playlist
        // Each song with its place in the playlist itself, which removing needs whatever the sort.
        val ordered = remember(detail.songs, sort, query) { sort.apply(detail.songs.withIndex().toList()).filter { matches(it.value, query) } }
        val songs = ordered.map { it.value }
        val mine = playlist.owner.isEmpty() || playlist.owner == app.userOn(playlist.id)
        val source = PlaySource("Playlist", playlist.name, playlist.id)
        // Songs you've hidden here stay, greyed, and are skipped.
        val hiddenHere = app.playlistPrefs.hidden.collectAsState().value[playlist.id].orEmpty()
        val playable = songs.filter { it.id !in hiddenHere }
        val untasted = playlist.id in app.playlistPrefs.untasted.collectAsState().value
        // Recommended songs, from the radio engine; Refresh asks again, leaving out what was shown.
        var recommended by remember(playlist.id) { mutableStateOf<List<Song>?>(null) }
        var recRound by remember(playlist.id) { androidx.compose.runtime.mutableIntStateOf(0) }
        val shownRecs = remember(playlist.id) { HashSet<String>() }
        LaunchedEffect(playlist.id, recRound, mine) {
            if (!mine || detail.songs.isEmpty()) return@LaunchedEffect
            val api = app.api ?: return@LaunchedEffect
            val found = runCatching {
                com.floe.app.player.Radio.songs(
                    api, com.floe.app.player.Radio.of(playlist, detail.songs),
                    exclude = detail.songs.mapTo(HashSet()) { it.id } + shownRecs, count = 10,
                )
            }.getOrDefault(emptyList())
            shownRecs += found.map { it.id }
            recommended = found
        }
        // Encore: the playlist's menu sits in the bar, in a round button that fades as the bar fills
        // in, as on album pages.
        val tools: @Composable () -> Unit = {
            PlaylistTools(
                selecting = selecting,
                onAdd = { adding = true },
                onEdit = { reordering = true },
                onDetails = { editing = true },
                onSort = { sortSheet = true },
                onSelect = { selecting = !selecting; picked.clear() },
            )
        }
        ScrollPage(
            playlist.name,
            coverArt = playlist.coverArt,
            barActions = { if (find) com.floe.app.ui.components.BarButton(Icons.Rounded.MoreVert, "More for the playlist") { menu = true } },
            pinnedKey = "owner-actions".takeIf { find && mine },
            pinned = tools.takeIf { find && mine },
        ) {
            item(key = "header") {
                CollectionHeader(
                    playlist.coverArt, playlist.name,
                    listOf(plural(detail.songs.size, "song"), formatLength(detail.songs.sumOf { it.duration })).joinToString(" · "),
                    by = playlist.comment.ifEmpty { null },
                    find = if (find) ({
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FindField(query, { query = it }, "Find in playlist", Modifier.weight(1f))
                            // Your own playlists have Sort among their tools below.
                            if (!mine) {
                                Spacer(Modifier.width(8.dp))
                                SortButton { sortSheet = true }
                            }
                        }
                    }) else null,
                )
            }
            item(key = "actions") {
                Actions(app, playable, source, leading = {
                    if (find) {
                        // As on Spotify: the cover as a small card where the menu was.
                        Spacer(Modifier.width(8.dp))
                        com.floe.app.ui.components.PreviewCard(
                            listOf(playlist.coverArt) + detail.songs.map { it.coverArt },
                            Modifier.clip(RoundedCornerShape(5.dp)).clickable(enabled = detail.songs.isNotEmpty()) { nav.playlistPreview(playlist.id) },
                        )
                        // Measured against Spotify: the download ring's centre 84dp in, 34dp after the card.
                        Spacer(Modifier.width(10.dp))
                        com.floe.app.ui.components.DownloadButton("playlist:${playlist.id}", detail.songs, title = playlist.name, cover = playlist.coverArt)
                    } else {
                        IconButton(onClick = { menu = true }) { com.floe.app.ui.components.MoreDots("More for the playlist") }
                    }
                    if (!find) IconButton(onClick = { sortSheet = true }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort by: ${sort.label}",
                            tint = if (sort != PlaylistSort.CUSTOM) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        )
                    }
                    if (!find) com.floe.app.ui.components.DownloadButton("playlist:${playlist.id}", detail.songs, title = playlist.name, cover = playlist.coverArt)
                }, end = 20.dp)
            }
            if (find && mine) {
                item(key = "owner-actions") { tools() }
            }
            itemsIndexed(ordered, key = { _, s -> "${s.index}-${s.value.id}" }) { i, entry ->
                val song = entry.value
                if (selecting) {
                    val on = entry.index in picked
                    fun flip() { if (on) picked.remove(entry.index) else picked.add(entry.index) }
                    Row(Modifier.animateItem().fillMaxWidth().clickable(onClick = ::flip).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = on, onCheckedChange = { flip() })
                        Box(Modifier.weight(1f)) { SongRow(song, onClick = ::flip) }
                    }
                    return@itemsIndexed
                }
                val isHidden = song.id in hiddenHere
                SongRow(
                    song,
                    onClick = {
                        if (isHidden) app.say("This song is hidden. Show it from its menu.")
                        else app.player.play(playable, playable.indexOfFirst { it === song }.coerceAtLeast(0), source = source)
                    },
                    modifier = Modifier.animateItem().alpha(if (isHidden) 0.4f else 1f),
                    menuInset = 16.dp,
                    extraActions = listOf(
                        if (isHidden) SheetAction("Show song", Icons.Outlined.Visibility) { app.playlistPrefs.setHidden(playlist.id, song.id, false) }
                        else SheetAction("Hide song", Icons.Outlined.VisibilityOff) { app.playlistPrefs.setHidden(playlist.id, song.id, true) },
                    ) + if (mine) listOf(
                        SheetAction("Remove from this playlist", Icons.Outlined.RemoveCircleOutline) {
                            app.api?.let { api ->
                                app.scope.launch {
                                    runCatching { api.removeFromPlaylist(playlist.id, listOf(entry.index)) }
                                        .onSuccess { loader.reload() }
                                        .onFailure { app.say(it.message ?: "Couldn't remove it.") }
                                }
                            }
                        },
                    ) else emptyList(),
                )
            }
            if (detail.songs.isEmpty()) item { Empty("No songs yet", "Add songs from their menu, with Add to a playlist.") }
            else if (songs.isEmpty()) item { Empty("Nothing matches", "No song here has \"${query.trim()}\" in its title, artist or album.") }
            // As on Spotify: under a playlist of your own, songs like it to add, and Refresh.
            if (mine && detail.songs.isNotEmpty() && query.isBlank() && !selecting) {
                val recs = recommended
                item(key = "recs-h") {
                    Column {
                        PageHeading("Recommended songs")
                        Text(
                            "Based on what's in this playlist",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                if (recs == null) item(key = "recs-wait") {
                    Text("Finding songs…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                } else if (recs.isEmpty()) item(key = "recs-none") {
                    Text("Nothing to recommend yet", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                } else itemsIndexed(recs, key = { _, s -> "rec-" + s.id }) { i, rec ->
                    RecommendedRow(
                        rec,
                        modifier = Modifier.animateItem(),
                        onPlay = { app.player.play(recs, i, source = PlaySource("Playlist", playlist.name + " recommendations")) },
                        onAdd = {
                            recommended = recs - rec
                            app.api?.let { api ->
                                app.scope.launch {
                                    runCatching { api.addToPlaylist(playlist.id, listOf(rec.id)) }
                                        .onSuccess { app.say("Added to ${playlist.name}"); loader.reload() }
                                        .onFailure { app.say(it.message ?: "Couldn't add it.") }
                                }
                            }
                        },
                    )
                }
                item(key = "recs-refresh") { SeeButton("Refresh") { recommended = null; recRound++ } }
            }
        }
        if (menu) {
            SongSheet(
                songs, title = playlist.name, subtitle = plural(songs.size, "song"), coverArt = playlist.coverArt,
                onDismiss = { menu = false },
                extraActions = listOf(
                    SheetAction("Go to playlist radio", Icons.Outlined.Radio) {
                        com.floe.app.player.Radio.play(app, com.floe.app.player.Radio.of(playlist, detail.songs))
                    },
                    if (untasted) SheetAction("Include in your taste profile", Icons.Outlined.Insights) { app.playlistPrefs.setUntasted(playlist.id, false) }
                    else SheetAction("Exclude from your taste profile", Icons.Outlined.Insights) { app.playlistPrefs.setUntasted(playlist.id, true) },
                ) + if (mine) listOfNotNull(
                    SheetAction("Create cover art", Icons.Outlined.Palette) { nav.coverDesigner(playlist.id) },
                    if (app.artwork.has("playlist:${playlist.id}")) SheetAction("Use the server's cover", Icons.Outlined.Image) {
                        app.artwork.reset("playlist:${playlist.id}")
                        // And the designed picture with it.
                        java.io.File(app.filesDir, "covers").listFiles { f -> f.name.startsWith("playlist-${playlist.id}-") }?.forEach { it.delete() }
                    } else null,
                    SheetAction("Delete the playlist", Icons.Outlined.Delete) { confirmDelete = true },
                ) else emptyList(),
            )
        }
        if (selecting) {
            BackHandler { selecting = false; picked.clear() }
            val bottom = with(LocalDensity.current) { (LocalBottomInset.current + 8.dp).roundToPx() }
            androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -bottom)) {
                val chosen = picked.sorted().mapNotNull { detail.songs.getOrNull(it) }
                SelectionBar(
                    picked.size,
                    canRemove = mine,
                    onRemove = {
                        val at = picked.toList()
                        selecting = false; picked.clear()
                        app.api?.let { api ->
                            app.scope.launch {
                                runCatching { api.removeFromPlaylist(playlist.id, at) }
                                    .onSuccess { app.say(if (at.size == 1) "Removed 1 song" else "Removed ${at.size} songs"); loader.reload() }
                                    .onFailure { app.say(it.message ?: "Couldn't remove them.") }
                            }
                        }
                    },
                    onAddTo = { addPicked = true },
                    onQueue = {
                        app.player.addToQueue(chosen)
                        app.say(if (chosen.size == 1) "Added to the queue" else "${plural(chosen.size, "song")} added to the queue")
                        selecting = false; picked.clear()
                    },
                )
            }
        }
        if (addPicked) {
            val chosen = picked.sorted().mapNotNull { detail.songs.getOrNull(it) }
            AddToPlaylistDialog(chosen, onDone = { addPicked = false; selecting = false; picked.clear() })
        }
        if (adding && addPage != null) {
            AddToThisPlaylistPage(playlist.id, addPage) { added ->
                adding = false
                if (added) loader.reload()
            }
        }
        if (reordering) {
            EditPlaylistPage(detail.songs, onCancel = { reordering = false }) { newOrder ->
                reordering = false
                app.api?.let { api ->
                    app.scope.launch {
                        runCatching { api.replacePlaylist(playlist.id, newOrder.map { it.id }) }
                            .onSuccess { app.say("Saved the playlist"); loader.reload() }
                            .onFailure { app.say(it.message ?: "Couldn't save the playlist.") }
                    }
                }
            }
        }
        if (sortSheet) {
            SortSheet(PlaylistSort.entries.map { it.label }, sort.ordinal, onPick = { i ->
                sort = PlaylistSort.entries[i]
                sortPrefs.edit().putString(id, sort.name).apply()
            }, onDismiss = { sortSheet = false })
        }
        if (editing && find) {
            NameDetailsSheet(
                playlist,
                onDismiss = { editing = false },
                onDelete = { editing = false; confirmDelete = true },
            ) { name, comment, public ->
                editing = false
                app.api?.let { api ->
                    app.scope.launch {
                        runCatching { api.updatePlaylistDetails(playlist.id, name, comment, public.takeIf { it != playlist.public }) }
                            .onSuccess { loader.reload() }
                            .onFailure { app.say(it.message ?: "Couldn't change it.") }
                    }
                }
            }
        } else if (editing) {
            PlaylistDetailsDialog(playlist.name, playlist.comment, onDismiss = { editing = false }) { name, comment ->
                editing = false
                app.api?.let { api ->
                    app.scope.launch {
                        runCatching { api.updatePlaylistDetails(playlist.id, name, comment) }
                            .onSuccess { loader.reload() }
                            .onFailure { app.say(it.message ?: "Couldn't change it.") }
                    }
                }
            }
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Delete ${playlist.name}?") },
                text = { Text("The playlist goes from the server. The songs in it stay.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        app.api?.let { api ->
                            app.scope.launch {
                                runCatching { api.deletePlaylist(playlist.id) }
                                    .onSuccess { app.say("Deleted ${playlist.name}"); nav.back() }
                                    .onFailure { app.say(it.message ?: "Couldn't delete it.") }
                            }
                        }
                    }) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            )
        }
    }
}

/** Every song you've starred, like a playlist. */
@Composable
fun StarredSongsScreen() {
    val app = LocalFloe.current
    val loader = rememberLoader { (app.api ?: error("Not signed in.")).starred().songs }
    val stars by app.stars.collectAsState()
    val find = LocalFloeStyle.current.layout.listHeader == "find"
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(LikedSort.ADDED) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    // Encore, as Spotify's Liked Songs now: Filter brings up a bar of genres along the bottom.
    var filtering by rememberSaveable { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    val picked = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var addPicked by remember { mutableStateOf(false) }
    // Kept out here, so the page keeps its place when a song you like there shows up behind it.
    val addPage = rememberAddPageState(adding, LikedSources) { loader.value.orEmpty().map { it.id }.toSet() + app.likedNow.value.map { it.id } }
    val genreBar = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    val nav = LocalNav.current
    PageLoaded(loader) { all ->
        // Songs liked anywhere since (the playing song's tick, say) come in at the top at once, and
        // songs unliked drop out.
        val likedNow by app.likedNow.collectAsState()
        val songs = remember(all, likedNow, stars) {
            val have = all.mapTo(HashSet()) { it.id }
            (likedNow.filter { it.id !in have } + all).filter { stars[it.id] != false }
        }
        val genres = remember(songs) { com.floe.app.data.SongGenres.top(songs) }
        val shown = remember(songs, query, sort, genre) {
            songs.filter { matches(it, query) && (genre == null || com.floe.app.data.SongGenres.has(it, genre!!)) }.let(sort.order)
        }
        val source = PlaySource("Your library", "Liked songs")
        // Spotify's Liked Songs now keeps these pills under the bar once they reach it, as playlists do.
        val tools: @Composable () -> Unit = {
            LikedTools(
                filtering = filtering,
                narrowed = genre != null,
                selecting = selecting,
                tint = LIKED_WASH,
                onAdd = { adding = true },
                onFilter = { filtering = !filtering; if (!filtering) genre = null; if (filtering) { selecting = false; picked.clear() } },
                onSort = { sorting = true },
                onSelect = { selecting = !selecting; picked.clear(); if (selecting) { filtering = false; genre = null } },
                onMakePlaylist = {
                    val name = genre ?: return@LikedTools
                    val ids = shown.map { it.id }
                    app.api?.let { api ->
                        app.scope.launch {
                            // Liked songs can include Monochrome's, kept on the phone.
                            api.know(shown)
                            runCatching { api.createPlaylist(name, ids) }
                                .onSuccess { id -> app.say("Made a playlist of ${plural(ids.size, "song")}: $name"); if (id != null) nav.playlist(id) }
                                .onFailure { app.say(it.message ?: "Couldn't make the playlist.") }
                        }
                    }
                },
            )
        }
        ScrollPage(
            "Liked songs",
            barWash = LIKED_WASH,
            pinnedKey = "tools".takeIf { find },
            pinned = tools.takeIf { find },
        ) {
            item(key = "header") {
                if (find) {
                    LikedHeader(plural(songs.size, "song"), query) { query = it }
                } else {
                    CollectionHeader(
                        null, "Liked songs", plural(songs.size, "song"),
                        cover = { m -> LikedCover(null, m, shape = MaterialTheme.shapes.small) },
                    )
                }
            }
            item(key = "actions") {
                Actions(app, shown, source, leading = {
                    // Measured against Spotify: the download ring first, its centre 28dp in.
                    com.floe.app.ui.components.DownloadButton("liked", songs, Modifier.offset(x = (-4).dp))
                }, end = 20.dp)
            }
            // As on Spotify's Liked Songs: Add, Filter, Sort and Select, scrolling away with the page.
            if (find) item(key = "tools") { tools() }
            itemsIndexed(shown, key = { _, s -> s.id }) { i, song ->
                if (find) {
                    val on = song.id in picked
                    SelectableRow(selecting, on, Modifier.animateItem()) {
                        SongRow(song, onClick = {
                            if (selecting) { if (on) picked.remove(song.id) else picked.add(song.id) }
                            else app.player.play(shown, i, source = source)
                        })
                    }
                    return@itemsIndexed
                }
                if (selecting) {
                    val on = song.id in picked
                    fun flip() { if (on) picked.remove(song.id) else picked.add(song.id) }
                    Row(Modifier.animateItem().fillMaxWidth().clickable(onClick = ::flip).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = on, onCheckedChange = { flip() })
                        Box(Modifier.weight(1f)) { SongRow(song, onClick = ::flip) }
                    }
                    return@itemsIndexed
                }
                SongRow(song, onClick = { app.player.play(shown, i, source = source) }, modifier = Modifier.animateItem())
            }
            if (songs.isEmpty()) item { Empty("No liked songs yet", "Tap the heart on a song you love and it'll be here.") }
            else if (shown.isEmpty()) item {
                if (query.isBlank() && genre != null) Empty("Nothing matches", "No liked song is $genre.")
                else Empty("Nothing matches", "No liked song has \"${query.trim()}\" in its title, artist or album.")
            }
            // Room for the genre bar, so the last songs can scroll clear of it.
            if (find && filtering) item(key = "genre-room") { Spacer(Modifier.height(48.dp)) }
        }
        // Measured on Spotify: the bar rises about 33dp as it fades in, in 170ms, and goes the same way.
        genreBar.targetState = find && filtering && genres.isNotEmpty()
        if (genreBar.currentState || genreBar.targetState) {
            val density = LocalDensity.current
            val bottom = with(density) { (LocalBottomInset.current + 12.dp).roundToPx() }
            androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -bottom)) {
                androidx.compose.animation.AnimatedVisibility(
                    genreBar,
                    enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(170)) + androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(170, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { with(density) { 33.dp.roundToPx() } },
                    exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)) + androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(150)) { with(density) { 33.dp.roundToPx() } },
                ) {
                    GenreBar(genres, genre, LIKED_WASH, onPick = { genre = if (genre == it) null else it }, onClose = { filtering = false; genre = null })
                }
            }
        }
        if (selecting && (picked.isNotEmpty() || !find)) {
            val bottom = with(LocalDensity.current) { (LocalBottomInset.current + 8.dp).roundToPx() }
            androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -bottom)) {
                val chosen = songs.filter { it.id in picked }
                SelectionBar(
                    picked.size,
                    canRemove = true,
                    onRemove = {
                        // Taking songs out of Liked songs unlikes them.
                        chosen.forEach { app.setStarred(it.id, StarKind.SONG, false, it) }
                        app.say(if (chosen.size == 1) "Removed 1 song from Liked songs" else "Removed ${chosen.size} songs from Liked songs")
                        selecting = false; picked.clear()
                    },
                    onAddTo = { if (picked.isNotEmpty()) addPicked = true },
                    onQueue = {
                        app.player.addToQueue(chosen)
                        app.say(if (chosen.size == 1) "Added to the queue" else "${plural(chosen.size, "song")} added to the queue")
                        selecting = false; picked.clear()
                    },
                )
            }
        }
        if (addPicked) {
            val chosen = songs.filter { it.id in picked }
            AddToPlaylistDialog(chosen, onDone = { addPicked = false; selecting = false; picked.clear() })
        }
        if (sorting) SortSheet(LikedSort.entries.map { it.label }, sort.ordinal, onPick = { sort = LikedSort.entries[it] }, onDismiss = { sorting = false })
        if (adding && addPage != null) {
            // The same page as a playlist's, but its plus likes the song.
            AddToThisPlaylistPage(
                addPage,
                showLiked = false,
                title = "Add to Liked songs",
                add = { song -> app.setStarred(song.id, StarKind.SONG, true, song) },
            ) { added ->
                adding = false
                if (added) loader.reload()
            }
        }
    }
}

/** Spotify's Liked Songs blue, at the top of the page. */
private val LIKED_WASH = Color(0xFF2D47B8)

/**
 * A song row that makes room for a tick box when [selecting], as on Spotify's Liked Songs: the
 * row slides 33dp right as the box fades in, in 200ms, and back when you're done.
 */
@Composable
private fun SelectableRow(selecting: Boolean, on: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shift by androidx.compose.animation.core.animateFloatAsState(
        if (selecting) 1f else 0f,
        androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "select-shift",
    )
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.padding(start = 33.dp * shift)) { content() }
        if (shift > 0f) {
            // Spotify's box: a thin grey square, filled in the accent with a tick once picked.
            val scheme = MaterialTheme.colorScheme
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp)
                    .graphicsLayer { alpha = shift }
                    .size(18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (on) scheme.primary else Color.Transparent)
                    .then(if (on) Modifier else Modifier.border(1.5.dp, Color(0xFFB3B3B3), RoundedCornerShape(3.dp))),
                contentAlignment = Alignment.Center,
            ) {
                if (on) Icon(Icons.Rounded.Check, contentDescription = "Picked", tint = scheme.onPrimary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

/**
 * Liked songs' genres along the bottom, as on Spotify once Filter is on: a round close button,
 * then the genres in [tint], 32dp tall, scrolling sideways. The picked one is white.
 */
@Composable
private fun GenreBar(genres: List<String>, picked: String?, tint: Color, onPick: (String) -> Unit, onClose: () -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "close") {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(tint).clickable(onClick = onClose)
                    .semantics { contentDescription = "Stop filtering" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
        items(genres, key = { it }) { g ->
            val on = g == picked
            Box(
                Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(if (on) Color.White else tint)
                    .clickable { onPick(g) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(g, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.Black else Color.White, maxLines = 1)
            }
        }
    }
}

/**
 * Liked songs' top on Encore, measured against Spotify's: the name under the bar, its count, and
 * a "Find in playlist" field just out of sight above, which pulling down brings back.
 */
@Composable
private fun LikedHeader(details: String, query: String, onQuery: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scroll = LocalPageScroll.current
    var findHeight by remember { mutableIntStateOf(0) }
    fun scrolled(): Float = when {
        scroll == null -> 0f
        scroll.firstVisibleItemIndex == 0 -> scroll.firstVisibleItemScrollOffset.toFloat()
        else -> 100_000f
    }
    // Opens with the field tucked away above, as Spotify's does.
    if (scroll != null) {
        LaunchedEffect(findHeight) {
            if (findHeight > 0 && scroll.firstVisibleItemIndex == 0 && scroll.firstVisibleItemScrollOffset == 0) scroll.scrollToItem(0, findHeight)
        }
        SnapFind(scroll, findHeight)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                // Sampled from Spotify's Liked Songs, pulled down: its blue at each depth from the
                // top of the screen, gone into the page by 320dp, just under the pills' top.
                val depth = 320.dp.toPx()
                val stops = listOf(
                    0f to 0xFF2D47B8, 20f to 0xFF2A42AE, 40f to 0xFF293FA4, 67f to 0xFF273A96,
                    93f to 0xFF243688, 133f to 0xFF213073, 150f to 0xFF1F2D6A, 187f to 0xFF1D2758,
                    207f to 0xFF1B244D, 227f to 0xFF1B2143, 247f to 0xFF181D3A, 267f to 0xFF151A2E,
                    283f to 0xFF151827,
                ).map { (dp, c) -> dp / 320f to Color(c) } + (1f to scheme.surface)
                drawRect(
                    Brush.verticalGradient(*stops.toTypedArray(), endY = depth),
                    size = androidx.compose.ui.geometry.Size(size.width, depth),
                )
            }
            .statusBarsPadding()
            .padding(top = 57.dp, start = 16.dp, end = 16.dp),
    ) {
        // Measured against Spotify: pulled down, a 35dp field 72dp under the status bar, the name
        // 71dp below it; opened, the name 57dp under the status bar (8dp higher than it was).
        Box(
            Modifier
                .onSizeChanged { findHeight = it.height }
                .graphicsLayer { alpha = if (findHeight == 0) 1f else (1f - scrolled() / (findHeight * 0.7f)).coerceIn(0f, 1f) }
                .padding(top = 15.dp, bottom = 63.dp),
        ) { FindField(query, onQuery, "Find in playlist") }
        Text("Liked songs", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp, lineHeight = 32.sp), fontWeight = FontWeight.Bold, maxLines = 1)
        Text(details, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(15.dp))
    }
}

private enum class LikedSort(val label: String, val order: (List<Song>) -> List<Song>) {
    ADDED("Recently added", { it }),
    TITLE("Title", { l -> l.sortedBy { it.title.lowercase() } }),
    ARTIST("Artist", { l -> l.sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.track ?: 0 })) }),
    ALBUM("Album", { l -> l.sortedWith(compareBy({ it.album.lowercase() }, { it.track ?: 0 })) }),
}

/** A genre's albums, with a way to shuffle all its songs. */
@Composable
fun GenreScreen(name: String) {
    val app = LocalFloe.current
    val source = PlaySource("Genre", name)
    val playing = playingFrom(source)
    val colour = genreColour(name)
    fun play() {
        if (playing) { app.player.toggle(); return }
        val api = app.api ?: return
        app.scope.launch {
            runCatching { api.songsByGenre(name, 300) }
                .onSuccess { if (it.isEmpty()) app.say("No songs in $name.") else app.player.play(it, shuffle = true, source = source) }
                .onFailure { app.say(it.message ?: "Couldn't load $name.") }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().height(300.dp).background(
                Brush.verticalGradient(listOf(colour, MaterialTheme.colorScheme.surface)),
            ),
        )
        Column(Modifier.fillMaxSize()) {
            BackBar("", transparent = true)
            AlbumGrid(AlbumList.BY_GENRE, Modifier.fillMaxSize(), genre = name, header = {
                Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    PlayFab(onClick = ::play, playing = playing)
                }
            })
        }
    }
}

/** Every album in one list, from a shelf's "Show all". */
@Composable
fun AlbumsScreen(type: String) {
    val list = AlbumList.entries.firstOrNull { it.type == type } ?: AlbumList.NEWEST
    Column(Modifier.fillMaxSize()) {
        BackBar(
            when (list) {
                AlbumList.RECENT -> "Jump back in"
                AlbumList.NEWEST -> "Recently added"
                AlbumList.FREQUENT -> "Most played"
                AlbumList.STARRED -> "Liked albums"
                AlbumList.RANDOM -> "Discover"
                else -> list.label
            },
        )
        AlbumGrid(list, Modifier.fillMaxSize())
    }
}

/** How a playlist's songs are listed (and played); kept per playlist. */
enum class PlaylistSort(val label: String) {
    CUSTOM("Custom order"),
    RECENT("Recently added"),
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album");

    fun apply(songs: List<IndexedValue<Song>>): List<IndexedValue<Song>> {
        val text = String.CASE_INSENSITIVE_ORDER
        return when (this) {
            CUSTOM -> songs
            // Subsonic doesn't say when a song joined the playlist, so this is when it joined the library.
            RECENT -> songs.sortedByDescending { com.floe.app.api.Dates.millis(it.value.created) ?: 0L }
            TITLE -> songs.sortedWith(compareBy(text) { it.value.title })
            ARTIST -> songs.sortedWith(compareBy<IndexedValue<Song>, String>(text) { it.value.artist }.thenBy(text) { it.value.album }.thenBy { it.value.disc ?: 0 }.thenBy { it.value.track ?: 0 })
            ALBUM -> songs.sortedWith(compareBy<IndexedValue<Song>, String>(text) { it.value.album }.thenBy { it.value.disc ?: 0 }.thenBy { it.value.track ?: 0 })
        }
    }
}

/** Renaming a playlist and writing its description. */
@Composable
private fun PlaylistDetailsDialog(name: String, comment: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var newName by remember { mutableStateOf(name) }
    var newComment by remember { mutableStateOf(comment) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name & details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(newName, { newName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(newComment, { newComment = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(newName.trim(), newComment.trim()) }, enabled = newName.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The Sort button beside a find field. */
@Composable
private fun SortButton(onClick: () -> Unit) {
    Box(
        Modifier
            .height(40.dp)
            .clip(MaterialTheme.shapes.small)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("Sort", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * The ways to sort a list, in a sheet that rises from the bottom over the dimmed page. Picking
 * one lets the sheet slide away first, then the songs move into their new places.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SortSheet(options: List<String>, chosen: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Text(
            "Sort by",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        options.forEachIndexed { i, label ->
            val on = i == chosen
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        scope.launch { sheet.hide() }.invokeOnCompletion {
                            onDismiss()
                            if (!on) onPick(i)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (on) Icon(Icons.Rounded.Check, contentDescription = "Chosen", tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** A card under "More by" on an album's page, as Spotify's: the cover, the name on up to two lines, then "2011 • Album". */
@Composable
private fun MoreByCard(album: Album, width: androidx.compose.ui.unit.Dp) {
    val nav = LocalNav.current
    Column(Modifier.width(width).clickable(interactionSource = null, indication = null) { nav.album(album.id) }) {
        Cover(album.coverArt, null, Modifier.fillMaxWidth().aspectRatio(1f), shape = MaterialTheme.shapes.medium)
        Spacer(Modifier.height(8.dp))
        // Measured: capitals 29px high on a 3x screen, lines 54px apart.
        Text(
            album.name,
            style = com.floe.app.ui.components.cardTitleStyle().copy(fontSize = 13.5.sp, lineHeight = 18.sp),
            color = if (isSource("Album", album.name)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOfNotNull(album.year?.toString(), releaseNoun(album)).joinToString(" • "),
            style = com.floe.app.ui.components.cardLineStyle().copy(fontSize = 13.5.sp, lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** One of an artist's releases: a big cover, then "Album • 2007". */
@Composable
private fun ReleaseRow(album: Album, current: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        // No light-up when pressed, as in Your Library and on Spotify.
        modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(album.coverArt, 88.dp, shape = MaterialTheme.shapes.small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                album.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull("Album", album.year?.toString()).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "2.8M", "41K", "950". */
internal fun shortCount(n: Long): String = when {
    n >= 1_000_000_000 -> "%.1fB".format(n / 1e9).replace(".0B", "B")
    n >= 1_000_000 -> "%.1fM".format(n / 1e6).replace(".0M", "M")
    n >= 10_000 -> "${n / 1000}K"
    n >= 1_000 -> "%.1fK".format(n / 1e3).replace(".0K", "K")
    else -> "$n"
}


/**
 * How tall an artist's header is on Encore, from the top of the screen: three quarters of its
 * width, the shape Spotify cuts every artist's photo to.
 */
private fun artistHeaderHeight(width: Dp): Dp = width * 0.75f

/** How tall an artist's photo is drawn on Encore: whole across, and at least the header's height. */
private fun artistPhotoHeight(width: Dp, aspect: Float?, headerH: Dp): Dp =
    maxOf(width * (aspect ?: 1f).coerceIn(0.5f, 1.6f), headerH)

/**
 * Move the photo: the header's window over the artist's photo, drawn smaller, with the photo
 * dragged up or down behind it. Save keeps the spot; Reset gives the placing back to Floe.
 */
@Composable
private fun MovePhotoDialog(
    photo: String?,
    aspect: Float?,
    headerH: Dp,
    startY: Float?,
    onDismiss: () -> Unit,
    onSave: (Float?) -> Unit,
) {
    val density = LocalDensity.current
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    // Where the photo sits now, for Save.
    var pendingMove by remember { mutableStateOf(startY) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move the photo") },
        text = {
            Column {
                Text("Drag the photo up or down.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // All of it scaled down by the same share, so the spot carries over.
                    val scale = maxWidth / screen
                    val frameH = headerH * scale
                    val photoH = artistPhotoHeight(screen, aspect, headerH) * scale
                    val framePx = with(density) { frameH.toPx() }
                    val photoPx = with(density) { photoH.toPx() }
                    val lowest = minOf(0f, framePx - photoPx)
                    var offset by remember(photoPx, framePx) {
                        mutableStateOf(com.floe.app.ui.components.photoOffset(startY, photoPx, framePx))
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(frameH)
                            .clip(RoundedCornerShape(8.dp))
                            .pointerInput(lowest) {
                                detectVerticalDragGestures { change, dy ->
                                    change.consume()
                                    offset = (offset + dy).coerceIn(lowest, 0f)
                                }
                            },
                    ) {
                        Cover(
                            photo, null,
                            Modifier
                                .fillMaxWidth()
                                .wrapContentHeight(Alignment.Top, unbounded = true)
                                .height(photoH)
                                .graphicsLayer { translationY = offset },
                            shape = RectangleShape,
                        )
                    }
                    SideEffect { pendingMove = com.floe.app.ui.components.focusFor(offset, photoPx, framePx) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(pendingMove) }) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = { onSave(null) }) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
