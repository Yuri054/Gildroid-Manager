@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.ui.components.MenuGlyph
import com.floe.app.ui.components.MenuGlyphIcon
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.tabTitleStyle
import com.floe.app.ui.components.isSource
import com.floe.app.ui.components.Pill
import com.floe.app.ui.components.LikedCover
import com.floe.app.ui.components.NamePlaylistPage
import com.floe.app.ui.components.nextPlaylistName
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.Avatar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.outlined.GridView as OutlinedGridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import com.floe.app.data.LibraryOrder
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.floe.app.api.Album
import com.floe.app.api.AlbumList
import com.floe.app.api.Artist
import com.floe.app.ui.components.BarButton
import com.floe.app.ui.components.AlbumGrid
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.CoverCard
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.IconCover
import com.floe.app.ui.components.LibraryRow
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.plural
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.theme.TitleFont
import com.floe.app.ui.theme.TitleWeight
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private enum class Kind(val label: String) { PLAYLISTS("Playlists"), ALBUMS("Albums"), ARTISTS("Artists"), HIDDEN("Hidden") }

private enum class LibrarySort(val label: String) { RECENTS("Recents"), ALPHABETICAL("Alphabetical"), CUSTOM("Custom order") }

/** Scrolls Spotify's sort row away with Your Library's list; set only in that look. */
private val LocalSortScroll = androidx.compose.runtime.compositionLocalOf<androidx.compose.ui.input.nestedscroll.NestedScrollConnection?> { null }

