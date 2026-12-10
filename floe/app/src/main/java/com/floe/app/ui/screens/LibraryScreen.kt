@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.tabTitleStyle
import com.floe.app.ui.components.isSource
import com.floe.app.ui.components.Pill
import com.floe.app.ui.components.LikedCover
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private enum class Kind(val label: String) { PLAYLISTS("Playlists"), ALBUMS("Albums"), ARTISTS("Artists") }

/** One thing in Your Library, whatever it is. */
private class Entry(
    val key: String,
    val title: String,
    val subtitle: String,
    val coverArt: String?,
    val round: Boolean,
    val sortDate: String,
    /** What playing it from here is called, to show it in the accent while it plays. */
    val source: PlaySource?,
    val open: () -> Unit,
)

/** Your playlists and what you've starred, filtered by kind, in a list or a grid. */
@Composable
fun LibraryScreen(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    var kind by rememberSaveable { mutableStateOf<Kind?>(null) }
    var alphabetical by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar()
            Spacer(Modifier.width(12.dp))
            Text("Your Library", style = tabTitleStyle(), fontFamily = TitleFont, modifier = Modifier.weight(1f))
            BarButton(Icons.Rounded.Add, "New playlist") { creating = true }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (kind != null) {
                IconButton(onClick = { kind = null }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Show everything", modifier = Modifier.size(18.dp))
                }
            }
            Kind.entries.forEach { k ->
                if (kind == null || kind == k) {
                    if (LocalFloeStyle.current.layout.chipsHeader) {
                        Pill(k.label, selected = kind == k) { kind = if (kind == k) null else k }
                    } else {
                        FilterChip(selected = kind == k, onClick = { kind = if (kind == k) null else k }, label = { Text(k.label) }, shape = CircleShape)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { alphabetical = !alphabetical }) {
                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (alphabetical) "Alphabetical" else "Recents")
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { grid = !grid }) {
                Icon(
                    if (grid) Icons.AutoMirrored.Rounded.List else Icons.Rounded.GridView,
                    contentDescription = if (grid) "Show as a list" else "Show as a grid",
                )
            }
        }
        when (kind) {
            Kind.ALBUMS -> AlbumGrid(if (alphabetical) AlbumList.BY_NAME else AlbumList.RECENT, Modifier.fillMaxSize(), asList = !grid)
            Kind.ARTISTS -> AllArtists(alphabetical, grid)
            else -> Everything(kind, alphabetical, grid)
        }
    }
    if (creating) NewPlaylistDialog(onDone = { creating = false })
}

@Composable
private fun Everything(kind: Kind?, alphabetical: Boolean, grid: Boolean) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader {
        val api = app.api ?: error("Not signed in.")
        coroutineScope {
            val playlists = async { api.playlists() }
            val starred = async { runCatching { api.starred() }.getOrNull() }
            playlists.await() to starred.await()
        }
    }
    PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = loader.reload, modifier = Modifier.fillMaxSize()) {
        Loaded(loader) { (playlists, starred) ->
            val entries = buildList {
                playlists.forEach { p ->
                    add(Entry("p-${p.id}", p.name, "Playlist · ${plural(p.songCount, "song")}", p.coverArt, false, p.changed, PlaySource("Playlist", p.name)) { nav.playlist(p.id) })
                }
                if (kind == null && starred != null) {
                    starred.albums.forEach { a ->
                        add(Entry("al-${a.id}", a.name, "Album · ${a.artist}", a.coverArt, false, a.starredAt, PlaySource("Album", a.name)) { nav.album(a.id) })
                    }
                    starred.artists.forEach { a ->
                        add(Entry("ar-${a.id}", a.name, "Artist", a.coverArt, true, a.starredAt, PlaySource("Artist", a.name)) { nav.artist(a.id) })
                    }
                }
            }.let { list -> if (alphabetical) list.sortedBy { it.title.lowercase() } else list.sortedByDescending { it.sortDate } }
            val starredCount = starred?.songs?.size ?: 0
            EntryGrid(grid) {
                if (kind == null) {
                    item(key = "stats") {
                        if (grid) {
                            CoverCard("Your stats", "Top artists, songs and Floe Rewind", onClick = nav::stats) { IconCover(Icons.Rounded.Insights, null, it, shape = MaterialTheme.shapes.medium) }
                        } else {
                            LibraryRow("Your stats", "Top artists, songs and Floe Rewind", onClick = nav::stats) { IconCover(Icons.Rounded.Insights, 56.dp) }
                        }
                    }
                    item(key = "starred-songs") {
                        val subtitle = "Playlist · ${plural(starredCount, "song")}"
                        val likedPlaying = isSource("Your library", "Liked songs")
                        if (grid) {
                            CoverCard("Liked songs", subtitle, onClick = nav::starredSongs, current = likedPlaying) { LikedCover(null, it, shape = MaterialTheme.shapes.medium) }
                        } else {
                            LibraryRow("Liked songs", subtitle, onClick = nav::starredSongs, current = likedPlaying) { LikedCover(56.dp) }
                        }
                    }
                }
                items(entries, key = { it.key }) { e -> EntryView(e, grid) }
                if (entries.isEmpty() && kind != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Empty("No playlists yet", "Tap + to make one, or add songs to one from their menu.")
                    }
                } else if (entries.isEmpty() && starredCount == 0) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Empty("Make it yours", "Like albums, artists and songs, or make playlists, and they'll gather here.")
                    }
                }
            }
        }
    }
}

@Composable
private fun AllArtists(alphabetical: Boolean, grid: Boolean) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader { app.api?.artists().orEmpty() }
    PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = loader.reload, modifier = Modifier.fillMaxSize()) {
        Loaded(loader) { artists ->
            if (artists.isEmpty()) {
                Empty("No artists yet", "Artists show up once your server has music.")
                return@Loaded
            }
            // "Recents" puts the artists you've starred first, latest first.
            val sorted = if (alphabetical) artists.sortedBy { it.name.lowercase() }
            else artists.sortedWith(compareByDescending<Artist> { it.starredAt }.thenBy { it.name.lowercase() })
            EntryGrid(grid) {
                items(sorted, key = { it.id }) { a ->
                    EntryView(Entry(a.id, a.name, if (a.albumCount > 0) "Artist · ${plural(a.albumCount, "album")}" else "Artist", a.coverArt, true, a.starredAt, PlaySource("Artist", a.name)) { nav.artist(a.id) }, grid)
                }
            }
        }
    }
}

@Composable
private fun EntryGrid(grid: Boolean, content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = if (grid) GridCells.Adaptive(110.dp) else GridCells.Fixed(1),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = if (grid) 10.dp else 0.dp, end = if (grid) 10.dp else 0.dp, top = 4.dp, bottom = 4.dp + LocalBottomInset.current),
        content = content,
    )
}

@Composable
private fun EntryView(e: Entry, grid: Boolean) {
    val current = e.source?.let { isSource(it.kind, it.name) } == true
    if (grid) {
        CoverCard(e.title, e.subtitle, onClick = e.open, round = e.round, current = current) {
            Cover(e.coverArt, null, it, shape = if (e.round) CircleShape else MaterialTheme.shapes.medium)
        }
    } else {
        LibraryRow(e.title, e.subtitle, onClick = e.open, current = current) {
            Cover(e.coverArt, 56.dp, shape = if (e.round) CircleShape else MaterialTheme.shapes.small)
        }
    }
}

/** Names a new, empty playlist and opens it. */
@Composable
private fun NewPlaylistDialog(onDone: () -> Unit) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    var name by remember { mutableStateOf("") }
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
