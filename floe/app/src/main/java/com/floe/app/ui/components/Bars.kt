@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.components

import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import com.floe.app.ui.theme.LocalFloeStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.CenterAlignedTopAppBar
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.Album
import com.floe.app.api.AlbumList
import kotlinx.coroutines.launch

/** A tab's header: the title in serif, settings at the end. */
@Composable
fun TabHeader(title: String = "Floe", actions: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNav.current
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            // Measured against Spotify's Search (2026-12-16, 3px a dp): its row is 48dp, the
            // picture 32dp from 16dp in, the title starting 65dp in.
            .height(48.dp)
            .padding(start = if (LocalFloeStyle.current.layout.initialAvatar) 16.dp else 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Some themes put the account's initial first, standing in for the settings button.
        val initial = LocalFloeStyle.current.layout.initialAvatar
        if (initial) {
            Avatar(size = 32.dp)
            Spacer(Modifier.width(17.dp))
        }
        Box(Modifier.weight(1f)) { AppTitle(title) }
        actions()
        if (!initial) BarButton(Icons.Outlined.Settings, "Settings", onClick = nav::settings)
    }
}

/** A detail screen's bar, with a way back. */
@Composable
fun BackBar(
    title: String,
    transparent: Boolean = false,
    titleAlpha: (() -> Float)? = null,
    centred: Boolean? = null,
    container: Color? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val nav = LocalNav.current
    val layout = LocalFloeStyle.current.layout
    val colors = when {
        container != null -> TopAppBarDefaults.topAppBarColors(containerColor = container, scrolledContainerColor = container)
        transparent || layout.glow != "none" -> TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        else -> TopAppBarDefaults.topAppBarColors()
    }
    val back: @Composable () -> Unit = {
        BarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", leading = true, onClick = { if (onBack != null) onBack() else nav.back() })
    }
    // Themes with find-style list tops have a slimmer bar with a smaller, bold title.
    val slim = layout.listHeader == "find"
    val height = if (slim) BarHeightSlim else TopAppBarDefaults.TopAppBarExpandedHeight
    val text: @Composable () -> Unit = {
        Text(
            title, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = if (slim) MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold) else LocalTextStyle.current,
            modifier = if (titleAlpha != null) Modifier.graphicsLayer { alpha = titleAlpha() } else Modifier,
        )
    }
    if (centred ?: layout.centered) {
        CenterAlignedTopAppBar(title = text, navigationIcon = back, actions = actions, colors = colors, expandedHeight = height)
    } else {
        TopAppBar(title = text, navigationIcon = back, actions = actions, colors = colors, expandedHeight = height)
    }
}

/** The slim bar's height. */
val BarHeightSlim = 56.dp

/** Whether bar buttons sit in dark see-through circles, as over a cover on Spotify's pages. */
val LocalBarScrim = androidx.compose.runtime.compositionLocalOf { false }

/**
 * How far a page's bar has filled in (0 to 1), where it does: the circles behind its buttons
 * fade away and the back arrow eases toward the edge, as on Spotify.
 */
val LocalBarFilled = androidx.compose.runtime.compositionLocalOf<(() -> Float)?> { null }

/** A bar's button: a plain icon, or in a filled circle when the theme asks for that. */
@Composable
fun BarButton(icon: ImageVector, description: String, leading: Boolean = false, onClick: () -> Unit) {
    if (LocalBarScrim.current) {
        // 40dp across, 16dp in from the edge, measured against Spotify. As the bar fills in, the
        // circle fades and the back arrow moves 7dp toward the edge.
        val filled = LocalBarFilled.current
        val shift = with(androidx.compose.ui.platform.LocalDensity.current) { 7.dp.toPx() }
        // No ripple circle when pressed, as on Spotify.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) {
        IconButton(
            onClick = onClick,
            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .size(40.dp)
                .graphicsLayer { if (leading) translationX = -shift * (filled?.invoke() ?: 0f) }
                // 40dp across, whatever room the button takes for touch (48dp), as Spotify's are.
                .drawBehind { drawCircle(Color.Black.copy(alpha = 0.35f * (1f - (filled?.invoke() ?: 0f))), radius = 20.dp.toPx()) },
        ) { Icon(icon, contentDescription = description) }
        }
    } else if (LocalFloeStyle.current.layout.circleButtons) {
        FilledIconButton(
            onClick = onClick,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) { Icon(icon, contentDescription = description) }
    } else {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = description) }
    }
}

/** A section title with "See all" at the end. */
@Composable
fun SeeAllHeader(title: String, onSeeAll: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (onSeeAll != null) TextButton(onClick = onSeeAll) { Text("See all") }
    }
}