/** Your playlists and what you've starred, filtered by kind, in a list or a grid. */
@Composable
fun LibraryScreen(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    var kind by rememberSaveable { mutableStateOf<Kind?>(null) }
    val sortName by app.library.sort.collectAsState()
    val sort = LibrarySort.entries.firstOrNull { it.name == sortName } ?: LibrarySort.RECENTS
    val alphabetical = sort == LibrarySort.ALPHABETICAL
    var sorting by remember { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var finding by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val dense = LocalFloeStyle.current.layout.initialAvatar
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    BackHandler(finding) { finding = false; query = "" }

    Column(modifier.fillMaxSize()) {
        if (finding) {
            // Finding: the title gives way to a field that narrows everything below as you type.
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { finding = false; query = "" }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Stop finding") }
                Row(
                    Modifier.weight(1f).height(40.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Find in Your Library", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BasicTextField(
                            query, { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(20.dp).clickable { query = "" })
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(if (encore) 52.dp else 64.dp).padding(start = 16.dp, end = if (encore) 0.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (encore) {
                    // Measured against Spotify: a 32dp picture, the title 16dp from it, and thin
                    // search and plus icons, the plus 13dp from the edge.
                    Avatar(size = 32.dp)
                    Spacer(Modifier.width(16.dp))
                    Text("Your Library", style = tabTitleStyle(), fontFamily = TitleFont, modifier = Modifier.weight(1f))
                    IconButton(onClick = { finding = true }) {
                        Box(Modifier.semantics { contentDescription = "Find in Your Library" }) { MenuGlyphIcon(MenuGlyph.SEARCH, 24.dp) }
                    }
                    IconButton(onClick = { creating = true }) {
                        Box(Modifier.semantics { contentDescription = "New playlist" }) { MenuGlyphIcon(MenuGlyph.PLUS, 24.dp) }
                    }
                } else {
                    Avatar()
                    Spacer(Modifier.width(12.dp))
                    Text("Your Library", style = tabTitleStyle(), fontFamily = TitleFont, modifier = Modifier.weight(1f))
                    BarButton(Icons.Rounded.Search, "Find in Your Library") { finding = true }
                    BarButton(Icons.Rounded.Add, "New playlist") { creating = true }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = if (encore) 8.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (kind != null) {
                IconButton(onClick = { kind = null }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Show everything", modifier = Modifier.size(18.dp))
                }
            }
            val anyHidden = app.library.hidden.collectAsState().value.isNotEmpty()
            Kind.entries.forEach { k ->
                // Hidden shows only once something is.
                if ((kind == null || kind == k) && (k != Kind.HIDDEN || anyHidden || kind == k)) {
                    if (LocalFloeStyle.current.layout.chipsHeader) {
                        Pill(k.label, selected = kind == k, compact = true) { kind = if (kind == k) null else k }
                    } else {
                        FilterChip(selected = kind == k, onClick = { kind = if (kind == k) null else k }, label = { Text(k.label) }, shape = CircleShape)
                    }
                }
            }
        }
        if (encore) Spacer(Modifier.height(11.dp))
        // Spotify's header ends 11dp under the chips in a soft shadow, 4dp deep, that stays put
        // as the list scrolls under it.
        // In Spotify the sort row is the list's first line: it scrolls away with the list and only
        // comes back with the list's top.
        val sortShift = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        val sortHeight = remember { androidx.compose.runtime.mutableIntStateOf(0) }
        LaunchedEffect(kind, grid, sort, finding) { sortShift.floatValue = 0f }
        val sortScroll = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (available.y >= 0f) return Offset.Zero
                    val before = sortShift.floatValue
                    sortShift.floatValue = (before + available.y).coerceAtLeast(-sortHeight.intValue.toFloat())
                    return Offset(0f, sortShift.floatValue - before)
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (available.y <= 0f) return Offset.Zero
                    val before = sortShift.floatValue
                    sortShift.floatValue = (before + available.y).coerceAtMost(0f)
                    return Offset(0f, sortShift.floatValue - before)
                }
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalSortScroll provides sortScroll.takeIf { encore }) {
        Column(
            Modifier.weight(1f).then(
                if (encore) Modifier.nestedScroll(sortScroll).drawWithContent {
                    drawContent()
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.5f),
                            1f to Color.Transparent,
                            endY = 4.dp.toPx(),
                        ),
                        size = androidx.compose.ui.geometry.Size(size.width, 4.dp.toPx()),
                    )
                } else Modifier,
            ),
        ) {
        if (encore) Row(
            // Measured against Spotify: further below the chips, nearer the list, with thin icons.
            Modifier
                .clipToBounds()
                .layout { measurable, constraints ->
                    val p = measurable.measure(constraints)
                    sortHeight.intValue = p.height
                    val shift = sortShift.floatValue.roundToInt()
                    layout(p.width, (p.height + shift).coerceAtLeast(0)) { p.place(0, shift) }
                }
                .fillMaxWidth().padding(top = 11.dp, start = 12.dp, end = 8.dp).height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.fillMaxHeight().clip(CircleShape).clickable { sorting = true }.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MenuGlyphIcon(MenuGlyph.SORT, 17.dp)
                Spacer(Modifier.width(10.dp))
                Text(sort.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            // Shuffle all, moved here from Home.
            Box(
                Modifier.size(32.dp).clip(CircleShape).clickable { com.floe.app.ui.screens.shuffleAll(app) }
                    .semantics { contentDescription = "Shuffle all your music" },
                contentAlignment = Alignment.Center,
            ) { Icon(com.floe.app.ui.components.FloeIcons.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.size(32.dp).clip(CircleShape).clickable { grid = !grid }
                    .semantics { contentDescription = if (grid) "Show as a list" else "Show as a grid" },
                contentAlignment = Alignment.Center,
            ) {
                if (grid) Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(20.dp))
                else MenuGlyphIcon(MenuGlyph.GRID, 15.dp)
            }
        } else Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { sorting = true },
                colors = if (dense) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface) else ButtonDefaults.textButtonColors(),
            ) {
                Icon(if (dense) Icons.Rounded.SwapVert else Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(if (dense) 20.dp else 18.dp))
                Spacer(Modifier.width(6.dp))
                Text(sort.label, fontWeight = if (dense) FontWeight.SemiBold else null)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { grid = !grid }) {
                Icon(
                    when {
                        grid -> Icons.AutoMirrored.Rounded.List
                        dense -> Icons.Outlined.OutlinedGridView
                        else -> Icons.Rounded.GridView
                    },
                    contentDescription = if (grid) "Show as a list" else "Show as a grid",
                )
            }
        }
        val q = query.trim()
        when {
            // Finding among albums looks through the ones you've liked; the server's whole list is too long to narrow here.
            kind == Kind.ALBUMS && q.isEmpty() -> AlbumGrid(if (alphabetical) AlbumList.BY_NAME else AlbumList.RECENT, Modifier.fillMaxSize(), asList = !grid)
            kind == Kind.ARTISTS -> AllArtists(alphabetical, grid, q)
            kind == Kind.HIDDEN -> HiddenAlbums(alphabetical, grid, q)
            else -> Everything(kind, sort, grid, q)
        }
        }
        }
    }
    if (creating) NewPlaylistDialog(onDone = { creating = false })
    if (sorting) {
        SortSheet(LibrarySort.entries.map { it.label }, sort.ordinal, onPick = { i ->
            app.library.setSort(LibrarySort.entries[i].name)
            if (LibrarySort.entries[i] == LibrarySort.CUSTOM && app.library.order.value.isEmpty()) {
                app.say("Long-press and drag to put things where you want them")
            }
        }, onDismiss = { sorting = false })
    }
}

