package com.floe.app.ui.screens

import androidx.activity.compose.BackHandler
import com.floe.app.ui.components.roundClickable
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.floe.app.api.Song
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.LocalFloe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One of the playlist's tool pills: an icon and a word, filled in the accent when [on]. */
@Composable
private fun ToolPill(
    label: String,
    icon: ImageVector,
    on: Boolean = false,
    /** The colour when [on] with white on it, as Liked songs' Filter is; else the accent. */
    onTint: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val onFill = onTint ?: scheme.primary
    val onInk = if (onTint != null) androidx.compose.ui.graphics.Color.White else scheme.onPrimary
    Row(
        Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(if (on) onFill else scheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .padding(start = 9.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) onInk else scheme.onSurface, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (on) onInk else scheme.onSurface)
    }
}

/**
 * Liked songs' pills, as on Spotify's: Add, Filter (in [tint] while the genre bar is up), Sort and
 * Select, in a row that scrolls sideways.
 */
@Composable
internal fun LikedTools(
    filtering: Boolean,
    /** A genre's picked: Sort and Select give way to "Make this a playlist", as on Spotify. */
    narrowed: Boolean,
    selecting: Boolean,
    tint: androidx.compose.ui.graphics.Color,
    onAdd: () -> Unit,
    onFilter: () -> Unit,
    onSort: () -> Unit,
    onSelect: () -> Unit,
    onMakePlaylist: () -> Unit,
) {
    val scroll = rememberScrollState()
    // Selecting brings Select into view, as Spotify's row slides along to it.
    LaunchedEffect(selecting) { if (selecting) scroll.animateScrollTo(scroll.maxValue) else scroll.animateScrollTo(0) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 21.dp, bottom = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ToolPill("Add", Icons.Rounded.Add, onClick = onAdd)
        ToolPill("Filter", Icons.Rounded.Tune, on = filtering, onTint = tint, onClick = onFilter)
        androidx.compose.animation.AnimatedContent(
            narrowed,
            transitionSpec = {
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(120)) togetherWith
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90))
            },
            label = "liked-tools",
        ) { genre ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (genre) {
                    ToolPill("Make this a playlist", Icons.Outlined.MusicNote, onClick = onMakePlaylist)
                } else {
                    ToolPill("Sort", Icons.AutoMirrored.Rounded.Sort, onClick = onSort)
                    ToolPill("Select", Icons.Outlined.Checklist, on = selecting, onTint = tint, onClick = onSelect)
                }
            }
        }
    }
}

/** Add, Edit, Name & details, Sort and Select, in a row that scrolls sideways. */
@Composable
internal fun PlaylistTools(
    selecting: Boolean,
    onAdd: () -> Unit,
    onEdit: () -> Unit,
    onDetails: () -> Unit,
    onSort: () -> Unit,
    onSelect: () -> Unit,
) {
    Row(
        // Measured against Spotify: 32dp pills, their middles 57dp under Play's, the songs 37dp below.
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 21.dp, bottom = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ToolPill("Add", Icons.Rounded.Add, onClick = onAdd)
        ToolPill("Edit", Icons.Rounded.Menu, onClick = onEdit)
        ToolPill("Name & details", Icons.Outlined.Edit, onClick = onDetails)
        ToolPill("Sort", Icons.AutoMirrored.Rounded.Sort, onClick = onSort)
        ToolPill("Select", Icons.Outlined.Checklist, on = selecting, onClick = onSelect)
    }
}

/**
 * A page over everything, with its own back arrow and title. [content] is told how much room to
 * leave at the bottom for the navigation buttons (or the keyboard), so a list can run on under them.
 * Encore, measured against Spotify's "Add to this playlist": a #282828 bar 53dp tall that runs up
 * under the status bar, the title in 17sp bold.
 */
