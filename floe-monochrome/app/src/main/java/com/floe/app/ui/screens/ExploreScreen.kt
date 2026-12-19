package com.floe.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.floe.app.api.MonochromeDiscover
import com.floe.app.data.Taste
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.AlbumCard
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.SongRow
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.components.shelf
import com.floe.app.ui.components.shelfCardWidth

/** The key of Explore for the genre [id] called [name]; with no id, the genre is found by name, and with neither, it's everything. */
fun exploreKey(id: Int?, name: String?): String = "${id ?: ""}|${name.orEmpty()}"

/**
 * Explore, from Monochrome: a genre's new releases, popular albums and popular songs (or
 * everything's, for Hot & new). New releases by artists you play come first, and artists you
 * mostly skip are left out. [key] is from [exploreKey].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(key: String) {
    val app = LocalFloe.current
    val askedId = key.substringBefore('|').toIntOrNull()
    val askedName = key.substringAfter('|', "").ifEmpty { null }
    var force by remember { mutableStateOf(false) }
    val loader = rememberLoader(key) {
        val genre = when {
            askedId != null -> MonochromeDiscover.Genre(askedId, askedName ?: "")
            askedName != null -> MonochromeDiscover.genreFor(askedName, MonochromeDiscover.genres())
            else -> null
        }
        val taste = Taste.of(app)
        val hidden = app.library.hidden.value.keys
        val found = MonochromeDiscover.explore(genre?.id ?: 0, force).also { force = false }
        val no = com.floe.app.data.NotInterested
        MonochromeDiscover.Explore(
            found.newAlbums.filter { it.id !in hidden && !taste.skips(it.artist) && !no.blocksAlbum(it) }.sortedByDescending { taste.heardArtist(it.artist) },
            found.albums.filter { it.id !in hidden && !taste.skips(it.artist) && !no.blocksAlbum(it) },
            found.songs.filter { !taste.skips(it.artist) && !no.blocks(it) },
        )
    }
    val title = askedName ?: "Hot & new"
    Column(Modifier.fillMaxSize()) {
        BackBar(title)
        PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = { force = true; loader.reload() }, modifier = Modifier.fillMaxSize()) {
            Loaded(loader) { e ->
                if (e.newAlbums.isEmpty() && e.albums.isEmpty() && e.songs.isEmpty()) {
                    Empty("Nothing here yet", "Monochrome didn't list anything for $title. Pull down to ask again.")
                    return@Loaded
                }
                val source = PlaySource("Playlist", "$title on Monochrome")
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                    if (e.newAlbums.isNotEmpty()) shelf("explore-new", "New releases") {
                        items(e.newAlbums, key = { "n-" + it.id }) { AlbumCard(it, width = shelfCardWidth()) }
                    }
                    if (e.albums.isNotEmpty()) shelf("explore-popular", "Popular albums") {
                        items(e.albums, key = { "p-" + it.id }) { AlbumCard(it, width = shelfCardWidth()) }
                    }
                    if (e.songs.isNotEmpty()) {
                        item(key = "songs-h") {
                            Text(
                                "Popular songs",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                            )
                        }
                        itemsIndexed(e.songs, key = { _, s -> "s-" + s.id }) { i, song ->
                            SongRow(song, onClick = { app.player.play(e.songs, i, source = source) })
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}