@Composable
private fun Everything(kind: Kind?, sort: LibrarySort, grid: Boolean, query: String = "") {
    val sideMenu = LocalFloeStyle.current.layout.initialAvatar
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader {
        val api = app.api ?: error("Not signed in.")
        coroutineScope {
            val playlists = async { api.playlists() }
            val starred = async { runCatching { api.starred() }.getOrNull() }
            val lists = playlists.await()
            LibraryLists(lists, importedAlbums(app, api, lists)) to starred.await()
        }
    }
    val order by app.library.order.collectAsState()
    val pins by app.library.pins.collectAsState()
    val stars by app.stars.collectAsState()
    val hidden by app.library.hidden.collectAsState()
    val state = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var menuFor by remember { mutableStateOf<LibraryItem?>(null) }
    // While something's picked up: what's shown, in the order it's being dragged into, and where
    // the picked-up thing started and how far the finger has taken it.
    val live = remember { mutableStateListOf<LibraryItem>() }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragFrom by remember { mutableStateOf(Offset.Zero) }
    var dragBy by remember { mutableStateOf(Offset.Zero) }

    PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = loader.reload, modifier = Modifier.fillMaxSize()) {
        // Inside the pull to refresh, so a pull down shows the sort row again before it refreshes.
        Box(LocalSortScroll.current?.let { Modifier.nestedScroll(it) } ?: Modifier) {
        Loaded(loader) { (lists, starred) ->
            val playlists = lists.playlists.filter { it.id !in lists.albums }
            val starredCount = starred?.songs?.size ?: 0
            val encore = LocalFloeStyle.current.layout.listHeader == "find"
            val dot = if (encore) " • " else " · "
            // Spotify names a playlist's owner rather than counting its songs: you by the name
            // you chose, anyone else by their account's.
            val chosenName by app.settings.displayName.collectAsState()
            val me = app.settings.server.value?.user.orEmpty()
            val myName = chosenName.ifEmpty { me }.ifEmpty { "You" }
            fun ownerOf(owner: String) = if (owner.isEmpty() || owner == me) myName else owner
            val all = buildList {
                // Liked songs sorts as the newest thing, so it stays near the top even unpinned.
                add(LibraryItem(LibraryOrder.LIKED, LibraryType.LIKED, "", "Liked songs", "Playlist$dot" + if (encore) myName else plural(starredCount, "song"), null, "9999", PlaySource("Your library", "Liked songs"), open = nav::starredSongs))
                playlists.forEach { p ->
                    add(LibraryItem("p-${p.id}", LibraryType.PLAYLIST, p.id, p.name, "Playlist$dot" + if (encore) ownerOf(p.owner) else plural(p.songCount, "song"), p.coverArt, p.changed, PlaySource("Playlist", p.name), playlist = p) { nav.playlist(p.id) })
                }
                // What you've just taken out of your library goes at once.
                starred?.albums?.filter { stars[it.id] != false }?.forEach { a ->
                    add(LibraryItem("al-${a.id}", LibraryType.ALBUM, a.id, a.name, "Album$dot${a.artist}", a.coverArt, a.starredAt, PlaySource("Album", a.name), album = a) { nav.album(a.id) })
                }
                // A playlist the server made from an album's own playlist file shows as that album.
                val starredAlbums = starred?.albums?.map { it.id }.orEmpty().toSet()
                lists.playlists.forEach { p ->
                    val a = lists.albums[p.id] ?: return@forEach
                    if (a.id in starredAlbums) return@forEach
                    add(LibraryItem("al-${a.id}", LibraryType.ALBUM, a.id, a.name, "Album$dot${a.artist}", a.coverArt, p.changed, PlaySource("Album", a.name), album = a) { nav.album(a.id) })
                }
                starred?.artists?.filter { stars[it.id] != false }?.forEach { a ->
                    add(LibraryItem("ar-${a.id}", LibraryType.ARTIST, a.id, a.name, "Artist", a.coverArt, a.starredAt, PlaySource("Artist", a.name)) { nav.artist(a.id) })
                }
            }
            // Albums you've hidden are under the Hidden filter instead.
            val arranged = arrange(all.filter { it.type != LibraryType.ALBUM || it.id !in hidden }, sort, order, pins)
            val shown = arranged.filter { e -> fits(kind, e.type) && found(query, e.title, e.subtitle) }
            val list: List<LibraryItem> = if (dragKey != null) live else shown
            val pinSet = pins.toSet()
            // Dragging needs everything in view: not while finding.
            val canDrag = query.isEmpty()

            // Moves the picked-up thing to wherever the finger has taken it, among its own kind
            // of thing: pinned among pinned, the rest among the rest.
            fun moveUnderFinger() {
                val key = dragKey ?: return
                val visible = state.layoutInfo.visibleItemsInfo
                val me = visible.firstOrNull { it.key == key } ?: return
                val centre = dragFrom + dragBy + Offset(me.size.width / 2f, me.size.height / 2f)
                val target = visible.firstOrNull {
                    it.key != key && centre.x >= it.offset.x && centre.x < it.offset.x + it.size.width &&
                        centre.y >= it.offset.y && centre.y < it.offset.y + it.size.height
                } ?: return
                val from = live.indexOfFirst { it.key == key }
                val to = live.indexOfFirst { it.key == target.key }
                if (from < 0 || to < 0 || (key in pinSet) != (live[to].key in pinSet)) return
                // A lazy grid keeps its first item in place, so moving that one would scroll the
                // grid with it: hold the scroll where it is instead.
                val first = state.firstVisibleItemIndex
                val firstOffset = state.firstVisibleItemScrollOffset
                live.add(to, live.removeAt(from))
                if (me.index == first || target.index == first) scope.launch { state.scrollToItem(first, firstOffset) }
            }

            // Lets go: the new order becomes Custom order, kept on this phone.
            fun drop() {
                val moved = live.map { it.key }
                if (moved != shown.map { it.key }) {
                    val chosen = moved.toSet()
                    val next = moved.iterator()
                    // Only what's shown was moved; everything else keeps its place around it.
                    val merged = arranged.map { if (it.key in chosen) next.next() else it.key }
                    app.library.setOrder(merged)
                    app.library.setPins(merged.filter { it in pinSet })
                    if (sort != LibrarySort.CUSTOM) app.library.setSort(LibrarySort.CUSTOM.name)
                }
                dragKey = null
            }

            // Held near the top or bottom, the list scrolls to take it further.
            LaunchedEffect(dragKey) {
                if (dragKey == null) return@LaunchedEffect
                val edge = with(density) { 72.dp.toPx() }
                val fastest = with(density) { 10.dp.toPx() }
                while (dragKey != null) {
                    val info = state.layoutInfo
                    val me = info.visibleItemsInfo.firstOrNull { it.key == dragKey }
                    if (me != null) {
                        val top = dragFrom.y + dragBy.y
                        val bottom = top + me.size.height
                        val speed = when {
                            top < info.viewportStartOffset + edge -> -fastest * ((info.viewportStartOffset + edge - top) / edge).coerceIn(0f, 1f)
                            bottom > info.viewportEndOffset - edge -> fastest * ((bottom - info.viewportEndOffset + edge) / edge).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        if (speed != 0f) {
                            state.scrollBy(speed)
                            moveUnderFinger()
                        }
                    }
                    withFrameNanos { }
                }
            }

            // With a side menu, your stats live there instead.
            val showStats = kind == null && !sideMenu && found(query, "Your stats")
            val skip = if (showStats) 1 else 0
            EntryGrid(grid, state, label = if (sort == LibrarySort.CUSTOM) null else { i ->
                list.getOrNull(i - skip)?.let { scrollLabel(it.title, it.sortDate, sort == LibrarySort.ALPHABETICAL) }
            }) {
                if (showStats) {
                    item(key = "stats") {
                        if (grid) {
                            CoverCard("Your stats", "Top artists, songs and Floe Rewind", onClick = nav::stats) { IconCover(Icons.Rounded.Insights, null, it, shape = MaterialTheme.shapes.medium) }
                        } else {
                            LibraryRow("Your stats", "Top artists, songs and Floe Rewind", onClick = nav::stats) { IconCover(Icons.Rounded.Insights, rowCoverSize()) }
                        }
                    }
                }
                items(list, key = { it.key }) { e ->
                    val dragging = e.key == dragKey
                    val press = rememberLibraryPress(
                        e.key,
                        onTap = e.open,
                        onMenu = { menuFor = e },
                        onDragStart = if (!canDrag) null else {
                            {
                                val me = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == e.key }
                                if (me != null) {
                                    live.clear()
                                    live.addAll(shown)
                                    dragFrom = Offset(me.offset.x.toFloat(), me.offset.y.toFloat())
                                    dragBy = Offset.Zero
                                    dragKey = e.key
                                }
                            }
                        },
                        onDrag = { d ->
                            dragBy += d
                            moveUnderFinger()
                        },
                        onDragEnd = { drop() },
                    )
                    val held = if (dragging) {
                        Modifier
                            .zIndex(1f)
                            .graphicsLayer {
                                val me = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == e.key }
                                if (me != null) {
                                    translationX = dragFrom.x + dragBy.x - me.offset.x
                                    translationY = dragFrom.y + dragBy.y - me.offset.y
                                }
                                shadowElevation = 12.dp.toPx()
                                shape = RoundedCornerShape(8.dp)
                                clip = true
                            }
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    } else {
                        Modifier.animateItem()
                    }
                    EntryView(e, grid, pinned = e.key in pinSet, press = press, modifier = held)
                }
                val nothingElse = shown.none { it.type != LibraryType.LIKED }
                if (query.isNotEmpty() && shown.isEmpty() && !showStats) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Empty("Nothing matches \"$query\"", "Try another name, or search all your music from Search.")
                    }
                } else if (nothingElse && kind == Kind.PLAYLISTS) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Empty("No playlists yet", "Tap + to make one, or add songs to one from their menu.")
                    }
                } else if (nothingElse && starredCount == 0 && query.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Empty("Make it yours", "Like albums, artists and songs, or make playlists, and they'll gather here.")
                    }
                }
            }
        }
    }
    }
    menuFor?.let { item ->
        key(item.key) {
            LibraryMenu(item, pinned = item.key in pins, onDismiss = { menuFor = null }, onChanged = loader.reload)
        }
    }
}

