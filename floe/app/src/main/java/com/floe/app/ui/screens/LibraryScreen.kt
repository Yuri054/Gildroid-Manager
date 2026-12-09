@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.floe.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.floe.app.api.AlbumList
import com.floe.app.ui.components.ActionRow
import com.floe.app.ui.components.CompactButtonPadding
import com.floe.app.ui.components.AlbumCard
import com.floe.app.ui.components.AlbumGrid
import com.floe.app.ui.components.ArtistRow
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.PlaylistRow
import com.floe.app.ui.components.SectionHeader
import com.floe.app.ui.components.SongRow
import com.floe.app.ui.components.TabHeader
import com.floe.app.ui.components.rememberLoader

private val SORTS = listOf(AlbumList.BY_NAME, AlbumList.BY_ARTIST, AlbumList.NEWEST, AlbumList.FREQUENT, AlbumList.RANDOM)
private val TABS = listOf("Albums", "Artists", "Playlists", "Starred")

/** Albums, artists, playlists and starred things. */
@Composable
fun LibraryScreen(modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier.fillMaxSize()) {
        TabHeader("Library")
        PrimaryTabRow(selectedTabIndex = tab) {
            TABS.forEachIndexed { i, label ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label, maxLines = 1, softWrap = false) })
            }
        }
        when (tab) {
            0 -> AlbumsTab()
            1 -> ArtistsTab()
            2 -> PlaylistsTab()
            else -> StarredTab()
        }
    }
}

@Composable
private fun AlbumsTab() {
    var sort by rememberSaveable { mutableStateOf(AlbumList.BY_NAME) }
    AlbumGrid(sort, Modifier.fillMaxSize(), header = {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SORTS.forEach { s -> FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label) }) }
        }
    })
}

@Composable
private fun ArtistsTab() {
    val app = LocalFloe.current
    val loader = rememberLoader { app.api?.artists().orEmpty() }
    PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = loader.reload, modifier = Modifier.fillMaxSize()) {
        Loaded(loader) { artists ->
            if (artists.isEmpty()) {
                Empty("No artists yet", "Artists show up once your server has music.")
                return@Loaded
            }
            val groups = artists.groupBy { a -> a.name.firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#' }
            LazyColumn(Modifier.fillMaxSize()) {
                groups.forEach { (letter, list) ->
                    stickyHeader(key = "h-$letter") {
                        Text(
                            "$letter",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(list, key = { it.id }) { ArtistRow(it) }
                }
            }
        }
    }
}

@Composable
private fun PlaylistsTab() {
    val app = LocalFloe.current
    val loader = rememberLoader { app.api?.playlists().orEmpty() }
    PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = loader.reload, modifier = Modifier.fillMaxSize()) {
        Loaded(loader) { playlists ->
            LazyColumn(Modifier.fillMaxSize()) {
                if (playlists.isEmpty()) {
                    item { Empty("No playlists yet", "Hold a song, or tap its menu, and choose Add to a playlist to make one.") }
                }
                items(playlists, key = { it.id }) { PlaylistRow(it) }
            }
        }
    }
}

@Composable
private fun StarredTab() {
    val app = LocalFloe.current
    val loader = rememberLoader { app.api?.starred() ?: error("Not signed in.") }
    PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = loader.reload, modifier = Modifier.fillMaxSize()) {
        Loaded(loader) { starred ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (starred.songs.isEmpty() && starred.albums.isEmpty() && starred.artists.isEmpty()) {
                    item { Empty("Nothing starred yet", "Star songs, albums and artists you love and they'll gather here.") }
                }
                if (starred.albums.isNotEmpty()) {
                    item { SectionHeader("Albums") }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                            items(starred.albums, key = { it.id }) { AlbumCard(it, width = 140.dp) }
                        }
                    }
                }
                if (starred.artists.isNotEmpty()) {
                    item { SectionHeader("Artists") }
                    items(starred.artists, key = { "a-" + it.id }) { ArtistRow(it) }
                }
                if (starred.songs.isNotEmpty()) {
                    item { SectionHeader("Songs") }
                    item {
                        ActionRow {
                            Button(onClick = { app.player.play(starred.songs) }, modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp)); Text("Play", maxLines = 1)
                            }
                            FilledTonalButton(onClick = { app.player.play(starred.songs, shuffle = true) }, modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp)); Text("Shuffle", maxLines = 1)
                            }
                        }
                    }
                    itemsIndexed(starred.songs, key = { _, s -> "s-" + s.id }) { i, song ->
                        SongRow(song, onClick = { app.player.play(starred.songs, i) })
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}
