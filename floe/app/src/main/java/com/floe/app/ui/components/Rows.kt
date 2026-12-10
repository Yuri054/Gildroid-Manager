@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.floe.app.ui.components

import com.floe.app.ui.theme.LocalFloeStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
) {
    val app = LocalFloe.current
    val playerState by app.player.state.collectAsState()
    val isCurrent = playerState.current?.id == song.id
    // The playing song stands out in the theme's accent, or the cover's where the theme uses it.
    val playingColour = if (isCurrent && LocalFloeStyle.current.layout.coverAccent) coverAccent(playerState.current?.coverArt) else MaterialTheme.colorScheme.primary
    var menu by remember { mutableStateOf(false) }
    val isStarred = starred(song.id, song.starred)
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = { menu = true })
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                if (isCurrent) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = "Playing", tint = playingColour, modifier = Modifier.size(20.dp))
                } else {
                    Text("$number", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (showCover) {
            Cover(song.coverArt, 48.dp, shape = MaterialTheme.shapes.small)
            Spacer(Modifier.width(14.dp))
        } else if (isCurrent) {
            Icon(Icons.Rounded.Equalizer, contentDescription = "Playing", tint = playingColour, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) playingColour else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isCurrent) FontWeight.SemiBold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = if (showAlbum && song.album.isNotEmpty()) "${song.artist} · ${song.album}" else song.artist
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isStarred) {
                    Icon(Icons.Rounded.Favorite, contentDescription = "Liked", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    listOf(sub, if (song.duration > 0) formatTime(song.duration * 1000L) else "").filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More for ${song.title}")
        }
    }
    if (menu) SongSheet(listOf(song), title = song.title, subtitle = song.artist, coverArt = song.coverArt, single = song, extraActions = extraActions, onDismiss = { menu = false })
}

class SheetAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/**
 * What you can do with [songs]: play next, add to the queue or a playlist, and, for a
 * [single] song, star it or go to its album or artist.
 */
@Composable
fun SongSheet(
    songs: List<Song>,
    title: String,
    subtitle: String,
    coverArt: String?,
    onDismiss: () -> Unit,
    single: Song? = null,
    extraActions: List<SheetAction> = emptyList(),
) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var addTo by remember { mutableStateOf(false) }
    fun close(then: () -> Unit) {
        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(coverArt, 52.dp, shape = MaterialTheme.shapes.small)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SheetItem("Play next", Icons.AutoMirrored.Outlined.PlaylistPlay) {
                close { app.player.playNext(songs); app.say(if (songs.size == 1) "Plays next" else "${plural(songs.size, "song")} play next") }
            }
            SheetItem("Add to queue", Icons.AutoMirrored.Outlined.QueueMusic) {
                close { app.player.addToQueue(songs); app.say(if (songs.size == 1) "Added to the queue" else "${plural(songs.size, "song")} added to the queue") }
            }
            SheetItem("Add to a playlist", Icons.AutoMirrored.Outlined.PlaylistAdd) { addTo = true }
            if (single != null) {
                val isStarred = starred(single.id, single.starred)
                SheetItem(if (isStarred) "Unlike" else "Like", if (isStarred) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder) {
                    close { app.setStarred(single.id, StarKind.SONG, !isStarred) }
                }
                single.albumId?.let { id -> SheetItem("Go to album", Icons.Outlined.Album) { close { nav.album(id) } } }
                single.artistId?.let { id -> SheetItem("Go to artist", Icons.Outlined.Person) { close { nav.artist(id) } } }
            }
            extraActions.forEach { a -> SheetItem(a.label, a.icon) { close(a.onClick) } }
        }
    }
    if (addTo) {
        AddToPlaylistDialog(songs, onDone = { addTo = false; close {} })
    }
}

@Composable
private fun SheetItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** Adds [songs] to one of your playlists, or to a new one. */
@Composable
fun AddToPlaylistDialog(songs: List<Song>, onDone: () -> Unit) {
    val app = LocalFloe.current
    val loader = rememberLoader { app.api?.playlists().orEmpty() }
    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val ids = songs.map { it.id }
    fun addTo(p: Playlist) {
        val api = app.api ?: return
        app.scope.launch {
            runCatching { api.addToPlaylist(p.id, ids) }
                .onSuccess { app.say("Added to ${p.name}") }
                .onFailure { app.say(it.message ?: "Couldn't add to ${p.name}") }
        }
        onDone()
    }
    fun create() {
        val api = app.api ?: return
        val n = name.trim().ifEmpty { "New playlist" }
        app.scope.launch {
            runCatching { api.createPlaylist(n, ids) }
                .onSuccess { app.say("Made the playlist $n") }
                .onFailure { app.say(it.message ?: "Couldn't make the playlist") }
        }
        onDone()
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (naming) "New playlist" else "Add to a playlist") },
        text = {
            if (naming) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            } else {
                Box(Modifier.heightIn(min = 80.dp, max = 400.dp)) {
                    when (val s = loader.state) {
                        is Load.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        is Load.Failed -> Text(s.message)
                        is Load.Ready -> LazyColumn {
                            item {
                                ListItem(
                                    headlineContent = { Text("New playlist…") },
                                    leadingContent = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    modifier = Modifier.clickable { naming = true },
                                )
                            }
                            items(s.value, key = { it.id }) { p ->
                                ListItem(
                                    headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(plural(p.songCount, "song")) },
                                    modifier = Modifier.clickable { addTo(p) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (naming) TextButton(onClick = ::create) { Text("Make it") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** An album as a square cover with its name and artist under it. */
@Composable
fun AlbumCard(album: Album, modifier: Modifier = Modifier, width: Dp? = null) {
    val nav = LocalNav.current
    Column((if (width != null) modifier.width(width) else modifier).card { nav.album(album.id) }) {
        Cover(album.coverArt, null, Modifier.fillMaxWidth().aspectRatio(1f), shape = MaterialTheme.shapes.medium)
        Spacer(Modifier.height(8.dp))
        Text(
            album.name,
            style = MaterialTheme.typography.titleSmall,
            color = if (isSource("Album", album.name)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            album.artist,
            style = MaterialTheme.typography.bodySmall,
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