/** Your Library in the order you chose, with what's pinned first in the order you pinned it. */
private fun arrange(all: List<LibraryItem>, sort: LibrarySort, order: List<String>, pins: List<String>): List<LibraryItem> {
    val sorted = when (sort) {
        LibrarySort.RECENTS -> all.sortedByDescending { it.sortDate }
        LibrarySort.ALPHABETICAL -> all.sortedBy { it.title.lowercase() }
        LibrarySort.CUSTOM -> {
            // Anything new since you arranged it goes on top, newest first.
            val place = order.withIndex().associate { (i, k) -> k to i }
            val (placed, fresh) = all.partition { it.key in place }
            fresh.sortedByDescending { it.sortDate } + placed.sortedBy { place.getValue(it.key) }
        }
    }
    val pinPlace = pins.withIndex().associate { (i, k) -> k to i }
    val (pinned, rest) = sorted.partition { it.key in pinPlace }
    return pinned.sortedBy { pinPlace.getValue(it.key) } + rest
}

/** Whether something of [type] belongs under the [kind] chip. */
private fun fits(kind: Kind?, type: LibraryType) = when (kind) {
    null -> true
    Kind.PLAYLISTS -> type == LibraryType.PLAYLIST
    Kind.ALBUMS -> type == LibraryType.ALBUM
    Kind.ARTISTS -> type == LibraryType.ARTIST
    Kind.HIDDEN -> false
}

