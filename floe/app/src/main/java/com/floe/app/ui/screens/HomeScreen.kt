@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import com.floe.app.ui.components.isSource
import com.floe.app.ui.components.Pill
import com.floe.app.ui.components.LikedCover
import com.floe.app.ui.components.LocalBottomInset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.ui.components.Avatar
import androidx.compose.ui.graphics.Brush
import com.floe.app.ui.theme.hasGradient
import com.floe.app.ui.theme.accentColors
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.AlbumList
import com.floe.app.api.Playlist
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.BarButton
import com.floe.app.ui.components.AlbumCard
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.IconCover
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.PlaylistCard
import com.floe.app.ui.components.QuickTile
import com.floe.app.ui.components.HomeSkeleton
import com.floe.app.ui.components.shelfCardWidth
import com.floe.app.ui.components.quickTileHeight
import com.floe.app.ui.components.rememberLoader
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import com.floe.app.api.FromPhoneOnly
import com.floe.app.ui.components.shelf
import com.floe.app.ui.theme.TitleFont
import com.floe.app.ui.theme.TitleWeight
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Calendar

/** Shuffles songs from the whole library. */
fun shuffleAll(app: FloeApp) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching { api.randomSongs(200) }
            .onSuccess { if (it.isEmpty()) app.say("No songs on the server yet.") else app.player.play(it, source = PlaySource("Shuffle", "All your music")) }
            .onFailure { app.say(it.message ?: "Couldn't shuffle your music.") }
    }
}

/** Plays your starred songs, shuffled. */
fun playStarred(app: FloeApp) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching { api.starred().songs }
            .onSuccess { if (it.isEmpty()) app.say("Like songs and they'll play here.") else app.player.play(it, shuffle = true, source = PlaySource("Your library", "Liked songs")) }
            .onFailure { app.say(it.message ?: "Couldn't load your liked songs.") }
    }
}

private class HomeData(
    val recent: List<Album>,
    val newest: List<Album>,
    val frequent: List<Album>,
    val starred: List<Album>,
    val random: List<Album>,
    val playlists: List<Playlist>,
)

private class Tile(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector?, val coverArt: String?, val source: PlaySource? = null, val onClick: () -> Unit)

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** Whether Discover has picked its albums since Floe started. */
private var discoverPicked = false

