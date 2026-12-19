@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.floe.app.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.floe.app.ui.theme.LocalFloeStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.api.Album
import com.floe.app.api.Artist
import com.floe.app.api.Playlist
import com.floe.app.api.Song
import com.floe.app.api.StarKind
import kotlinx.coroutines.launch

/** Whether [id] is starred, counting stars changed in this session. */
@Composable
fun starred(id: String, loaded: Boolean): Boolean {
    val stars by LocalFloe.current.stars.collectAsState()
    return stars[id] ?: loaded
}

/**
 * A song row's press on Encore, as Spotify's: no highlight at all, or with [flash] (an album's songs,
 * an artist's top songs) the row goes black for an instant as you let go, about 50ms, then straight back.
 */
@Composable
fun Modifier.songPress(flash: Boolean, onClick: () -> Unit, onLongClick: () -> Unit): Modifier {
    val dark = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    return this
        .drawBehind {
            if (dark.value > 0f) drawRoundRect(Color.Black.copy(alpha = dark.value), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        }
        .combinedClickable(
            interactionSource = null,
            indication = null,
            onClick = {
                if (flash) scope.launch { dark.snapTo(1f); kotlinx.coroutines.delay(50); dark.snapTo(0f) }
                onClick()
            },
            onLongClick = onLongClick,
        )
}

/**
 * A song in a list. Tap plays it; hold or the menu button opens [SongSheet].
 * [number] shows a track number in place of the cover.
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    number: Int? = null,
    showAlbum: Boolean = true,
    showCover: Boolean = true,
    extraActions: List<SheetAction> = emptyList(),
    /** The tick on saved songs: on an album's page only, where it tells you which of its songs you have. */
    showSaved: Boolean = false,
    /** On Encore, how far in from the edge the row ends; a playlist's menu sits further in, as on Spotify. */
    menuInset: androidx.compose.ui.unit.Dp = 8.dp,
    /**
     * On Encore, whether a tap flashes the row dark for an instant, as Spotify does on an album's
     * and an artist's top songs; elsewhere (playlists, Liked songs, search) a tap shows nothing.
     */
    flash: Boolean = false,
) {
    val app = LocalFloe.current
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    val playerState by app.player.state.collectAsState()
    val isCurrent = playerState.current?.id == song.id
    // Looks again when you rename something.
    com.floe.app.api.Renames.version.collectAsState().value
    // The playing song stands out in the theme's accent, or the cover's where the theme uses it.
    val playingColour = if (isCurrent && LocalFloeStyle.current.layout.coverAccent) coverAccent(playerState.current?.coverArt) else MaterialTheme.colorScheme.primary
    var menu by remember { mutableStateOf(false) }
    var savedIn by remember { mutableStateOf(false) }
    val isStarred = starred(song.id, song.starred)
    val inPlaylists by app.inPlaylists.collectAsState()
    // Encore leaves the length off, as Spotify does, unless extra details are on.
    val extra by app.settings.extraDetails.collectAsState()
    LaunchedEffect(showSaved) { if (showSaved) app.loadInPlaylists() }
    // Saved: liked, or in one of your own playlists.
    val saved = isStarred || inPlaylists?.get(song.id).isNullOrEmpty() == false
    // Downloads: each row reads only its own song, so one coming down doesn't redraw the list.
    val have = app.downloads.songs.collectAsState()
    val coming = app.downloads.progress.collectAsState()
    val downloaded by remember(song.id) { androidx.compose.runtime.derivedStateOf { song.id in have.value } }
    val downloading by remember(song.id) { androidx.compose.runtime.derivedStateOf { coming.value[song.id] } }
    // Offline, what isn't downloaded still shows, from what the phone kept, but greyed and can't play.
    val offline by com.floe.app.api.Reach.offline.collectAsState()
    val unplayable = offline && !downloaded
    val tap = if (unplayable) ({}) else onClick
    Row(
        modifier
            .fillMaxWidth()
            .then(
                if (encore) Modifier.songPress(flash && !unplayable, tap, onLongClick = { menu = true })
                else Modifier.combinedClickable(onClick = tap, onLongClick = { menu = true }),
            )
            .then(if (unplayable) Modifier.alpha(0.4f) else Modifier)
            // Encore, measured against Spotify: rows 64dp apart, the menu 33dp in from the edge.
            .padding(start = 16.dp, end = if (encore) menuInset else 4.dp, top = if (encore) 8.dp else 6.dp, bottom = if (encore) 8.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                if (isCurrent) {
                    PlayingBars(playerState.playing, playingColour, Modifier.size(16.dp))
                } else {
                    Text("$number", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (showCover) {
            Cover(song.coverArt, 48.dp, shape = MaterialTheme.shapes.small)
            Spacer(Modifier.width(14.dp))
        } else if (isCurrent) {
            PlayingBars(playerState.playing, playingColour, Modifier.size(16.dp))
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Beside a cover, the bouncing bars sit just before the title.
                if (isCurrent && showCover && number == null) {
                    PlayingBars(playerState.playing, playingColour, Modifier.size(12.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    com.floe.app.api.Renames.song(song.id, song.title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isCurrent) playingColour else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Encore, as on Spotify, names only the artist under a song.
            val withAlbum = showAlbum && song.album.isNotEmpty() && LocalFloeStyle.current.layout.listHeader != "find"
            val sub = if (withAlbum) "${song.artist} · ${song.album}" else song.artist
            // Encore, as on Spotify: the artist alone, a little larger (13sp).
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Downloaded, as on Spotify: a small filled arrow before the artist.
                if (downloaded) {
                    DownloadedMark()
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    if (encore && !extra) sub else listOf(sub, if (song.duration > 0) formatTime(song.duration * 1000L) else "").filter { it.isNotEmpty() }.joinToString(" · "),
                    style = if (encore) MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp) else MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Coming down: a ring filling in, where the saved tick goes. Saved songs carry a filled
        // tick by the menu; it opens where the song is saved (on the phone for Monochrome's).
        val p = downloading
        if (p != null) SongDownloading(p)
        else if (showSaved && saved) SavedTick(song.title) { savedIn = true }
        // No ripple circle when pressed, as on Spotify.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) { IconButton(onClick = { menu = true }) {
            com.floe.app.ui.components.MoreDots("More for ${song.title}", muted = true)
        } }
    }
    if (menu) SongSheet(listOf(song), title = song.title, subtitle = song.artist, coverArt = song.coverArt, single = song, extraActions = extraActions, onDismiss = { menu = false })
    if (savedIn) AddToPlaylistDialog(listOf(song), onDone = { savedIn = false })
}

/** The filled tick on a saved song: a circle in the accent with a dark tick cut into it. */
/** Whether [song] is in one of your own playlists (loading which songs are, the first time). */
@Composable
fun inOwnPlaylist(song: Song): Boolean {
    val app = LocalFloe.current
    val inPlaylists by app.inPlaylists.collectAsState()
    LaunchedEffect(Unit) { app.loadInPlaylists() }
    return inPlaylists?.get(song.id).isNullOrEmpty() == false
}

@Composable
fun SavedTick(title: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).roundClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PlusCheck(true, size = 16.dp, contentDescription = "Saved: change where $title is saved")
    }
}

class SheetAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
private fun SongDetails(song: Song) {
    // Extra details: everything the server says about the song, a line each.
    val added = song.created.take(10).takeIf { it.length == 10 }?.let { d ->
        runCatching {
            java.time.LocalDate.parse(d).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM))
        }.getOrNull()
    }
    val lines = listOfNotNull(
        song.album.takeIf { it.isNotEmpty() }?.let { "Album" to it },
        song.track?.let { t -> "Track" to (if (song.disc != null && song.disc > 0) "$t (disc ${song.disc})" else "$t") },
        song.duration.takeIf { it > 0 }?.let { "Length" to formatTime(it * 1000L) },
        song.year?.let { "Year" to it.toString() },
        song.genre?.let { "Genre" to it },
        listOfNotNull(song.suffix?.uppercase(), song.bitRate?.let { "$it kbps" }).takeIf { it.isNotEmpty() }?.let { "Format" to it.joinToString(" · ") },
        song.playCount.takeIf { it > 0 }?.let { "Plays" to it.toString() },
        added?.let { "Added" to it },
    )
    if (lines.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        lines.forEach { (label, value) ->
            Row(Modifier.padding(vertical = 2.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * What you can do with [songs]: play next, add to the queue or a playlist, and, for a
 * [single] song, star it or go to its album or artist.
 */
/** "Not interested" for [song]: kept out of radio, mixes and recommendations ([com.floe.app.data.NotInterested]); skips it if it's on. */
private fun notInterested(app: com.floe.app.FloeApp, song: Song) {
    val now = !com.floe.app.data.NotInterested.isSong(song)
    com.floe.app.data.NotInterested.setSong(song, now)
    if (now && app.player.state.value.current?.id == song.id) app.player.next()
    app.say(if (now) "Got it. Floe won't pick this song for you" else "Floe can pick this song for you again")
}

/** "Not interested" for [album], as for a song. */
private fun notInterestedAlbum(app: com.floe.app.FloeApp, album: Album) {
    val now = !com.floe.app.data.NotInterested.isAlbum(album)
    com.floe.app.data.NotInterested.setAlbum(album, now)
    app.say(if (now) "Got it. Floe won't recommend this album" else "Floe can recommend this album again")
}

@Composable
fun SongSheet(
    songs: List<Song>,
    title: String,
    subtitle: String,
    coverArt: String?,
    onDismiss: () -> Unit,
    single: Song? = null,
    extraActions: List<SheetAction> = emptyList(),
    /** The album these songs are, for its menu in Spotify's order (Encore). */
    album: com.floe.app.api.Album? = null,
) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var addTo by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf(true) }
    var renaming by remember { mutableStateOf(false) }
    var credits by remember { mutableStateOf(false) }
    fun close(then: () -> Unit) {
        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() }
    }
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    // Monochrome's music is kept by Floe itself (likes, playlists, downloads) rather than on
    // a server. Its radio comes from Monochrome's recommendations.
    val mono = songs.isNotEmpty() && songs.all { com.floe.app.api.Monochrome.isId(it.id) }
    if (showSheet) ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        // Encore, sampled from Spotify: #1F1F1F, a compact handle, a 48dp cover and plain-weight title.
        containerColor = if (encore) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = if (encore) {
            {
                Box(
                    Modifier.padding(top = 10.dp, bottom = 8.dp).size(36.dp, 4.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape),
                )
            }
        } else {
            { androidx.compose.material3.BottomSheetDefaults.DragHandle() }
        },
    ) {
        SheetUnderNavBar()
        // Encore, as Spotify's: a long menu opens with its top 40% of the way down the screen, and
        // pulling it up stretches it to its full length (or near the top); pulling down shrinks it
        // back, then lets the sheet go. A short menu just opens at its own height.
        val stretch = if (encore) rememberSheetStretch() else null
        // As Spotify's: the song's card and the line under it stay put at the top; only the list
        // under them scrolls, rather than the card being pushed up off the sheet.
        Column(stretch?.modifier ?: Modifier) {
        Column(stretch?.let { s -> Modifier.onSizeChanged { s.head = it.height.toFloat() } } ?: Modifier) {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = if (encore) 10.dp else 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(coverArt, if (encore) 48.dp else 52.dp, shape = MaterialTheme.shapes.small)
                Spacer(Modifier.width(if (encore) 12.dp else 14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        // Spotify's title stands 35px high on a 3x screen: 16sp.
                        style = if (encore) MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp) else MaterialTheme.typography.titleMedium,
                        fontWeight = if (encore) FontWeight.Medium else FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            if (single != null) {
                val extra by app.settings.extraDetails.collectAsState()
                if (extra) SongDetails(single)
            }
            HorizontalDivider(Modifier.padding(top = 8.dp, bottom = if (encore) 0.dp else 8.dp))
        }
        // Scrolls rather than being cut short when there's more than fits.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Column(
            (stretch?.let { s -> Modifier.onSizeChanged { s.body = it.height.toFloat() } } ?: Modifier)
                .navigationBarsPadding().padding(bottom = 8.dp),
        ) {
            val playNext = {
                close { app.player.playNext(songs); app.say(if (songs.size == 1) "Plays next" else "${plural(songs.size, "song")} play next") }
            }
            val addToQueue = {
                close { app.player.addToQueue(songs); app.say(if (songs.size == 1) "Added to the queue" else "${plural(songs.size, "song")} added to the queue") }
            }
            // This menu slides away first, then where to save it rises in its place.
            val addToPlaylist = {
                scope.launch { sheet.hide() }.invokeOnCompletion { showSheet = false; addTo = true }
                Unit
            }
            // Credits, likewise, rise in the menu's place.
            val viewCredits = {
                scope.launch { sheet.hide() }.invokeOnCompletion { showSheet = false; credits = true }
                Unit
            }
            // Renaming, likewise, takes the menu's place.
            val rename = {
                scope.launch { sheet.hide() }.invokeOnCompletion { showSheet = false; renaming = true }
                Unit
            }
            if (encore && album != null) {
                // An album, in Spotify's order: share, your library, download, its artist, the
                // queue, a playlist; then Floe's own.
                val share = extraActions.firstOrNull { it.label == "Share" }
                share?.let { a -> SheetItem(a.label, a.icon) { close(a.onClick) } }
                val saved = starred(album.id, album.starred)
                SheetItem(if (saved) "Remove from Your Library" else "Add to Your Library", { PlusCheck(saved, size = 22.dp, contentDescription = null) }) {
                    close {
                        app.setStarred(album.id, StarKind.ALBUM, !saved, album = album)
                        app.say(if (saved) "Removed from Your Library" else "Added to Your Library")
                    }
                }
                ListDownloadItem("album:${album.id}", songs, ::close)
                album.artistId?.let { id -> SheetItem("Go to artist", { MenuGlyphIcon(MenuGlyph.ARTIST) }) { close { nav.artist(id) } } }
                SheetItem("Add to Queue", { MenuGlyphIcon(MenuGlyph.ADD_TO_QUEUE) }, addToQueue)
                SheetItem("Go to album radio", { MenuGlyphIcon(MenuGlyph.RADIO) }) {
                    close { com.floe.app.player.Radio.play(app, com.floe.app.player.Radio.of(album, songs)) }
                }
                SheetItem(if (com.floe.app.data.NotInterested.isAlbum(album)) "Interested again" else "Not interested", Icons.Outlined.Block) {
                    close { notInterestedAlbum(app, album) }
                }
                SheetItem("Add to playlist", { PlusCheck(false, size = 22.dp, contentDescription = null) }, addToPlaylist)
                SheetItem("Play next", { MenuGlyphIcon(MenuGlyph.PLAY_NEXT) }, playNext)
                SheetItem("Go to Queue", { MenuGlyphIcon(MenuGlyph.QUEUE) }) { close { nav.queue() } }
                extraActions.filter { it !== share }.forEach { a -> SheetItem(a.label, a.icon) { close(a.onClick) } }
            } else if (encore) {
                // Spotify's order: save first (Liked songs is in Save in, so there's no Like here),
                // then removing it from this playlist, the queue, and where it's from.
                val inPlaylists by app.inPlaylists.collectAsState()
                val saved = single != null && (starred(single.id, single.starred) || inPlaylists?.get(single.id).isNullOrEmpty() == false)
                SheetItem("Add to playlist", { PlusCheck(saved, size = 22.dp, contentDescription = null) }, addToPlaylist)
                DownloadItem(songs, ::close)
                val (removes, others) = extraActions.partition { it.label.startsWith("Remove") }
                removes.forEach { a -> SheetItem(a.label, { MenuGlyphIcon(MenuGlyph.MINUS_CIRCLE) }) { close(a.onClick) } }
                SheetItem("Add to Queue", { MenuGlyphIcon(MenuGlyph.ADD_TO_QUEUE) }, addToQueue)
                SheetItem("Play next", { MenuGlyphIcon(MenuGlyph.PLAY_NEXT) }, playNext)
                SheetItem("Go to Queue", { MenuGlyphIcon(MenuGlyph.QUEUE) }) { close { nav.queue() } }
                if (single != null && !com.floe.app.api.Audiobooks.isSpoken(single.id)) SheetItem("Go to song radio", { MenuGlyphIcon(MenuGlyph.RADIO) }) { close { com.floe.app.player.Radio.play(app, com.floe.app.player.Radio.of(single)) } }
                if (single != null && !com.floe.app.api.Audiobooks.isSpoken(single.id)) {
                    SheetItem(if (com.floe.app.data.NotInterested.isSong(single)) "Interested again" else "Not interested", Icons.Outlined.Block) { close { notInterested(app, single) } }
                }
                single?.albumId?.let { id -> SheetItem("Go to album", { MenuGlyphIcon(MenuGlyph.ALBUM) }) { close { nav.album(id) } } }
                single?.artistId?.let { id -> SheetItem("Go to artist", { MenuGlyphIcon(MenuGlyph.ARTIST) }) { close { nav.artist(id) } } }
                if (single != null) SheetItem("Share", Icons.Outlined.Share) { close { shareSong(app, context, single) } }
                if (single != null && !com.floe.app.api.Audiobooks.isSpoken(single.id)) SheetItem("Share as image", Icons.Outlined.Image) { close { ShareCard.share(app, context, single) } }
                if (single != null && !com.floe.app.api.Audiobooks.isSpoken(single.id)) SheetItem("View credits", Icons.Outlined.Info, viewCredits)
                others.forEach { a -> SheetItem(a.label, a.icon) { close(a.onClick) } }
                if (single != null) SheetItem("Rename", Icons.Outlined.Edit, rename)
                if (single != null) CanvasItems(com.floe.app.data.Canvases.songKey(single.id), ::close)
            } else {
                SheetItem("Play next", Icons.AutoMirrored.Outlined.PlaylistPlay, playNext)
                SheetItem("Add to queue", Icons.AutoMirrored.Outlined.QueueMusic, addToQueue)
                if (!mono) {
                    SheetItem("Add to playlist", Icons.AutoMirrored.Outlined.PlaylistAdd, addToPlaylist)
                    DownloadItem(songs, ::close)
                }
                if (single != null) {
                    val isStarred = starred(single.id, single.starred)
                    SheetItem(if (isStarred) "Unlike" else "Like", if (isStarred) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder) {
                        close { app.setStarred(single.id, StarKind.SONG, !isStarred, single) }
                    }
                    if (!com.floe.app.api.Audiobooks.isSpoken(single.id)) SheetItem("Go to song radio", Icons.Outlined.Radio) { close { com.floe.app.player.Radio.play(app, com.floe.app.player.Radio.of(single)) } }
                    if (!com.floe.app.api.Audiobooks.isSpoken(single.id)) {
                        SheetItem(if (com.floe.app.data.NotInterested.isSong(single)) "Interested again" else "Not interested", Icons.Outlined.Block) { close { notInterested(app, single) } }
                    }
                    single.albumId?.let { id -> SheetItem("Go to album", Icons.Outlined.Album) { close { nav.album(id) } } }
                    single.artistId?.let { id -> SheetItem("Go to artist", Icons.Outlined.Person) { close { nav.artist(id) } } }
                    SheetItem("Share", Icons.Outlined.Share) { close { shareSong(app, context, single) } }
                    if (!com.floe.app.api.Audiobooks.isSpoken(single.id)) SheetItem("Share as image", Icons.Outlined.Image) { close { ShareCard.share(app, context, single) } }
                    if (!com.floe.app.api.Audiobooks.isSpoken(single.id)) SheetItem("View credits", Icons.Outlined.Info, viewCredits)
                }
                if (album != null) SheetItem("Go to album radio", Icons.Outlined.Radio) {
                    close { com.floe.app.player.Radio.play(app, com.floe.app.player.Radio.of(album, songs)) }
                }
                extraActions.forEach { a -> SheetItem(a.label, a.icon) { close(a.onClick) } }
                if (single != null) SheetItem("Rename", Icons.Outlined.Edit, rename)
                if (single != null) CanvasItems(com.floe.app.data.Canvases.songKey(single.id), ::close)
            }
        }
        }
        }
    }
    if (addTo) {
        AddToPlaylistDialog(songs, onDone = { addTo = false; onDismiss() })
    }
    if (credits && single != null) CreditsSheet(single, onDismiss = { credits = false; onDismiss() })
    if (renaming && single != null) {
        val shown = com.floe.app.api.Renames.song(single.id, single.title)
        RenameDialog("Rename song", shown, com.floe.app.api.Renames.songRenamed(single.id), onDismiss = { renaming = false; onDismiss() }) { name ->
            com.floe.app.api.Renames.renameSong(single.id, shown, name)
            app.player.updateSong(single.copy(title = com.floe.app.api.Renames.song(single.id, single.title)))
            renaming = false; onDismiss()
        }
    }
}

/** Adding, changing or taking away the background video of [key] (a song's or an album's), while background videos are on. */
@Composable
internal fun CanvasItems(key: String, close: (() -> Unit) -> Unit) {
    val app = LocalFloe.current
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!app.settings.canvas.collectAsState().value) return
    com.floe.app.data.Canvases.version.collectAsState().value
    val has = com.floe.app.data.Canvases.has(context, key)
    SheetItem(if (has) "Change background video" else "Add background video", Icons.Outlined.Movie) {
        close { com.floe.app.data.Canvases.request.value = key }
    }
    if (has) SheetItem("Remove background video", Icons.Outlined.Movie) {
        close { com.floe.app.data.Canvases.remove(context, key); app.say("Background video removed") }
    }
}