/** The albums you've hidden, newest hidden last unless sorted A to Z; the menu unhides them. */
@Composable
private fun HiddenAlbums(alphabetical: Boolean, grid: Boolean, query: String = "") {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val hidden by app.library.hidden.collectAsState()
    val dot = if (LocalFloeStyle.current.layout.listHeader == "find") " • " else " · "
    val albums = hidden.values.filter { found(query, it.name, it.artist) }
        .let { if (alphabetical) it.sortedBy { a -> a.name.lowercase() } else it.reversed() }
    if (hidden.isEmpty()) {
        Empty("Nothing hidden", "Hide an album from its menu and it moves here. It and its songs show nowhere else.")
        return
    }
    var menuFor by remember { mutableStateOf<LibraryItem?>(null) }
    EntryGrid(grid, label = { i -> albums.getOrNull(i)?.let { scrollLabel(it.name, "", alphabetical) } }) {
        items(albums, key = { it.id }) { a ->
            val album = Album(a.id, a.name, a.artist, coverArt = a.coverArt)
            val item = LibraryItem("al-${a.id}", LibraryType.ALBUM, a.id, a.name, listOf("Album", a.artist).filter { it.isNotEmpty() }.joinToString(dot), a.coverArt, "", PlaySource("Album", a.name), album = album) { nav.album(a.id) }
            EntryView(item, grid, pinned = false, press = rememberLibraryPress(item.key, onTap = item.open, onMenu = { menuFor = item }, onDragStart = null))
        }
    }
    menuFor?.let { item -> key(item.key) { LibraryMenu(item, pinned = null, onDismiss = { menuFor = null }, onChanged = {}) } }
}