/** Quick picks up top, then shelves of albums and playlists. */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val vibeReady by app.settings.geminiKey.collectAsState()
    val loader = rememberLoader {
        val api = app.api ?: error("Not signed in.")
        coroutineScope {
            // Newest has to load; the others may fail quietly (an older server, say).
            fun quiet(type: AlbumList) = async { runCatching { api.albumList(type, 20) }.getOrDefault(emptyList()) }
            val newest = async { api.albumList(AlbumList.NEWEST, 20) }
            val recent = quiet(AlbumList.RECENT)
            val frequent = quiet(AlbumList.FREQUENT)
            val starred = quiet(AlbumList.STARRED)
            // Discover picks new albums once a run (or on pull to refresh), then keeps them, so
            // coming back to Home doesn't swap in a shelf of covers that have to load.
            val fromPhone = currentCoroutineContext()[FromPhoneOnly.Key] != null
            val random = if (!discoverPicked) quiet(AlbumList.RANDOM).also { if (!fromPhone) discoverPicked = true } else async {
                runCatching { withContext(FromPhoneOnly) { api.albumList(AlbumList.RANDOM, 20) } }.getOrNull()
                    ?: runCatching { api.albumList(AlbumList.RANDOM, 20) }.getOrDefault(emptyList())
            }
            val playlists = async { runCatching { api.playlists() }.getOrDefault(emptyList()) }
            HomeData(recent.await(), newest.await(), frequent.await(), starred.await(), random.await(), playlists.await())
        }
    }
    val layout = LocalFloeStyle.current.layout
    // With a chips header, Home can show everything, just albums, or just playlists.
    var filter by rememberSaveable { mutableStateOf(HomeFilter.ALL) }
    val albums = filter != HomeFilter.PLAYLISTS
    val lists = filter != HomeFilter.ALBUMS
    Column(modifier.fillMaxSize()) {
        if (layout.chipsHeader) {
            Row(
                // Measured against Spotify: a lower bar, a 32dp picture 12dp from the first chip.
                Modifier.fillMaxWidth().statusBarsPadding().height(48.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.padding(end = 4.dp)) { Avatar(size = 32.dp) }
                HomeFilter.entries.forEach { f -> Pill(f.label, selected = filter == f) { filter = f } }
            }
        } else Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                greeting(),
                // In the theme's gradient, if it has one.
                style = if (hasGradient) {
                    MaterialTheme.typography.headlineSmall.copy(brush = Brush.linearGradient(accentColors(emptyList())))
                } else {
                    MaterialTheme.typography.headlineSmall
                },
                fontFamily = TitleFont,
                fontWeight = TitleWeight,
                modifier = Modifier.weight(1f),
            )
            if (!layout.initialAvatar) BarButton(Icons.Outlined.Settings, "Settings", onClick = nav::settings)
        }
        PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = { discoverPicked = false; loader.reload() }, modifier = Modifier.weight(1f)) {
            Loaded(loader, loading = { HomeSkeleton(if (albums) 8 else 0) }) { d ->
                val quick = (d.recent.ifEmpty { d.newest }).take(if (vibeReady.isNotEmpty()) 5 else 6)
                val sideMenu = LocalFloeStyle.current.layout.initialAvatar
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                    if (albums) item(key = "quick") {
                        // Fixed tiles first, then recent albums (or new ones before anything's played).
                        val tiles = buildList {
                            add(Tile("Liked songs", Icons.Rounded.Favorite, null, PlaySource("Your library", "Liked songs")) { playStarred(app) })
                            add(Tile("Shuffle all", Icons.Rounded.Shuffle, null, PlaySource("Shuffle", "All your music")) { shuffleAll(app) })
                            if (vibeReady.isNotEmpty()) add(Tile("Vibe mix", Icons.Rounded.AutoAwesome, null) { nav.vibe() })
                            quick.forEach { a -> add(Tile(a.name, null, a.coverArt, PlaySource("Album", a.name)) { nav.album(a.id) }) }
                        }
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            tiles.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { t ->
                                        QuickTile(t.title, t.onClick, Modifier.weight(1f), current = t.source?.let { isSource(it.kind, it.name) } == true) {
                                            val side = if (LocalFloeStyle.current.layout.filledCards) 56.dp else quickTileHeight()
                                            if (t.icon == Icons.Rounded.Favorite) LikedCover(side) else if (t.icon != null) IconCover(t.icon, side)
                                            else Cover(t.coverArt, side, shape = MaterialTheme.shapes.extraSmall)
                                        }
                                    }
                                    if (pair.size == 1) Box(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    // With a side menu, Rewind lives there instead.
                    if (filter == HomeFilter.ALL && !sideMenu) item(key = "rewind") { RewindBanner(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                    if (listOf(d.recent, d.newest, d.random).all { it.isEmpty() }) {
                        item { Empty("No music yet", "Your server has no albums yet, or it's still scanning. Pull down to check again.") }
                    }
                    if (albums) albumShelf("recent", "Jump back in", d.recent) { nav.albums(AlbumList.RECENT.type) }
                    if (albums) albumShelf("newest", "Recently added", d.newest) { nav.albums(AlbumList.NEWEST.type) }
                    if (lists && d.playlists.isNotEmpty()) {
                        shelf("playlists", "Your playlists") {
                            items(d.playlists, key = { it.id }) { PlaylistCard(it, width = shelfCardWidth()) }
                        }
                    }
                    if (albums) {
                        albumShelf("frequent", "Most played", d.frequent) { nav.albums(AlbumList.FREQUENT.type) }
                        albumShelf("starred", "Liked albums", d.starred) { nav.albums(AlbumList.STARRED.type) }
                        albumShelf("random", "Discover", d.random) { nav.albums(AlbumList.RANDOM.type) }
                    }
                    if (!albums && d.playlists.isEmpty()) {
                        item { Empty("No playlists yet", "Make one in Your Library.") }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.albumShelf(key: String, title: String, albums: List<Album>, onShowAll: () -> Unit) {
    if (albums.isEmpty()) return
    shelf(key, title, onShowAll) {
        items(albums, key = { it.id }) { AlbumCard(it, width = shelfCardWidth()) }
    }
}

private enum class HomeFilter(val label: String) { ALL("All"), ALBUMS("Albums"), PLAYLISTS("Playlists") }