/**
 * Names an album or song in Floe. [renamed] offers the server's own name back; an empty name
 * does the same.
 */
@Composable
fun RenameDialog(title: String, current: String, renamed: Boolean, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(current, androidx.compose.ui.text.TextRange(0, current.length))) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    name, { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Text(
                    "Only in Floe: the files on your server keep their names.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onRename(name.text) }, enabled = name.text.isNotBlank()) { Text("Save") } },
        dismissButton = {
            Row {
                if (renamed) androidx.compose.material3.TextButton(onClick = { onRename("") }) { Text("Use the original") }
                androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** Downloads [songs] as the list [key] ("album:id"), as the page's download button does, or takes it out. */
@Composable
private fun ListDownloadItem(key: String, songs: List<Song>, close: (() -> Unit) -> Unit) {
    val app = LocalFloe.current
    val lists by app.downloads.lists.collectAsState()
    val have by app.downloads.songs.collectAsState()
    val on = key in lists
    SheetItem(if (on) "Remove download" else "Download", { DownloadGlyph(on && songs.isNotEmpty() && songs.all { it.id in have }) }) {
        close {
            if (on) { app.downloads.remove(key); app.say("Removed from downloads") }
            else { app.downloads.download(key, songs); app.say("Downloading") }
        }
    }
}

/**
 * How tall a menu's content stands, as Spotify's sheets: [natural] is its full height, set as it's
 * laid out; [modifier] holds it at the opening height and lets a drag stretch or shrink it.
 */
internal class SheetStretch {
    /** The pinned card at the top, and the list under it, as laid out. */
    var head by androidx.compose.runtime.mutableFloatStateOf(0f)
    var body by androidx.compose.runtime.mutableFloatStateOf(-1f)
    val natural get() = if (body < 0f) 0f else head + body
    var height by androidx.compose.runtime.mutableFloatStateOf(-1f)
    var modifier: Modifier = Modifier
}

@Composable
internal fun rememberSheetStretch(): SheetStretch {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val screen = remember(view) { (view.rootView.height.takeIf { it > 0 } ?: view.resources.displayMetrics.heightPixels).toFloat() }
    val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
    // Measured against Spotify: the sheet's top 40% of the way down; the handle above the content takes 22dp.
    val chrome = with(density) { 22.dp.toPx() }
    val partial = screen * 0.6f - chrome
    val stretch = remember { SheetStretch().also { it.height = partial } }
    // Pulled all the way up, Spotify's stops 33dp under the status bar, over the player's title
    // (206px down a 2340px screen, 2026-12-16 recording); its list scrolls from there.
    val most = screen - statusTop - with(density) { 33.dp.toPx() } - chrome
    val natural = stretch.natural
    val top = if (natural > 0f) minOf(natural, most) else partial
    val high by androidx.compose.runtime.rememberUpdatedState(top)
    val low by androidx.compose.runtime.rememberUpdatedState(minOf(partial, top))
    val connection = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                // Pulled up: the menu grows before its list scrolls.
                if (available.y >= 0f) return androidx.compose.ui.geometry.Offset.Zero
                val before = stretch.height.coerceIn(low, high)
                stretch.height = (before - available.y).coerceAtMost(high)
                return androidx.compose.ui.geometry.Offset(0f, before - stretch.height)
            }
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                // Pulled down with its list at the top: it shrinks back, then the sheet itself moves.
                if (available.y <= 0f) return androidx.compose.ui.geometry.Offset.Zero
                val before = stretch.height.coerceIn(low, high)
                stretch.height = (before - available.y).coerceAtLeast(low)
                return androidx.compose.ui.geometry.Offset(0f, before - stretch.height)
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                val lo = low
                val hi = high
                val h = stretch.height.coerceIn(lo, hi)
                if (hi - lo < 1f) return androidx.compose.ui.unit.Velocity.Zero
                if (h <= lo + 0.5f && available.y >= 0f) return androidx.compose.ui.unit.Velocity.Zero
                if (h >= hi - 0.5f && available.y <= 0f) return androidx.compose.ui.unit.Velocity.Zero
                val target = when {
                    available.y < -600f -> hi
                    available.y > 600f -> lo
                    else -> if (h - lo > (hi - lo) / 2f) hi else lo
                }
                androidx.compose.animation.core.animate(h, target, initialVelocity = -available.y) { v, _ -> stretch.height = v }
                return available
            }
        }
    }
    stretch.modifier = Modifier
        .height(with(density) { stretch.height.coerceIn(low, high).toDp() })
        .nestedScroll(connection)
    return stretch
}

