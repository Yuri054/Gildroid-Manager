@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.floe.app.FloeApp
import com.floe.app.api.AlbumList
import com.floe.app.ui.components.ActionRow
import com.floe.app.ui.components.CompactButtonPadding
import com.floe.app.ui.components.AlbumCard
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.SeeAllHeader
import com.floe.app.ui.components.TabHeader
import com.floe.app.ui.components.rememberLoader
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val HOME_LISTS = listOf(AlbumList.NEWEST, AlbumList.RECENT, AlbumList.FREQUENT, AlbumList.STARRED, AlbumList.RANDOM)

/** Shuffles songs from the whole library. */
fun shuffleAll(app: FloeApp) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching { api.randomSongs(200) }
            .onSuccess { if (it.isEmpty()) app.say("No songs on the server yet.") else app.player.play(it) }
            .onFailure { app.say(it.message ?: "Couldn't shuffle your music.") }
    }
}

/** Plays your starred songs, shuffled. */
fun playStarred(app: FloeApp) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching { api.starred().songs }
            .onSuccess { if (it.isEmpty()) app.say("Star songs and they'll play here.") else app.player.play(it, shuffle = true) }
            .onFailure { app.say(it.message ?: "Couldn't load your starred songs.") }
    }
}

/** New, recent, favourite and random albums, a row of each. */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader {
        val api = app.api ?: error("Not signed in.")
        coroutineScope {
            HOME_LISTS.map { type ->
                async {
                    // The first list has to load; the others may fail quietly (an older server, say).
                    type to if (type == AlbumList.NEWEST) api.albumList(type, 20) else runCatching { api.albumList(type, 20) }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }
    }
    Column(modifier.fillMaxSize()) {
        TabHeader()
        PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = loader.reload, modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
            Loaded(loader) { sections ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    item {
                        ActionRow {
                            Button(onClick = { shuffleAll(app) }, modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Shuffle all", maxLines = 1)
                            }
                            FilledTonalButton(onClick = { playStarred(app) }, modifier = Modifier.weight(1f), contentPadding = CompactButtonPadding) {
                                Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Starred songs", maxLines = 1)
                            }
                        }
                    }
                    if (sections.all { it.second.isEmpty() }) {
                        item {
                            Empty(
                                "No music yet",
                                "Your server has no albums yet, or it's still scanning. Pull down to check again.",
                            )
                        }
                    }
                    for ((type, albums) in sections) {
                        if (albums.isEmpty()) continue
                        item(key = "h-${type.type}") {
                            SeeAllHeader(type.label, onSeeAll = { nav.albums(type.type) })
                        }
                        item(key = "r-${type.type}") {
                            LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                                items(albums, key = { it.id }) { AlbumCard(it, width = 150.dp) }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}