@Composable
private fun FullPage(title: String, onClose: () -> Unit, action: (@Composable () -> Unit)? = null, content: @Composable (bottom: androidx.compose.ui.unit.Dp) -> Unit) {
    // The page's own window doesn't always hear how tall the system bars are, which left its
    // search field under the navigation buttons; the app's window always does, so take the
    // larger of the two.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val appTop = WindowInsets.statusBars.getTop(density)
    val appBottom = WindowInsets.navigationBars.getBottom(density)
    val encore = com.floe.app.ui.theme.LocalFloeStyle.current.layout.listHeader == "find"
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            var v: android.view.ViewParent? = view.parent
            while (v != null && v !is androidx.compose.ui.window.DialogWindowProvider) v = v.parent
            (v as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
                w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                @Suppress("DEPRECATION")
                w.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                w.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (android.os.Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
            }
        }
        val top = maxOf(WindowInsets.statusBars.getTop(density), appTop)
        val bottom = maxOf(WindowInsets.navigationBars.getBottom(density), appBottom, WindowInsets.ime.getBottom(density))
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(if (encore) Modifier.background(Color(0xFF282828)) else Modifier)
                        .padding(top = with(density) { top.toDp() })
                        .height(if (encore) 53.dp else 56.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                    Text(
                        title,
                        style = if (encore) MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp) else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) { action?.invoke() }
                }
                Box(Modifier.weight(1f)) { content(with(density) { bottom.toDp() }) }
            }
        }
    }
}