@Composable
private fun AllArtists(alphabetical: Boolean, grid: Boolean, query: String = "") {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader { app.api?.artists().orEmpty() }
    PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = loader.reload, modifier = Modifier.fillMaxSize()) {
        // Inside the pull to refresh, so a pull down shows the sort row again before it refreshes.
        Box(LocalSortScroll.current?.let { Modifier.nestedScroll(it) } ?: Modifier) {
        Loaded(loader) { artists ->
            if (artists.isEmpty()) {
                Empty("No artists yet", "Artists show up once your server has music.")
                return@Loaded
            }
            // "Recents" puts the artists you've starred first, latest first.
            val shown = artists.filter { found(query, it.name) }
            val encore = LocalFloeStyle.current.layout.listHeader == "find"
            val dot = if (encore) " • " else " · "
            // Spotify names a playlist's owner rather than counting its songs: you by the name
            // you chose, anyone else by their account's.
            val chosenName by app.settings.displayName.collectAsState()
            val me = app.settings.server.value?.user.orEmpty()
            val myName = chosenName.ifEmpty { me }.ifEmpty { "You" }
            fun ownerOf(owner: String) = if (owner.isEmpty() || owner == me) myName else owner
            val sorted = if (alphabetical) shown.sortedBy { it.name.lowercase() }
            else shown.sortedWith(compareByDescending<Artist> { it.starredAt }.thenBy { it.name.lowercase() })
            var menuFor by remember { mutableStateOf<LibraryItem?>(null) }
            EntryGrid(grid, label = { i -> sorted.getOrNull(i)?.let { scrollLabel(it.name, it.starredAt, alphabetical) } }) {
                items(sorted, key = { it.id }) { a ->
                    val item = LibraryItem("ar-${a.id}", LibraryType.ARTIST, a.id, a.name, if (a.albumCount > 0) "Artist$dot${plural(a.albumCount, "album")}" else "Artist", a.coverArt, a.starredAt, PlaySource("Artist", a.name)) { nav.artist(a.id) }
                    EntryView(item, grid, pinned = false, press = rememberLibraryPress(item.key, onTap = item.open, onMenu = { menuFor = item }, onDragStart = null))
                }
            }
            menuFor?.let { item -> key(item.key) { LibraryMenu(item, pinned = null, onDismiss = { menuFor = null }, onChanged = loader.reload) } }
        }
    }
    }
}

