package com.floe.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.floe.app.FloeApp
import com.floe.app.api.Song
import com.floe.app.api.StarKind
import com.floe.app.ui.components.ActionRow
import com.floe.app.ui.components.CompactButtonPadding
import com.floe.app.ui.components.AlbumCard
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.SectionHeader
import com.floe.app.ui.components.SheetAction
import com.floe.app.ui.components.SongRow
import com.floe.app.ui.components.SongSheet
import com.floe.app.ui.components.formatLength
import com.floe.app.ui.components.plural
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.components.starred
import com.floe.app.ui.theme.TitleFont
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The big cover and titles at the top of an album or playlist. */
@Composable
private fun Header(coverArt: String?, title: String, subtitle: String?, details: String, onSubtitle: (() -> Unit)? = null, round: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Cover(
            coverArt, null,
            Modifier.fillMaxWidth(0.66f).widthIn(max = 320.dp).aspectRatio(1f),
            shape = if (round) CircleShape else MaterialTheme.shapes.large,
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontFamily = TitleFont, textAlign = TextAlign.Center)
        if (!subtitle.isNullOrEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp).then(if (onSubtitle != null) Modifier.clickable(onClick = onSubtitle) else Modifier),
            )
        }
        if (details.isNotEmpty()) {
            Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Play, shuffle, and a star or a menu. */
@Composable
private fun PlayButtons(app: FloeApp, songs: List<Song>, trailing: @Composable () -> Unit = {}) {
    ActionRow {
        Button(onClick = { app.player.play(songs) }, enabled = songs.isNotEmpty(), modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp)); Text("Play", maxLines = 1)
        }
        FilledTonalButton(onClick = { app.player.play(songs, shuffle = true) }, enabled = songs.isNotEmpty(), modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp)); Text("Shuffle", maxLines = 1)
        }
        trailing()
    }
}

@Composable
fun AlbumScreen(id: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader(id) { app.api?.album(id) ?: error("Not signed in.") }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        BackBar(loader.value?.album?.name.orEmpty())
        Loaded(loader) { detail ->
            val album = detail.album
            val songs = detail.songs
            val discs = songs.mapNotNull { it.disc }.distinct()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Header(
                        album.coverArt, album.name, album.artist,
                        listOfNotNull(album.year?.toString(), plural(songs.size, "song"), formatLength(songs.sumOf { it.duration })).joinToString(" · "),
                        onSubtitle = album.artistId?.let { a -> { nav.artist(a) } },
                    )
                }
                item {
                    PlayButtons(app, songs) {
                        val isStarred = starred(album.id, album.starred)
                        IconButton(onClick = { app.setStarred(album.id, StarKind.ALBUM, !isStarred) }) {
                            Icon(
                                if (isStarred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                                contentDescription = if (isStarred) "Unstar the album" else "Star the album",
                                tint = if (isStarred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More for the album") }
                    }
                }
                var lastDisc: Int? = null
                songs.forEachIndexed { i, song ->
                    if (discs.size > 1 && song.disc != lastDisc) {
                        lastDisc = song.disc
                        item(key = "disc-${song.disc}-$i") { SectionHeader("Disc ${song.disc}") }
                    }
                    item(key = "song-$i-${song.id}") {
                        SongRow(song, onClick = { app.player.play(songs, i) }, number = song.track ?: (i + 1), showAlbum = false)
                    }
                }
                if (songs.isEmpty()) item { Empty("No songs", "This album has no songs on the server.") }
            }
            if (menu) {
                SongSheet(songs, title = album.name, subtitle = album.artist, coverArt = album.coverArt, onDismiss = { menu = false })
            }
        }
    }
}

@Composable
fun ArtistScreen(id: String) {
    val app = LocalFloe.current
    val loader = rememberLoader(id) { app.api?.artist(id) ?: error("Not signed in.") }
    Column(Modifier.fillMaxSize()) {
        BackBar(loader.value?.artist?.name.orEmpty())
        Loaded(loader) { detail ->
            val artist = detail.artist
            val albums = detail.albums.sortedWith(compareByDescending<com.floe.app.api.Album> { it.year ?: 0 }.thenBy { it.name })
            val isStarred = starred(artist.id, artist.starred)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 16.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Header(
                        artist.coverArt ?: albums.firstOrNull()?.coverArt, artist.name, null,
                        plural(albums.size, "album"), round = true,
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ActionRow {
                        Button(onClick = { playArtist(app, albums.map { it.id }, shuffle = false) }, enabled = albums.isNotEmpty(), modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp)); Text("Play", maxLines = 1)
                        }
                        FilledTonalButton(onClick = { playArtist(app, albums.map { it.id }, shuffle = true) }, enabled = albums.isNotEmpty(), modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp)); Text("Shuffle", maxLines = 1)
                        }
                        IconButton(onClick = { app.setStarred(artist.id, StarKind.ARTIST, !isStarred) }) {
                            Icon(
                                if (isStarred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                                contentDescription = if (isStarred) "Unstar the artist" else "Star the artist",
                                tint = if (isStarred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader("Albums") }
                items(albums, key = { it.id }) { AlbumCard(it) }
            }
        }
    }
}

/** Plays every song of an artist's albums, newest album first (or shuffled). */
private fun playArtist(app: FloeApp, albumIds: List<String>, shuffle: Boolean) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching {
            coroutineScope { albumIds.map { async { api.album(it).songs } }.awaitAll().flatten() }
        }.onSuccess { app.player.play(it, shuffle = shuffle) }
            .onFailure { app.say(it.message ?: "Couldn't load the artist's songs.") }
    }
}