@Composable
private fun SongLine(
    song: Song,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    previewing: Boolean = false,
    onPreview: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    // Wide: Spotify's, the cover 16dp from the edge and the plus 17dp from the other.
    Row(modifier.fillMaxWidth().height(64.dp).padding(start = if (wide) 16.dp else 12.dp, end = if (wide) 4.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(4.dp)) }
        if (onPreview == null) {
            Cover(song.coverArt, 48.dp, shape = RoundedCornerShape(4.dp))
        } else {
            // Spotify's add page: a white play mark on each cover plays a preview of the song.
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(4.dp)).clickable(onClick = onPreview)
                    .semantics { contentDescription = if (previewing) "Stop the preview" else "Preview ${song.title}" },
                contentAlignment = Alignment.Center,
            ) {
                Cover(song.coverArt, 48.dp, shape = RoundedCornerShape(4.dp))
                Icon(
                    if (previewing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

internal enum class AddFrom(val label: String) {
    SUGGESTED("Suggested"), LIKED("Liked songs"),
    // Liked songs' own, as on Spotify's "Add to Liked Songs".
    MOST_PLAYED("Most played"), SONGS("Songs"), RECENT("Recently played"),
    SEARCH("Search"),
}

/** A playlist's sources: suggestions and your liked songs. */
internal val PlaylistSources = listOf(AddFrom.SUGGESTED, AddFrom.LIKED)

/** Liked songs' sources, as Spotify's: what you play most, any songs, and what you played lately. */
internal val LikedSources = listOf(AddFrom.MOST_PLAYED, AddFrom.SONGS, AddFrom.RECENT)

/** Songs from the albums of [list], most played first when [byPlays]. */
private suspend fun songsOfAlbums(api: com.floe.app.api.Subsonic, list: com.floe.app.api.AlbumList, byPlays: Boolean): List<Song> {
    val albums = api.albumList(list, 8)
    val songs = albums.flatMap { runCatching { api.album(it.id).songs }.getOrDefault(emptyList()) }
    return (if (byPlays) songs.sortedByDescending { it.playCount } else songs).take(60)
}

/**
 * What the "Add to this playlist" page has: where its songs are from, the songs, which you've
 * added and how far you've scrolled. Kept by the screen that opens the page, so the page keeps
 * them all when the screen behind it changes (a song you add shows up there at once).
 */
internal class AddPageState(already: Set<String>, val sources: List<AddFrom> = PlaylistSources) {
    /** What's in the list already, as it was when the page opened. */
    val already: Set<String> = already
    var from by mutableStateOf(sources.first())
    var query by mutableStateOf("")
    var songs by mutableStateOf<List<Song>?>(null)
    /** Which source and search [songs] came from, so coming back to the page doesn't ask again. */
    var loadedFor: Pair<AddFrom, String>? = null
    val added = mutableStateListOf<String>()
    val list = androidx.compose.foundation.lazy.LazyListState()
}

/** The page's state for as long as it's open: a new one each time [open] turns true. */
@Composable
internal fun rememberAddPageState(open: Boolean, sources: List<AddFrom> = PlaylistSources, already: () -> Set<String>): AddPageState? {
    val state = remember(open) { if (open) AddPageState(already(), sources) else null }
    return state
}

/**
 * "Add to this playlist": songs to add with a plus each (a tick once added), from suggestions,
 * your liked songs, or a search at the bottom. [onClose] says whether anything was added.
 */
@Composable
internal fun AddToThisPlaylistPage(playlistId: String, state: AddPageState, onClose: (added: Boolean) -> Unit) {
    val app = LocalFloe.current
    AddToThisPlaylistPage(state, add = { song -> app.api?.let { it.know(listOf(song)); it.addToPlaylist(playlistId, listOf(song.id)) } ?: error("Not signed in.") }, onClose = onClose)
}

/**
 * The same page for any list: [add] puts a song in it (Liked songs likes it). [showLiked] offers
 * your liked songs as a source, which Liked songs itself leaves out.
 */
@Composable
internal fun AddToThisPlaylistPage(
    state: AddPageState,
    showLiked: Boolean = true,
    title: String = "Add to this playlist",
    add: suspend (Song) -> Unit,
    onClose: (added: Boolean) -> Unit,
) {
    val app = LocalFloe.current
    val from = state.from
    val query = state.query
    val songs = state.songs
    val added = state.added
    val already = state.already
    BackHandler { onClose(added.isNotEmpty()) }
    LaunchedEffect(from, query) {
        val api = app.api ?: return@LaunchedEffect
        if (state.songs != null && state.loadedFor == (from to query)) return@LaunchedEffect
        state.songs = null
        state.songs = try {
            when (from) {
                AddFrom.SUGGESTED, AddFrom.SONGS -> api.randomSongs(50)
                AddFrom.LIKED -> api.starred().songs
                AddFrom.MOST_PLAYED -> songsOfAlbums(api, com.floe.app.api.AlbumList.FREQUENT, byPlays = true)
                AddFrom.RECENT -> songsOfAlbums(api, com.floe.app.api.AlbumList.RECENT, byPlays = false)
                AddFrom.SEARCH -> if (query.isBlank()) emptyList() else { delay(300); api.search(query.trim(), artists = 0, albums = 0, songs = 50).songs }
            }.filter { it.id !in already }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        state.loadedFor = from to query
        state.list.scrollToItem(0)
    }
    // Previews: a 30-second clip from about a third of the way in, as the preview feed plays,
    // one at a time, over whatever was playing.
    val context = androidx.compose.ui.platform.LocalContext.current
    var previewing by remember { mutableStateOf<String?>(null) }
    val previewPlayer = remember { androidx.media3.exoplayer.ExoPlayer.Builder(context).build() }
    androidx.compose.runtime.DisposableEffect(previewPlayer) {
        val ended = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_ENDED) previewing = null
            }
        }
        previewPlayer.addListener(ended)
        onDispose { previewPlayer.removeListener(ended); previewPlayer.release() }
    }
    LaunchedEffect(previewing) {
        if (previewing != null) { delay(30_000); previewPlayer.stop(); previewing = null }
    }
    fun preview(song: Song) {
        if (previewing == song.id) { previewPlayer.stop(); previewing = null; return }
        val srv = app.settings.server.value ?: return
        if (app.player.state.value.playing) app.player.toggle()
        val length = song.duration * 1000L
        val start = if (length > 60_000) length * 3 / 10 else 0L
        val url = srv.streamUrl(song.id, 96) + if (start > 0) "&timeOffset=${start / 1000}" else ""
        previewPlayer.setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
        previewPlayer.prepare()
        previewPlayer.play()
        previewing = song.id
    }
    fun addSong(song: Song) {
        if (song.id in added) return
        added += song.id
        app.scope.launch {
            runCatching { add(song) }.onFailure {
                added -= song.id
                app.say(it.message ?: "Couldn't add ${song.title}")
            }
        }
    }
    val encore = com.floe.app.ui.theme.LocalFloeStyle.current.layout.listHeader == "find"
    FullPage(title, onClose = { onClose(added.isNotEmpty()) }) { bottom ->
        // Measured against Spotify: pills 32dp tall, 8dp under the bar; the list runs on under a
        // 48dp field that floats 8dp above the navigation buttons, 16dp in from each side.
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.sources.filter { showLiked || it != AddFrom.LIKED }.forEach { f ->
                    com.floe.app.ui.components.Pill(f.label, from == f && query.isBlank()) { state.query = ""; state.from = f }
                }
            }
            Box(Modifier.weight(1f)) {
                val list = songs
                val fieldRoom = bottom + 8.dp + 48.dp + 8.dp
                when {
                    list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    list.isEmpty() -> Text(
                        if (from == AddFrom.SEARCH) "No songs match “${query.trim()}”" else "Nothing to add from here",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    else -> LazyColumn(Modifier.fillMaxSize(), state = state.list, contentPadding = PaddingValues(bottom = fieldRoom)) {
                        items(list, key = { it.id }) { s ->
                            val done = s.id in added
                            SongLine(s, Modifier.clickable { addSong(s) }, wide = encore, previewing = previewing == s.id, onPreview = { preview(s) }) {
                                IconButton(onClick = { addSong(s) }) {
                                    com.floe.app.ui.components.PlusCheck(done, size = if (encore) 22.dp else 26.dp, contentDescription = if (done) "Added" else "Add ${s.title}")
                                }
                            }
                        }
                    }
                }
                val scheme = MaterialTheme.colorScheme
                // What scrolls under the field fades into the page.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(fieldRoom)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, scheme.surface.copy(alpha = 0.85f)))),
                )
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = bottom + 8.dp)
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(if (encore) Color(0xFF1F1F1F) else scheme.surfaceContainerHighest)
                        .then(if (encore) Modifier.border(1.dp, Color(0xFF363636), CircleShape) else Modifier)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("What would you like to add?", style = MaterialTheme.typography.bodyLarge, color = if (encore) Color(0xFFB3B3B3) else scheme.onSurfaceVariant)
                        BasicTextField(
                            query,
                            { state.query = it; state.from = if (it.isBlank()) state.sources.first() else AddFrom.SEARCH },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                            cursorBrush = SolidColor(scheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * "Edit playlist": the songs in their order, each with a minus to take it out and a handle to
 * drag it somewhere else. Nothing changes until Save, which writes the new order to the server.
 */
@Composable
internal fun EditPlaylistPage(songs: List<Song>, onCancel: () -> Unit, onSave: (List<Song>) -> Unit) {
    val list = remember { mutableStateListOf<Song>().apply { addAll(songs) } }
    var changed by remember { mutableStateOf(false) }
    var dragging by remember { mutableIntStateOf(-1) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 64.dp.toPx() }
    BackHandler(onBack = onCancel)
    FullPage("Edit playlist", onClose = onCancel, action = {
        Text(
            "Save",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.roundClickable(enabled = changed) { onSave(list.toList()) }.padding(12.dp),
        )
    }) { bottom ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            // Keyed by place too: a playlist can hold the same song twice.
            itemsIndexed(list, key = { i, s -> "${s.id}-${System.identityHashCode(s)}" }) { i, s ->
                val lifted = i == dragging
                SongLine(
                    s,
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) offset else 0f; shadowElevation = if (lifted) 12f else 0f }
                        .background(if (lifted) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface),
                    leading = {
                        IconButton(onClick = { list.removeAt(i); changed = true }) {
                            Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Take out ${s.title}")
                        }
                    },
                ) {
                    Box(
                        Modifier.size(48.dp).pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { dragging = list.indexOfFirst { it === s }; offset = 0f },
                                onDragEnd = { dragging = -1; offset = 0f },
                                onDragCancel = { dragging = -1; offset = 0f },
                            ) { change, amount ->
                                change.consume()
                                offset += amount.y
                                val at = dragging
                                if (at < 0) return@detectDragGestures
                                if (offset > rowPx / 2 && at < list.lastIndex) {
                                    list.add(at + 1, list.removeAt(at)); dragging = at + 1; offset -= rowPx; changed = true
                                } else if (offset < -rowPx / 2 && at > 0) {
                                    list.add(at - 1, list.removeAt(at)); dragging = at - 1; offset += rowPx; changed = true
                                }
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.DragHandle, contentDescription = "Drag to move ${s.title}")
                    }
                }
            }
        }
    }
}

