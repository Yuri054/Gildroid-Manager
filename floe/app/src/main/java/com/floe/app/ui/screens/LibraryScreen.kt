@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.ui.components.roundClickable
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.outlined.GridView as OutlinedGridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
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
import com.floe.app.ui.components.IconButton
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.alpha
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Kind(val label: String) { PLAYLISTS("Playlists"), ALBUMS("Albums"), ARTISTS("Artists"), DOWNLOADED("Downloaded"), PODCASTS("Podcasts"), AUDIOBOOKS("Audiobooks"), HIDDEN("Hidden") }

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
    val grid by app.settings.libraryGrid.collectAsState()
    val pinsSection by app.settings.pinsSection.collectAsState()
    val pinsLayout by app.settings.pinsLayout.collectAsState()
    // The Library layout sheet, opened from the layout button by the sort row.
    var arranging by remember { mutableStateOf(false) }
    // Whether the list below starts with a Pins section, so the sort row reads "Pins" and the
    // sort moves down under them, as on Spotify.
    var pinsShown by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var newPlaylist by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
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
                        Box(Modifier.semantics { contentDescription = "Create" }) { MenuGlyphIcon(MenuGlyph.PLUS, 24.dp) }
                    }
                } else {
                    Avatar()
                    Spacer(Modifier.width(12.dp))
                    Text("Your Library", style = tabTitleStyle(), fontFamily = TitleFont, modifier = Modifier.weight(1f))
                    BarButton(Icons.Rounded.Search, "Find in Your Library") { finding = true }
                    BarButton(Icons.Rounded.Add, "Create") { creating = true }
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
            // Each shows once there's something under it, and only while Library layout has it on.
            val anyHidden = app.library.hidden.collectAsState().value.isNotEmpty() && app.settings.hiddenChip.collectAsState().value
            val anyBooks = app.savedBooks.books.collectAsState().value.isNotEmpty() && app.settings.booksChip.collectAsState().value
            val anyShows = app.podcasts.followed.collectAsState().value.isNotEmpty() && app.settings.podcasts.collectAsState().value && app.settings.podcastsChip.collectAsState().value
            // Downloaded shows once something is, so it can be found without a connection.
            val anyDownloads = app.downloads.lists.collectAsState().value.isNotEmpty()
            LaunchedEffect(anyHidden, anyBooks, anyShows, anyDownloads) {
                if ((kind == Kind.HIDDEN && !anyHidden) || (kind == Kind.AUDIOBOOKS && !anyBooks) || (kind == Kind.PODCASTS && !anyShows) || (kind == Kind.DOWNLOADED && !anyDownloads)) kind = null
            }
            Kind.entries.forEach { k ->
                if ((kind == null || kind == k) && (k != Kind.HIDDEN || anyHidden) && (k != Kind.AUDIOBOOKS || anyBooks) && (k != Kind.PODCASTS || anyShows) && (k != Kind.DOWNLOADED || anyDownloads)) {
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
        val everything = !(kind == Kind.ALBUMS && query.isBlank()) && kind != Kind.ARTISTS && kind != Kind.HIDDEN
        val pinsTop = pinsShown && everything && pinsSection && query.isBlank()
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
            if (pinsTop) {
                Text("Pins", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
            } else Row(
                Modifier.fillMaxHeight().roundClickable { sorting = true }.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MenuGlyphIcon(MenuGlyph.SORT, 17.dp)
                Spacer(Modifier.width(10.dp))
                Text(sort.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            // Shuffle all, moved here from Home, unless Library layout has it off.
            if (app.settings.libraryShuffle.collectAsState().value) {
                Box(
                    Modifier.size(32.dp).roundClickable { com.floe.app.ui.screens.shuffleAll(app) }
                        .semantics { contentDescription = "Shuffle all your music" },
                    contentAlignment = Alignment.Center,
                ) { Icon(com.floe.app.ui.components.FloeIcons.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
            }
            Box(
                Modifier.size(32.dp).roundClickable { arranging = true }
                    .semantics { contentDescription = "Library layout" },
                contentAlignment = Alignment.Center,
            ) {
                if (grid) Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(20.dp))
                else MenuGlyphIcon(MenuGlyph.GRID, 15.dp)
            }
        } else Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pinsTop) Text("Pins", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
            else TextButton(
                onClick = { sorting = true },
                colors = if (dense) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface) else ButtonDefaults.textButtonColors(),
            ) {
                Icon(if (dense) Icons.Rounded.SwapVert else Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(if (dense) 20.dp else 18.dp))
                Spacer(Modifier.width(6.dp))
                Text(sort.label, fontWeight = if (dense) FontWeight.SemiBold else null)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { arranging = true }) {
                Icon(
                    when {
                        grid -> Icons.AutoMirrored.Rounded.List
                        dense -> Icons.Outlined.OutlinedGridView
                        else -> Icons.Rounded.GridView
                    },
                    contentDescription = "Library layout",
                )
            }
        }
        val q = query.trim()
        when {
            // Finding among albums looks through the ones you've liked; the server's whole list is too long to narrow here.
            kind == Kind.ALBUMS && q.isEmpty() -> AlbumGrid(if (alphabetical) AlbumList.BY_NAME else AlbumList.RECENT, Modifier.fillMaxSize(), asList = !grid)
            kind == Kind.ARTISTS -> AllArtists(alphabetical, grid, q)
            kind == Kind.HIDDEN -> HiddenAlbums(alphabetical, grid, q)
            kind == Kind.DOWNLOADED -> DownloadedMusic(alphabetical, q)
            else -> Everything(
                kind, sort, grid, q,
                // Not while finding: then it's one list of whatever matches.
                pinsLayout = pinsLayout.takeIf { pinsSection && q.isEmpty() },
                onSort = { sorting = true },
                onPinsShown = { pinsShown = it },
            )
        }
        }
        }
    }
    if (creating) CreateSheet(onDismiss = { creating = false }, onPlaylist = { newPlaylist = true }, onFolder = { newFolder = true })
    if (newPlaylist) NewPlaylistDialog(onDone = { newPlaylist = false })
    if (newFolder) FolderNameDialog("New folder", "", onDismiss = { newFolder = false }) { name ->
        newFolder = false
        nav.folder(app.folders.create(name, null))
    }
    if (arranging) LayoutSheet(onDismiss = { arranging = false })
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
private fun Everything(
    kind: Kind?,
    sort: LibrarySort,
    grid: Boolean,
    query: String = "",
    /** With a Pins section, how it lays out ("LIST", "GRID" or "COMPACT"); null for none. */
    pinsLayout: String? = null,
    /** Opens the sort sheet, from the sort line under the Pins section. */
    onSort: () -> Unit = {},
    /** Tells Your Library whether the list starts with a Pins section. */
    onPinsShown: (Boolean) -> Unit = {},
    /** A folder's page: only what's in [folder]. Null: Your Library itself, without what's in folders. */
    folder: String? = null,
) {
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onPinsShown(false) } }
    val sideMenu = LocalFloeStyle.current.layout.initialAvatar
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader {
        val api = app.api ?: error("Not signed in.")
        // Your Library as it last loaded, kept on the phone by Floe itself, stands in when
        // neither the server nor its kept answers give one, so it still opens offline.
        try {
            coroutineScope {
                val playlists = async { api.playlists() }
                val starred = async { runCatching { api.starred() }.getOrNull() }
                val lists = playlists.await()
                LibraryLists(lists, importedAlbums(app, api, lists)) to starred.await()
            }.also { got -> withContext(Dispatchers.IO) { LibrarySnapshot.save(app, got) } }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            withContext(Dispatchers.IO) { LibrarySnapshot.read(app) } ?: throw e
        }
    }
    val order by app.library.order.collectAsState()
    val pins by app.library.pins.collectAsState()
    val stars by app.stars.collectAsState()
    val hidden by app.library.hidden.collectAsState()
    val savedBooks by app.savedBooks.books.collectAsState()
    val followedShows by app.podcasts.followed.collectAsState()
    val podcastsOn by app.settings.podcasts.collectAsState()
    val folders by app.folders.state.collectAsState()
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
            // Folders, kept on the phone: in Your Library a playlist in one shows only inside it
            // (finding still finds it), and a folder's page shows only what's in it.
            val finding = query.isNotEmpty()
            fun inView(p: com.floe.app.api.Playlist) = if (folder != null) folders.placed[p.id] == folder else finding || folders.placed[p.id] == null
            fun folderItem(f: com.floe.app.data.PlaylistFolders.Folder): LibraryItem {
                val inside = folders.within(f.id)
                val count = playlists.count { folders.placed[it.id] in inside }
                return LibraryItem(
                    "f-${f.id}", LibraryType.FOLDER, f.id, f.name, plural(count, "playlist"), null,
                    java.time.Instant.ofEpochMilli(f.at).toString(), null,
                ) { nav.folder(f.id) }
            }
            val all = if (folder != null) buildList {
                playlists.filter { inView(it) }.forEach { p ->
                    add(LibraryItem("p-${p.id}", LibraryType.PLAYLIST, p.id, p.name, "Playlist$dot" + if (encore) ownerOf(p.owner) else plural(p.songCount, "song"), p.coverArt, p.changed, PlaySource("Playlist", p.name, p.id), playlist = p) { nav.playlist(p.id) })
                }
                folders.children(folder).forEach { add(folderItem(it)) }
            } else buildList {
                // Liked songs sorts as the newest thing, so it stays near the top even unpinned.
                add(LibraryItem(LibraryOrder.LIKED, LibraryType.LIKED, "", "Liked songs", "Playlist$dot" + if (encore) myName else plural(starredCount, "song"), null, "9999", PlaySource("Your library", "Liked songs"), open = nav::starredSongs))
                (if (finding) folders.folders else folders.children(null)).forEach { add(folderItem(it)) }
                playlists.filter { inView(it) }.forEach { p ->
                    add(LibraryItem("p-${p.id}", LibraryType.PLAYLIST, p.id, p.name, "Playlist$dot" + if (encore) ownerOf(p.owner) else plural(p.songCount, "song"), p.coverArt, p.changed, PlaySource("Playlist", p.name, p.id), playlist = p) { nav.playlist(p.id) })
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
                // Audiobooks you've saved, kept on the phone.
                savedBooks.forEach { s ->
                    val b = s.book
                    add(LibraryItem(
                        "bk-${b.id}", LibraryType.BOOK, b.id, b.title,
                        listOf("Audiobook", b.author).filter { it.isNotEmpty() }.joinToString(dot),
                        b.cover, java.time.Instant.ofEpochMilli(s.at).toString(), PlaySource("Audiobook", b.title),
                    ) { nav.book(b.id) })
                }
                // Podcasts you follow, as on Spotify.
                if (podcastsOn) followedShows.forEach { f ->
                    val sh = f.show
                    add(LibraryItem(
                        "pc-${sh.id}", LibraryType.PODCAST, sh.id, sh.title,
                        listOf("Podcast", sh.author).filter { it.isNotEmpty() }.joinToString(dot),
                        sh.artwork, java.time.Instant.ofEpochMilli(f.at).toString(), null,
                    ) { nav.podcast(sh.id) })
                }
            }
            // Albums you've hidden are under the Hidden filter instead.
            val arranged = arrange(all.filter { it.type != LibraryType.ALBUM || it.id !in hidden }, sort, order, pins)
            val shown = arranged.filter { e -> fits(kind, e.type) && found(query, e.title, e.subtitle) }
            val list: List<LibraryItem> = if (dragKey != null) live else shown
            val pinSet = pins.toSet()
            // Dragging needs everything in view: not while finding.
            // Nor in a folder: Custom order is Your Library's own.
            val canDrag = query.isEmpty() && folder == null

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
            val showStats = folder == null && kind == null && !sideMenu && found(query, "Your stats")
            // A Pins section: what's pinned first, in its own layout, then the sort and the rest.
            val pinned = if (pinsLayout != null) list.filter { it.key in pinSet } else emptyList()
            val sectioned = pinned.isNotEmpty()
            LaunchedEffect(sectioned) { onPinsShown(sectioned) }
            val rest = if (sectioned) list.filter { it.key !in pinSet } else list
            // What each place in the grid holds, for the scroll handle's label.
            val slots: List<LibraryItem?> = buildList {
                if (sectioned) { addAll(pinned); add(null) }
                if (showStats) add(null)
                addAll(rest)
            }
            val pinsAs = if (sectioned) pinsLayout else null
            val padded = grid || pinsAs == "GRID" || pinsAs == "COMPACT"
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            // One grid holds every layout: its columns are split finely enough that a list row
            // spans them all, a grid card a third or so, a compact card a quarter.
            val room = (maxWidth - if (padded) 20.dp else 0.dp).value
            val gridCols = maxOf(1, (room / 110f).toInt())
            val compactCols = maxOf(2, (room / 80f).toInt())
            val used = buildList {
                add(1)
                if (grid) add(gridCols)
                when (pinsAs) { "GRID" -> add(gridCols); "COMPACT" -> add(compactCols) }
            }
            val total = used.fold(1) { a, b -> a / gcd(a, b) * b }
            fun spanOf(layout: String) = when (layout) {
                "GRID" -> total / gridCols
                "COMPACT" -> total / compactCols
                else -> total
            }
            val main = if (grid) "GRID" else "LIST"
            EntryGrid(
                grid, state,
                columns = if (sectioned) GridCells.Fixed(total) else null,
                padded = padded,
                label = if (sort == LibrarySort.CUSTOM) null else { i ->
                    slots.getOrNull(i)?.let { scrollLabel(it.title, it.sortDate, sort == LibrarySort.ALPHABETICAL) }
                },
            ) {
                // A list row in a padded grid reaches the edges all the same.
                val wide = if (padded) Modifier.layout { m, c ->
                    val extra = 20.dp.roundToPx()
                    val w = c.maxWidth + extra
                    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
                    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
                } else Modifier
                @Composable
                fun androidx.compose.foundation.lazy.grid.LazyGridItemScope.Entry(e: LibraryItem, layout: String) {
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
                    when (layout) {
                        "COMPACT" -> CompactEntry(e, press = press, modifier = held)
                        "GRID" -> EntryView(e, true, pinned = e.key in pinSet, press = press, modifier = held)
                        else -> EntryView(e, false, pinned = e.key in pinSet, press = press, modifier = held.then(wide))
                    }
                }
                if (sectioned) {
                    items(pinned, key = { it.key }, span = { GridItemSpan(spanOf(pinsAs!!)) }) { e ->
                        Entry(e, pinsAs!!)
                    }
                    item(key = "sort", span = { GridItemSpan(maxLineSpan) }) { SortLine(sort, onSort, Modifier.then(wide)) }
                }
                if (showStats) {
                    item(key = "stats", span = { GridItemSpan(if (sectioned) spanOf(main) else 1) }) {
                        if (grid) {
                            CoverCard("Your stats", "Top artists, songs and Floe Rewind", onClick = nav::stats) { IconCover(Icons.Rounded.Insights, null, it, shape = MaterialTheme.shapes.medium) }
                        } else {
                            LibraryRow("Your stats", "Top artists, songs and Floe Rewind", onClick = nav::stats, modifier = if (sectioned) wide else Modifier) { IconCover(Icons.Rounded.Insights, rowCoverSize()) }
                        }
                    }
                }
                items(rest, key = { it.key }, span = { GridItemSpan(if (sectioned) spanOf(main) else 1) }) { e ->
                    Entry(e, main)
                }
                val nothingElse = shown.none { it.type != LibraryType.LIKED }
                if (folder != null && shown.isEmpty() && query.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Empty("Nothing in this folder yet", "Move playlists here from their menu, or tap + to make one here.")
                    }
                } else if (query.isNotEmpty() && shown.isEmpty() && !showStats) {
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
    Kind.PLAYLISTS -> type == LibraryType.PLAYLIST || type == LibraryType.FOLDER
    Kind.ALBUMS -> type == LibraryType.ALBUM
    Kind.ARTISTS -> type == LibraryType.ARTIST
    Kind.AUDIOBOOKS -> type == LibraryType.BOOK
    Kind.PODCASTS -> type == LibraryType.PODCAST
    Kind.HIDDEN -> false
    Kind.DOWNLOADED -> false
}

/**
 * What's downloaded, from the phone alone, so it shows and plays without a connection: the
 * downloaded lists (they open their pages, which show what the server last said), then every
 * downloaded song, newest list first or A to Z.
 */
@Composable
private fun DownloadedMusic(alphabetical: Boolean, query: String = "") {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val lists by app.downloads.lists.collectAsState()
    val have by app.downloads.songs.collectAsState()
    val coming by app.downloads.progress.collectAsState()
    val info by app.downloads.info.collectAsState()
    val names by app.downloads.names.collectAsState()
    val dot = if (LocalFloeStyle.current.layout.listHeader == "find") " • " else " · "
    if (lists.isEmpty()) {
        Empty("Nothing downloaded yet", "Tap the arrow on an album, a playlist or Liked songs to keep it on this phone. It shows here, and plays without a connection.")
        return
    }
    // Lists in the order they were downloaded, newest first; songs downloaded one by one aren't lists.
    val listKeys = lists.keys.filter { it == "liked" || it.startsWith("album:") || it.startsWith("playlist:") || it.startsWith("show:") }.reversed()
    fun counted(key: String): String {
        val ids = lists[key].orEmpty()
        val done = ids.count { it in have }
        return if (done >= ids.size) plural(ids.size, "song") else "$done of ${ids.size} downloaded"
    }
    val items = listKeys.mapNotNull { key ->
        val name = names[key]
        when {
            key == "liked" -> LibraryItem("dl-liked", LibraryType.LIKED, "", "Liked songs", "Playlist$dot" + counted(key), null, "", PlaySource("Your library", "Liked songs"), open = nav::starredSongs)
            key.startsWith("album:") -> {
                val id = key.removePrefix("album:")
                val first = lists[key].orEmpty().firstNotNullOfOrNull { info[it] }
                val title = name?.title ?: first?.album ?: return@mapNotNull null
                LibraryItem("dl-$key", LibraryType.ALBUM, id, title, listOfNotNull("Album", first?.artist?.ifEmpty { null }, counted(key)).joinToString(dot), name?.cover ?: first?.coverArt, "", PlaySource("Album", title)) { nav.album(id) }
            }
            key.startsWith("show:") -> {
                val id = key.removePrefix("show:")
                val title = name?.title ?: return@mapNotNull null
                LibraryItem("dl-$key", LibraryType.PLAYLIST, id, title, "Podcast$dot" + counted(key).replace("song", "episode"), name.cover, "", PlaySource("Podcast", title)) { nav.podcast(id) }
            }
            else -> {
                val id = key.removePrefix("playlist:")
                val title = name?.title ?: return@mapNotNull null
                LibraryItem("dl-$key", LibraryType.PLAYLIST, id, title, "Playlist$dot" + counted(key), name?.cover, "", PlaySource("Playlist", title)) { nav.playlist(id) }
            }
        }
    }.filter { found(query, it.title, it.subtitle) }
    // Every downloaded song Floe knows the details of; the order lists put them in, else A to Z.
    val order = lists.values.reversed().flatten().distinct()
    val songs = order.filter { it in have }.mapNotNull { info[it] }
        .filter { found(query, it.title, it.artist, it.album) }
        .let { if (alphabetical) it.sortedBy { s -> s.title.lowercase() } else it }
    val unknown = have.keys.count { it !in info }
    val source = PlaySource("Your library", "Downloaded")
    EntryGrid(false) {
        items(items, key = { it.key }) { e ->
            EntryView(e, grid = false, pinned = false, press = rememberLibraryPress(e.key, onTap = e.open, onMenu = {}, onDragStart = null))
        }
        item(key = "dl-songs", span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Songs" + if (songs.isNotEmpty()) " (${songs.size})" else "",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                if (songs.isNotEmpty()) TextButton(onClick = { app.player.play(songs, shuffle = true, source = source) }) { Text("Shuffle") }
            }
        }
        if (coming.isNotEmpty() || unknown > 0) item(key = "dl-note", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                listOfNotNull(
                    if (coming.isNotEmpty()) "${plural(coming.size, "song")} still downloading" else null,
                    if (unknown > 0) "${plural(unknown, "downloaded song")} will show once Floe has looked them up" else null,
                ).joinToString(". "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        itemsIndexed(songs, key = { _, s -> "dl-s-" + s.id }) { i, s ->
            com.floe.app.ui.components.SongRow(s, onClick = { app.player.play(songs, i, source = source) })
        }
    }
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
    /** Columns of its own, for a grid that mixes layouts (a Pins section); null to follow [grid]. */
    columns: GridCells? = null,
    /** Whether it's inset at the sides, as a grid is. */
    padded: Boolean = grid,
    /** Where in the list an item's index is, for the scroll handle's label (null for none). */
    label: ((Int) -> String?)? = null,
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = state,
            columns = columns ?: if (grid) GridCells.Adaptive(110.dp) else GridCells.Fixed(1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = if (padded) 10.dp else 0.dp, end = if (padded) 10.dp else 0.dp, top = if (LocalFloeStyle.current.layout.listHeader == "find") 0.dp else 4.dp, bottom = 4.dp + LocalBottomInset.current),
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
            else if (e.type == LibraryType.FOLDER) FolderCover(null, it, shape = MaterialTheme.shapes.medium)
            else Cover(e.coverArt, null, it, shape = if (e.round) CircleShape else MaterialTheme.shapes.medium)
        }
    } else {
        LibraryRow(e.title, e.subtitle, onClick = e.open, modifier = modifier, current = current, press = press, pinned = pinned) {
            if (e.type == LibraryType.LIKED) LikedCover(rowCoverSize())
            else if (e.type == LibraryType.FOLDER) FolderCover(rowCoverSize(), shape = MaterialTheme.shapes.small)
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
fun NewPlaylistDialog(onDone: () -> Unit, folder: String? = null) {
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
                    .onSuccess { id -> if (id != null) { if (folder != null) app.folders.movePlaylist(id, folder); nav.playlist(id) } else app.say("Made the playlist $n") }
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
                        .onSuccess { id -> if (id != null) { if (folder != null) app.folders.movePlaylist(id, folder); nav.playlist(id) } else app.say("Made the playlist $n") }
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

/** Your Library's playlists and likes as they last loaded, in filesDir/library.json. */
private object LibrarySnapshot {
    private fun file(app: com.floe.app.FloeApp) = java.io.File(app.filesDir, "library.json")

    fun save(app: com.floe.app.FloeApp, got: Pair<LibraryLists, com.floe.app.api.Starred?>) {
        runCatching {
            val (lists, starred) = got
            val o = org.json.JSONObject()
                .put("playlists", org.json.JSONArray(lists.playlists.map { it.toJson() }))
                .put("albums", org.json.JSONObject().apply { lists.albums.forEach { (k, v) -> put(k, v.toJson()) } })
            if (starred != null) o.put(
                "starred",
                org.json.JSONObject()
                    .put("artists", org.json.JSONArray(starred.artists.map { it.toJson() }))
                    .put("albums", org.json.JSONArray(starred.albums.map { it.toJson() }))
                    .put("songs", org.json.JSONArray(starred.songs.map { it.toJson() })),
            )
            val f = file(app)
            val tmp = java.io.File(f.path + ".tmp")
            tmp.writeText(o.toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    fun read(app: com.floe.app.FloeApp): Pair<LibraryLists, com.floe.app.api.Starred?>? = runCatching {
        val o = org.json.JSONObject(file(app).readText())
        fun <T> list(a: org.json.JSONArray?, f: (org.json.JSONObject) -> T): List<T> =
            if (a == null) emptyList() else (0 until a.length()).mapNotNull { i -> runCatching { f(a.getJSONObject(i)) }.getOrNull() }
        val albums = o.optJSONObject("albums")?.let { m -> m.keys().asSequence().associateWith { com.floe.app.api.Album.from(m.getJSONObject(it)) } }.orEmpty()
        val starred = o.optJSONObject("starred")?.let { s ->
            com.floe.app.api.Starred(
                list(s.optJSONArray("artists"), com.floe.app.api.Artist::from),
                list(s.optJSONArray("albums"), com.floe.app.api.Album::from),
                list(s.optJSONArray("songs"), com.floe.app.api.Song::from),
            )
        }
        LibraryLists(list(o.optJSONArray("playlists"), com.floe.app.api.Playlist::from), albums) to starred
    }.getOrNull()
}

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
                val asked = runCatching { api.search(p.name, artists = 0, albums = 10, songs = 0).albums }
                val match = asked.getOrNull()
                    ?.firstOrNull { it.name.trim().equals(p.name.trim(), ignoreCase = true) && it.songCount == p.songCount && p.songCount > 0 }
                // Kept even when the search fails, so a broken search isn't tried on every visit;
                // but not when it couldn't be asked at all (offline, or reading from the phone).
                val unasked = asked.exceptionOrNull().let { it is java.io.IOException && it !is com.floe.app.api.SubsonicException }
                if (!unasked) {
                    val line = if (match == null) p.changed else listOf(p.changed, match.id, match.name, match.artist, match.coverArt.orEmpty()).joinToString("\t")
                    prefs.edit().putString(p.id, line).apply()
                }
                match
            }
            a?.let { p.id to it }
        }
    }.awaitAll().filterNotNull().toMap()
    found
}

private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

/**
 * A pinned thing in the Pins section's compact layout: a small cover over its name and what it
 * is, four to a row, as on Spotify.
 */
@Composable
private fun CompactEntry(e: LibraryItem, press: Modifier, modifier: Modifier = Modifier) {
    val current = e.source?.let { isSource(it.kind, it.name) } == true
    Column(modifier.clip(MaterialTheme.shapes.small).then(press).padding(4.dp)) {
        val cover = Modifier.fillMaxWidth().aspectRatio(1f)
        if (e.type == LibraryType.LIKED) LikedCover(null, cover, shape = MaterialTheme.shapes.small)
        else if (e.type == LibraryType.FOLDER) FolderCover(null, cover, shape = MaterialTheme.shapes.small)
        else Cover(e.coverArt, null, cover, shape = if (e.round) CircleShape else MaterialTheme.shapes.small)
        Spacer(Modifier.height(6.dp))
        Text(
            e.title,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
            fontWeight = FontWeight.SemiBold,
            color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            e.subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The sort, as its own line under the Pins section: it moves down there from the top. */
@Composable
private fun SortLine(sort: LibrarySort, onSort: () -> Unit, modifier: Modifier = Modifier) {
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    Row(modifier.fillMaxWidth().padding(start = if (encore) 12.dp else 4.dp, top = 8.dp, bottom = 4.dp).height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.fillMaxHeight().roundClickable(onClick = onSort).padding(horizontal = if (encore) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (encore) MenuGlyphIcon(MenuGlyph.SORT, 17.dp)
            else Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(sort.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Your Library's layout, as Spotify's "Library layout" sheet has it: a list or a grid, and
 * whether what's pinned gets a section of its own, in a list, a grid or compact.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LayoutSheet(onDismiss: () -> Unit) {
    val settings = LocalFloe.current.settings
    val grid by settings.libraryGrid.collectAsState()
    val pinsOn by settings.pinsSection.collectAsState()
    val pinsLayout by settings.pinsLayout.collectAsState()
    val booksChip by settings.booksChip.collectAsState()
    val podcastsChip by settings.podcastsChip.collectAsState()
    val hiddenChip by settings.hiddenChip.collectAsState()
    val shuffleOn by settings.libraryShuffle.collectAsState()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(
            "Library layout",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        )
        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        LayoutChoices(
            listOf("LIST" to "List", "GRID" to "Grid"),
            chosen = if (grid) "GRID" else "LIST",
            enabled = true,
            onPick = { settings.setLibraryGrid(it == "GRID") },
        )
        androidx.compose.material3.HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            modifier = Modifier.padding(top = 16.dp),
        )
        LayoutSwitch("Pins section", "Show your pinned items in a separate shelf", pinsOn, settings::setPinsSection)
        LayoutChoices(
            listOf("LIST" to "List", "GRID" to "Grid", "COMPACT" to "Compact"),
            chosen = pinsLayout,
            enabled = pinsOn,
            onPick = settings::setPinsLayout,
        )
        androidx.compose.material3.HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            modifier = Modifier.padding(top = 16.dp),
        )
        LayoutSwitch("Audiobooks filter", "Show the Audiobooks pill once you've saved a book", booksChip, settings::setBooksChip)
        LayoutSwitch("Podcasts filter", "Show the Podcasts pill once you follow a show", podcastsChip, settings::setPodcastsChip)
        LayoutSwitch("Hidden filter", "Show the Hidden pill once you've hidden an album", hiddenChip, settings::setHiddenChip)
        LayoutSwitch("Shuffle button", "Shuffle all your music from beside the layout button", shuffleOn, settings::setLibraryShuffle)
        Spacer(Modifier.height(24.dp))
        }
    }
}

/** A setting of the Library layout sheet: its name and what it does, with a switch. */
@Composable
private fun LayoutSwitch(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        com.floe.app.ui.components.FloeSwitch(checked = on, onCheckedChange = onChange)
    }
}

/** A card of layouts side by side, each a phone drawn in that layout over its name and a radio button. */
@Composable
private fun LayoutChoices(options: List<Pair<String, String>>, chosen: String, enabled: Boolean, onPick: (String) -> Unit) {
    Row(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(if (options.size > 2) 6.dp else 36.dp, Alignment.CenterHorizontally),
    ) {
        options.forEach { (id, name) ->
            val on = id == chosen
            val tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            Column(
                Modifier.width(80.dp).clip(MaterialTheme.shapes.small)
                    .then(if (enabled) Modifier.clickable { onPick(id) } else Modifier)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PhoneGlyph(id, tint)
                Spacer(Modifier.height(8.dp))
                Text(name, style = MaterialTheme.typography.labelMedium, color = tint)
                androidx.compose.material3.RadioButton(
                    selected = on,
                    onClick = if (enabled) ({ onPick(id) }) else null,
                    enabled = enabled,
                    colors = androidx.compose.material3.RadioButtonDefaults.colors(
                        selectedColor = MaterialTheme.colorScheme.primary,
                        unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledSelectedColor = MaterialTheme.colorScheme.primary,
                        disabledUnselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/** A small phone outline with a list, a grid or a compact grid on its screen. */
@Composable
private fun PhoneGlyph(layout: String, tint: Color) {
    androidx.compose.foundation.Canvas(Modifier.size(28.dp, 52.dp)) {
        val u = size.width / 28f
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.6f * u)
        drawRoundRect(tint, topLeft = Offset(u, u), size = androidx.compose.ui.geometry.Size(26f * u, 50f * u), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.5f * u), style = stroke)
        // The screen's contents, from a little under the top.
        val left = 5.5f * u
        val top = 9f * u
        val width = 17f * u
        fun box(x: Float, y: Float, w: Float, h: Float) =
            drawRoundRect(tint, topLeft = Offset(x, y), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.8f * u))
        when (layout) {
            "LIST" -> repeat(5) { i ->
                val y = top + i * 6.5f * u
                box(left, y, 4f * u, 4f * u)
                box(left + 5.5f * u, y + 0.8f * u, width - 5.5f * u, 1.2f * u)
                box(left + 5.5f * u, y + 2.6f * u, (width - 5.5f * u) * 0.6f, 0.9f * u)
            }
            "GRID" -> for (r in 0 until 3) for (c in 0 until 3) {
                val side = (width - 2f * u) / 3f
                box(left + c * (side + u), top + r * (side + 2.6f * u), side, side)
            }
            else -> for (r in 0 until 4) for (c in 0 until 4) {
                val side = (width - 3f * 0.9f * u) / 4f
                box(left + c * (side + 0.9f * u), top + r * (side + 1.8f * u), side, side)
            }
        }
    }
}

/**
 * A folder of playlists, as Spotify's (the user's screenshots of 2026-12-16): back, its name big
 * and bold, then its menu, + (a playlist or folder made inside it) and play (every playlist in
 * it, in order); under them the sort, then what's in it.
 */
@Composable
fun FolderScreen(id: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val folders by app.folders.state.collectAsState()
    val folder = folders.folder(id)
    LaunchedEffect(folder == null) { if (folder == null) nav.back() }
    if (folder == null) return
    val sortName by app.library.sort.collectAsState()
    val sort = LibrarySort.entries.firstOrNull { it.name == sortName } ?: LibrarySort.RECENTS
    val grid by app.settings.libraryGrid.collectAsState()
    var sorting by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var newPlaylist by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Spacer(Modifier.width(8.dp))
            Text(
                folder.name, style = tabTitleStyle(), fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More options") }
            IconButton(onClick = { creating = true }) {
                Box(Modifier.semantics { contentDescription = "Create in this folder" }) { MenuGlyphIcon(MenuGlyph.PLUS, 24.dp) }
            }
            IconButton(onClick = { playFolder(app, id) }) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Play the folder", modifier = Modifier.size(30.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SortLine(sort, onSort = { sorting = true }, modifier = Modifier.weight(1f))
            Box(
                Modifier.padding(top = 4.dp).size(32.dp).roundClickable { app.settings.setLibraryGrid(!grid) }
                    .semantics { contentDescription = if (grid) "Show as a list" else "Show as a grid" },
                contentAlignment = Alignment.Center,
            ) {
                if (grid) Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(20.dp))
                else MenuGlyphIcon(MenuGlyph.GRID, 15.dp)
            }
        }
        Box(Modifier.weight(1f)) { Everything(null, sort, grid, folder = id) }
    }
    if (menu) {
        val item = LibraryItem("f-$id", LibraryType.FOLDER, id, folder.name, plural(folders.count(id), "playlist"), null, "", null) {}
        LibraryMenu(item, pinned = "f-$id" in app.library.pins.collectAsState().value, onDismiss = { menu = false }, onChanged = {})
    }
    if (creating) CreateSheet(onDismiss = { creating = false }, onPlaylist = { newPlaylist = true }, onFolder = { newFolder = true })
    if (newPlaylist) NewPlaylistDialog(onDone = { newPlaylist = false }, folder = id)
    if (newFolder) FolderNameDialog("New folder", "", onDismiss = { newFolder = false }) { name ->
        newFolder = false
        nav.folder(app.folders.create(name, id))
    }
    if (sorting) {
        SortSheet(LibrarySort.entries.map { it.label }, sort.ordinal, onPick = { i -> app.library.setSort(LibrarySort.entries[i].name) }, onDismiss = { sorting = false })
    }
}

/** Plays every playlist in folder [id], its folders' too, one after another. */
private fun playFolder(app: com.floe.app.FloeApp, id: String) {
    val api = app.api ?: return
    val state = app.folders.state.value
    val ids = state.within(id)
    val name = state.folder(id)?.name ?: "Folder"
    app.scope.launch {
        val lists = runCatching { api.playlists() }.getOrDefault(emptyList()).filter { state.placed[it.id] in ids }
        if (lists.isEmpty()) { app.say("Nothing in this folder yet"); return@launch }
        val songs = lists.flatMap { p -> runCatching { api.playlist(p.id).songs }.getOrDefault(emptyList()) }
        if (songs.isEmpty()) app.say("Nothing to play in this folder")
        else app.player.play(songs, 0, source = PlaySource("Folder", name))
    }
}