@Composable
private fun EntryGrid(
    grid: Boolean,
    state: androidx.compose.foundation.lazy.grid.LazyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(),
    /** Where in the list an item's index is, for the scroll handle's label (null for none). */
    label: ((Int) -> String?)? = null,
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = state,
            columns = if (grid) GridCells.Adaptive(110.dp) else GridCells.Fixed(1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = if (grid) 10.dp else 0.dp, end = if (grid) 10.dp else 0.dp, top = if (LocalFloeStyle.current.layout.listHeader == "find") 0.dp else 4.dp, bottom = 4.dp + LocalBottomInset.current),
            content = content,
        )
        // A handle to drag through a long list, showing the date or letter you're at (just the
        // handle in your own order, which has neither).
        com.floe.app.ui.components.FastScroller(state, LocalBottomInset.current, label ?: { null })
    }
}

/** The scroll handle's label for an item: its month in Recents, its first letter A to Z. */
private fun scrollLabel(title: String, date: String, alphabetical: Boolean): String? {
    if (alphabetical) {
        val c = title.trim().firstOrNull()?.uppercaseChar() ?: return null
        return if (c.isLetter()) c.toString() else "#"
    }
    val y = date.take(4).toIntOrNull() ?: return null
    val m = date.drop(5).take(2).toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    if (date.length < 7 || y < 1900) return null
    return java.time.Month.of(m).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()) + " " + y
}

@Composable
private fun EntryView(e: LibraryItem, grid: Boolean, pinned: Boolean, press: Modifier, modifier: Modifier = Modifier) {
    val current = e.source?.let { isSource(it.kind, it.name) } == true
    if (grid) {
        CoverCard(e.title, e.subtitle, onClick = e.open, modifier = modifier, round = e.round, current = current, press = press, pinned = pinned) {
            if (e.type == LibraryType.LIKED) LikedCover(null, it, shape = MaterialTheme.shapes.medium)
            else Cover(e.coverArt, null, it, shape = if (e.round) CircleShape else MaterialTheme.shapes.medium)
        }
    } else {
        LibraryRow(e.title, e.subtitle, onClick = e.open, modifier = modifier, current = current, press = press, pinned = pinned) {
            if (e.type == LibraryType.LIKED) LikedCover(rowCoverSize())
            else Cover(e.coverArt, rowCoverSize(), shape = if (e.round) CircleShape else MaterialTheme.shapes.small)
        }
    }
}