/** Every album, a page at a time as you scroll, in the order [type] sets. */
@Composable
fun AlbumGrid(
    type: AlbumList,
    modifier: Modifier = Modifier,
    asList: Boolean = false,
    genre: String? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val app = LocalFloe.current
    val scope = rememberCoroutineScope()
    // What was loaded last time, so coming back from an album shows the same list at the same place.
    val keptKey = "$type|$genre"
    val kept = remember(type, genre) { KeptAlbums.get(keptKey, app.api) }
    val albums = remember(type, genre) { mutableStateListOf<Album>().apply { kept?.let { addAll(it.albums) } } }
    var done by remember(type, genre) { mutableStateOf(kept?.done ?: false) }
    // How far into the server's list the pages have reached (repeats are left out of [albums]).
    var reached by remember(type, genre) { mutableIntStateOf(kept?.reached ?: 0) }
    var loading by remember(type, genre) { mutableStateOf(false) }
    var problem by remember(type, genre) { mutableStateOf<String?>(null) }
    val page = 100
    fun more() {
        val api = app.api ?: return
        if (loading || done) return
        loading = true
        problem = null
        scope.launch {
            runCatching { api.albumList(type, page, reached, genre) }
                .onSuccess { got ->
                    reached += got.size
                    val seen = albums.mapTo(HashSet()) { it.id }
                    albums += got.filter { it.id !in seen }
                    // Random albums would repeat forever; one page is plenty.
                    if (got.size < page || type == AlbumList.RANDOM) done = true
                    if (type != AlbumList.RANDOM) KeptAlbums.put(keptKey, api, albums.toList(), done, reached)
                }
                .onFailure { problem = it.message ?: "Couldn't load the albums." }
            loading = false
        }
    }
    LaunchedEffect(type, genre) { if (albums.isEmpty()) more() }
    if (albums.isEmpty() && problem != null) {
        Problem(problem!!, modifier, onRetry = ::more)
        return
    }
    val nav = LocalNav.current
    val gridState = rememberLazyGridState()
    // Albums you've hidden stay out (they're under Your Library's Hidden filter).
    val hidden by app.library.hidden.collectAsState()
    var menuFor by remember { mutableStateOf<Album?>(null) }
    menuFor?.let { a ->
        androidx.compose.runtime.key(a.id) {
            com.floe.app.ui.screens.LibraryMenu(
                com.floe.app.ui.screens.LibraryItem(
                    "al-${a.id}", com.floe.app.ui.screens.LibraryType.ALBUM, a.id, a.name,
                    listOf("Album", a.artist).filter { it.isNotEmpty() }.joinToString(" · "), a.coverArt, a.starredAt,
                    com.floe.app.player.PlaySource("Album", a.name), album = a,
                ) { nav.album(a.id) },
                pinned = null, onDismiss = { menuFor = null }, onChanged = {},
            )
        }
    }
    // Fetch the next page well before the end, so a fast fling doesn't run out of list and stop.
    LaunchedEffect(gridState, type, genre) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            (albums.isNotEmpty() && last >= info.totalItemsCount - 40) to albums.size
        }
            .distinctUntilChanged()
            .collect { (nearEnd, _) -> if (nearEnd) more() }
    }
    LazyVerticalGrid(
        columns = if (asList) GridCells.Fixed(1) else GridCells.Adaptive(150.dp),
        modifier = modifier,
        state = gridState,
        contentPadding = PaddingValues(start = if (asList) 0.dp else 10.dp, end = if (asList) 0.dp else 10.dp, top = 4.dp, bottom = 4.dp + LocalBottomInset.current),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        items(albums.filter { it.id !in hidden }, key = { it.id }) { album ->
            if (asList) {
                LibraryRow(
                    album.name,
                    listOf("Album", album.artist).filter { it.isNotEmpty() }.joinToString(" · "),
                    onClick = { nav.album(album.id) },
                    onLongClick = { menuFor = album },
                ) { Cover(album.coverArt, 56.dp, shape = MaterialTheme.shapes.small) }
            } else {
                AlbumCard(album)
            }
        }
        if (!done) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "more-${albums.size}") {
                LaunchedEffect(albums.size) { more() }
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    if (problem != null) TextButton(onClick = ::more) { Text("Couldn't load more. Try again") }
                    else CircularProgressIndicator()
                }
            }
        } else if (albums.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Empty("No albums here", "Albums show up here once your server has some" +
                    if (type == AlbumList.STARRED) " liked." else if (type == AlbumList.RECENT || type == AlbumList.FREQUENT) " played." else ".")
            }
        }
    }
}

/**
 * The album lists loaded lately, by list and server, so a list you come back to (after opening an
 * album, say) is there at once and keeps its scroll position. Kept for a while, then loaded afresh.
 */
private object KeptAlbums {
    private class Kept(val api: Any, val albums: List<Album>, val done: Boolean, val reached: Int, val at: Long)
    private val kept = HashMap<String, Kept>()
    private const val FOR_MS = 30 * 60 * 1000L

    class Loaded(val albums: List<Album>, val done: Boolean, val reached: Int)

    fun get(key: String, api: Any?): Loaded? {
        val k = kept[key] ?: return null
        if (api == null || k.api !== api || System.currentTimeMillis() - k.at > FOR_MS) {
            kept.remove(key)
            return null
        }
        return Loaded(k.albums, k.done, k.reached)
    }

    fun put(key: String, api: Any, albums: List<Album>, done: Boolean, reached: Int) {
        kept[key] = Kept(api, albums, done, reached, System.currentTimeMillis())
    }
}