/** Download, or Remove download once every one of [songs] is on the phone. */
@Composable
private fun DownloadItem(songs: List<Song>, close: (() -> Unit) -> Unit) {
    val app = LocalFloe.current
    val have by app.downloads.songs.collectAsState()
    val all = songs.isNotEmpty() && songs.all { it.id in have }
    SheetItem(if (all) "Remove download" else "Download", { DownloadGlyph(all) }) {
        close {
            if (all) {
                val kept = app.downloads.removeSongs(songs.map { it.id })
                app.say(if (kept) "Still downloaded with a downloaded playlist or album" else "Removed from downloads")
            } else {
                app.downloads.downloadSongs(songs)
                app.say(if (songs.size == 1) "Downloading" else "Downloading ${plural(songs.size, "song")}")
            }
        }
    }
}

@Composable
private fun SheetItem(label: String, icon: ImageVector, onClick: () -> Unit) =
    SheetItem(label, { Icon(icon, contentDescription = null) }, onClick)

@Composable
private fun SheetItem(label: String, icon: @Composable () -> Unit, onClick: () -> Unit) {
    // A plain row on the sheet's own colour: lighter than a list item, which paints its own darker fill.
    // Encore, measured against Spotify: rows 56dp apart, grey icons, the label 52dp in.
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = if (encore) 16.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides if (encore) MaterialTheme.colorScheme.onSurfaceVariant else androidx.compose.material3.LocalContentColor.current,
            ) { icon() }
        }
        Spacer(Modifier.width(if (encore) 12.dp else 18.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * Lets a bottom sheet's colour run on under a three-button navigation bar, as the rest of the
 * app does, instead of stopping at a dark band above it.
 */
@Composable
fun SheetUnderNavBar() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        var v: android.view.ViewParent? = view.parent
        while (v != null && v !is androidx.compose.ui.window.DialogWindowProvider) v = v.parent
        val window = (v as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return@SideEffect
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    }
}

/** Adds [songs] to your playlists (or takes one out), or to a new one: see [SavedInSheet]. */
@Composable
fun AddToPlaylistDialog(songs: List<Song>, onDone: () -> Unit) = SavedInSheet(songs, onDone)

/**
 * An album as a square cover with its name and artist under it; in a shelf of all sorts
 * ([labelled]), "Album" in grey above the name, as on Spotify's Jump back in.
 */
@Composable
fun AlbumCard(album: Album, modifier: Modifier = Modifier, width: Dp? = null, labelled: Boolean = false) {
    val nav = LocalNav.current
    Column((if (width != null) modifier.width(width) else modifier).card(onClick = { nav.album(album.id) })) {
        Cover(album.coverArt, null, Modifier.fillMaxWidth().aspectRatio(1f), shape = MaterialTheme.shapes.medium)
        Spacer(Modifier.height(8.dp))
        if (labelled) Text("Album", style = cardLineStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(
            album.name,
            style = cardTitleStyle(),
            color = if (isSource("Album", album.name)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            album.artist,
            style = cardLineStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ArtistRow(artist: Artist, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    ListItem(
        headlineContent = { Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = if (artist.albumCount > 0) ({ Text(plural(artist.albumCount, "album")) }) else null,
        leadingContent = { Cover(artist.coverArt, 48.dp, shape = CircleShape) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.rowCard { nav.artist(artist.id) },
    )
}

@Composable
fun PlaylistRow(playlist: Playlist, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    ListItem(
        headlineContent = { Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(listOfNotNull(plural(playlist.songCount, "song"), playlist.duration.takeIf { it > 0 }?.let(::formatLength)).joinToString(" · "))
        },
        leadingContent = { Cover(playlist.coverArt, 48.dp, shape = MaterialTheme.shapes.small) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.rowCard { nav.playlist(playlist.id) },
    )
}

/** Padding for buttons that share a row with others, so their labels fit on one line. */
val CompactButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/** A row of buttons under a header: play, shuffle and the rest. */
@Composable
fun ActionRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/**
 * Three bars bouncing like a level meter, for the song that's playing; they settle low and
 * still while it's paused.
 */
@Composable
fun PlayingBars(playing: Boolean, colour: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val bounce = androidx.compose.animation.core.rememberInfiniteTransition(label = "bars")
    // Each bar on its own beat, so they never move together.
    val beats = listOf(
        listOf(0.35f, 1f, 0.55f, 0.85f, 0.35f) to 900,
        listOf(0.9f, 0.4f, 1f, 0.3f, 0.9f) to 760,
        listOf(0.5f, 0.8f, 0.3f, 1f, 0.5f) to 1040,
    )
    val live = beats.map { (steps, ms) ->
        bounce.animateFloat(
            initialValue = steps.first(),
            targetValue = steps.last(),
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.keyframes {
                    durationMillis = ms
                    steps.forEachIndexed { i, v -> v at (ms * i / (steps.size - 1)) }
                },
            ),
            label = "bar",
        )
    }
    val rest = listOf(0.35f, 0.6f, 0.45f)
    // Pausing and playing ease between the still heights and the bouncing ones.
    val motion by androidx.compose.animation.core.animateFloatAsState(if (playing) 1f else 0f, label = "barsOn")
    androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = if (playing) "Playing" else "Paused" }) {
        val gap = size.width * 0.16f
        val w = (size.width - gap * 2) / 3
        for (i in 0 until 3) {
            val h = size.height * (rest[i] + (live[i].value - rest[i]) * motion)
            drawRect(colour, topLeft = androidx.compose.ui.geometry.Offset(i * (w + gap), size.height - h), size = androidx.compose.ui.geometry.Size(w, h))
        }
    }
}