@Composable
fun PlaylistScreen(id: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader(id) { app.api?.playlist(id) ?: error("Not signed in.") }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        BackBar(loader.value?.playlist?.name.orEmpty())
        Loaded(loader) { detail ->
            val playlist = detail.playlist
            val songs = detail.songs
            val mine = playlist.owner.isEmpty() || playlist.owner == app.settings.server.value?.user
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Header(
                        playlist.coverArt, playlist.name, playlist.comment.ifEmpty { null },
                        listOf(plural(songs.size, "song"), formatLength(songs.sumOf { it.duration })).joinToString(" · "),
                    )
                }
                item {
                    PlayButtons(app, songs) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More for the playlist") }
                    }
                }
                itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { i, song ->
                    SongRow(
                        song,
                        onClick = { app.player.play(songs, i) },
                        extraActions = if (mine) listOf(
                            SheetAction("Remove from this playlist", Icons.Outlined.RemoveCircleOutline) {
                                app.api?.let { api ->
                                    app.scope.launch {
                                        runCatching { api.removeFromPlaylist(playlist.id, listOf(i)) }
                                            .onSuccess { loader.reload() }
                                            .onFailure { app.say(it.message ?: "Couldn't remove it.") }
                                    }
                                }
                            },
                        ) else emptyList(),
                    )
                }
                if (songs.isEmpty()) item { Empty("No songs yet", "Add songs from their menu, with Add to a playlist.") }
            }
            if (menu) {
                SongSheet(
                    songs, title = playlist.name, subtitle = plural(songs.size, "song"), coverArt = playlist.coverArt,
                    onDismiss = { menu = false },
                    extraActions = if (mine) listOf(SheetAction("Delete the playlist", Icons.Outlined.Delete) { confirmDelete = true }) else emptyList(),
                )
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
}

/** Every album in one list, from a home screen row's "See all". */
@Composable
fun AlbumsScreen(type: String) {
    val list = com.floe.app.api.AlbumList.entries.firstOrNull { it.type == type } ?: com.floe.app.api.AlbumList.NEWEST
    Column(Modifier.fillMaxSize()) {
        BackBar(list.label)
        com.floe.app.ui.components.AlbumGrid(list, Modifier.fillMaxSize())
    }
}