/** What to do with the songs you've picked: take them out, add them to a playlist, or queue them. */
@Composable
internal fun SelectionBar(count: Int, canRemove: Boolean, onRemove: () -> Unit, onAddTo: () -> Unit, onQueue: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (count == 1) "1 song" else "$count songs", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
        if (canRemove) IconButton(onClick = onRemove, enabled = count > 0) { Icon(Icons.Outlined.Delete, contentDescription = "Remove from this playlist") }
        IconButton(onClick = onAddTo, enabled = count > 0) { Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = "Add to a playlist") }
        IconButton(onClick = onQueue, enabled = count > 0) { Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = "Add to queue") }
    }
}

/**
 * "Name & details" as a sheet: Cancel, the title and Save along the top; the cover (tap to choose
 * a photo of your own) beside the name and description; then Make private or public, and Delete.
 * Save lights up once something has changed.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun NameDetailsSheet(
    playlist: com.floe.app.api.Playlist,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (name: String, comment: String, public: Boolean) -> Unit,
) {
    val app = LocalFloe.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(playlist.name) }
    var comment by remember { mutableStateOf(playlist.comment) }
    var public by remember { mutableStateOf(playlist.public) }
    val changed = name.trim() != playlist.name || comment.trim() != playlist.comment || public != playlist.public
    val canSave = changed && name.isNotBlank()
    val owner = "playlist:${playlist.id}"
    val ids = listOfNotNull(playlist.coverArt)
    val pickCover = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (ids.isEmpty()) { app.say("Your server gives this playlist no cover to replace yet. Add a song first."); return@rememberLauncherForActivityResult }
        app.scope.launch {
            // A new file each time, so the old picture isn't shown from the cache.
            val dir = java.io.File(context.filesDir, "playlist-covers")
            val file = java.io.File(dir, "${playlist.id}-${System.currentTimeMillis()}.jpg")
            runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.floe.app.data.ProfilePicture.saveSquare(context, uri, file) } }
                .onSuccess {
                    dir.listFiles { f -> f.name.startsWith("${playlist.id}-") && f != file }?.forEach { it.delete() }
                    app.artwork.set(owner, ids, android.net.Uri.fromFile(file).toString())
                    app.say("Cover changed")
                }
                .onFailure { app.say(it.message ?: "Couldn't use that picture.") }
        }
    }
    val overrides by app.artwork.overrides.collectAsState()
    val hasOwnCover = com.floe.app.data.ArtworkStore.picked(overrides, ids)
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surfaceContainer,
    ) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.roundClickable(onClick = onDismiss).padding(vertical = 8.dp))
                Text("Name & details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
                Text(
                    "Save",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (canSave) scheme.primary else scheme.primary.copy(alpha = 0.4f),
                    modifier = Modifier.roundClickable(enabled = canSave) { onSave(name.trim(), comment.trim(), public) }.padding(vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(
                    Modifier.size(112.dp).clip(RoundedCornerShape(4.dp)).clickable {
                        pickCover.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                ) {
                    Cover(playlist.coverArt, 112.dp, shape = RoundedCornerShape(4.dp))
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Change the cover",
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(20.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DetailsField(name, { name = it }, "Name", singleLine = true, minHeight = 40)
                    DetailsField(comment, { comment = it }, "Add a description", singleLine = false, minHeight = 76)
                }
            }
            Spacer(Modifier.height(16.dp))
            SheetRow(if (public) Icons.Outlined.Lock else Icons.Outlined.Public, if (public) "Make private" else "Make public") { public = !public }
            if (hasOwnCover) SheetRow(Icons.Outlined.HideImage, "Use the server's cover") { app.artwork.reset(owner); app.say("Cover reset") }
            SheetRow(Icons.Outlined.Delete, "Delete playlist", onClick = onDelete)
        }
    }
}

@Composable
private fun DetailsField(value: String, onValue: (String) -> Unit, hint: String, singleLine: Boolean, minHeight: Int) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().heightIn(min = minHeight.dp).clip(RoundedCornerShape(4.dp)).background(scheme.surfaceContainerHighest).padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        BasicTextField(
            value,
            onValue,
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