/** Whether any of [texts] has [query] in it (everything does when there's no query). */
private fun found(query: String, vararg texts: String) = query.isEmpty() || texts.any { it.contains(query, ignoreCase = true) }

/** Covers in Your Library's list: bigger in a dense theme, as its rows are. */
@Composable
private fun rowCoverSize() = when {
    LocalFloeStyle.current.layout.listHeader == "find" -> 66.dp
    LocalFloeStyle.current.layout.initialAvatar -> 64.dp
    else -> 56.dp
}

/** Names a new, empty playlist and opens it. */
@Composable
fun NewPlaylistDialog(onDone: () -> Unit) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    var name by remember { mutableStateOf("") }
    if (LocalFloeStyle.current.layout.initialAvatar) {
        // A whole page for the name, with a numbered one ready to keep or type over.
        var suggested by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) { suggested = nextPlaylistName(runCatching { app.api?.playlists().orEmpty() }.getOrDefault(emptyList())) }
        NamePlaylistPage(suggested, onCancel = onDone) { n ->
            val api = app.api
            if (api != null) app.scope.launch {
                runCatching { api.createPlaylist(n, emptyList()) }
                    .onSuccess { id -> if (id != null) nav.playlist(id) else app.say("Made the playlist $n") }
                    .onFailure { app.say(it.message ?: "Couldn't make the playlist") }
            }
            onDone()
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("New playlist") },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(onClick = {
                val api = app.api
                val n = name.trim().ifEmpty { "New playlist" }
                if (api != null) app.scope.launch {
                    runCatching { api.createPlaylist(n, emptyList()) }
                        .onSuccess { id -> if (id != null) nav.playlist(id) else app.say("Made the playlist $n") }
                        .onFailure { app.say(it.message ?: "Couldn't make the playlist") }
                }
                onDone()
            }) { Text("Make it") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** Your playlists, and the albums some of them are copies of (by playlist id). */
private class LibraryLists(val playlists: List<com.floe.app.api.Playlist>, val albums: Map<String, com.floe.app.api.Album>)

/**
 * Playlists that are an album over again: Navidrome makes a playlist of any playlist file in your
 * music folders, and albums often come with one. Same name, same number of songs: it's the album.
 * What each playlist turned out to be is kept, so each is only looked up once (and again if it changes).
 */
private suspend fun importedAlbums(app: com.floe.app.FloeApp, api: com.floe.app.api.Subsonic, playlists: List<com.floe.app.api.Playlist>): Map<String, com.floe.app.api.Album> = coroutineScope {
    val prefs = app.getSharedPreferences("playlist_albums", android.content.Context.MODE_PRIVATE)
    val found = playlists.map { p ->
        async {
            val saved = prefs.getString(p.id, null)?.split('\t')
            val a = if (saved != null && saved[0] == p.changed) {
                if (saved.size >= 5) com.floe.app.api.Album(saved[1], com.floe.app.api.Renames.album(saved[1], saved[2]), artist = saved[3], coverArt = saved[4].ifEmpty { null }, songCount = p.songCount) else null
            } else {
                val match = runCatching { api.search(p.name, artists = 0, albums = 10, songs = 0).albums }.getOrNull()
                    ?.firstOrNull { it.name.trim().equals(p.name.trim(), ignoreCase = true) && it.songCount == p.songCount && p.songCount > 0 }
                // Kept even when the search fails, so a broken search isn't tried on every visit.
                val line = if (match == null) p.changed else listOf(p.changed, match.id, match.name, match.artist, match.coverArt.orEmpty()).joinToString("\t")
                prefs.edit().putString(p.id, line).apply()
                match
            }
            a?.let { p.id to it }
        }
    }.awaitAll().filterNotNull().toMap()
    found
}
