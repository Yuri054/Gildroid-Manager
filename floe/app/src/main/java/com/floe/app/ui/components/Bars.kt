@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.Album
import com.floe.app.api.AlbumList
import kotlinx.coroutines.launch

/** A tab's header: the title in serif, settings at the end. */
@Composable
fun TabHeader(title: String = "Floe", actions: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNav.current
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(64.dp)
            .padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { AppTitle(title) }
        actions()
        IconButton(onClick = nav::settings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
    }
}

/** A detail screen's bar, with a way back. */
@Composable
fun BackBar(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNav.current
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
        },
        actions = actions,
    )
}

/** A section title with "See all" at the end. */
@Composable
fun SeeAllHeader(title: String, onSeeAll: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (onSeeAll != null) TextButton(onClick = onSeeAll) { Text("See all") }
    }
}

/** Every album, a page at a time as you scroll, in the order [type] sets. */
@Composable
fun AlbumGrid(type: AlbumList, modifier: Modifier = Modifier, header: (@Composable () -> Unit)? = null) {
    val app = LocalFloe.current
    val scope = rememberCoroutineScope()
    val albums = remember(type) { mutableStateListOf<Album>() }
    var done by remember(type) { mutableStateOf(false) }
    var loading by remember(type) { mutableStateOf(false) }
    var problem by remember(type) { mutableStateOf<String?>(null) }
    val page = 60
    fun more() {
        val api = app.api ?: return
        if (loading || done) return
        loading = true
        problem = null
        scope.launch {
            runCatching { api.albumList(type, page, albums.size) }
                .onSuccess { got ->
                    val seen = albums.mapTo(HashSet()) { it.id }
                    albums += got.filter { it.id !in seen }
                    // Random albums would repeat forever; one page is plenty.
                    if (got.size < page || type == AlbumList.RANDOM) done = true
                }
                .onFailure { problem = it.message ?: "Couldn't load the albums." }
            loading = false
        }
    }
    LaunchedEffect(type) { if (albums.isEmpty()) more() }
    if (albums.isEmpty() && problem != null) {
        Problem(problem!!, modifier, onRetry = ::more)
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        items(albums, key = { it.id }) { AlbumCard(it) }
        if (!done) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "more-${albums.size}") {
                LaunchedEffect(albums.size) { more() }
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    if (problem != null) TextButton(onClick = ::more) { Text("Couldn't load more. Try again") }
                    else CircularProgressIndicator()
                }
            }
        } else if (albums.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Empty("No albums here", "Albums show up here once your server has some" +
                    if (type == AlbumList.STARRED) " starred." else if (type == AlbumList.RECENT || type == AlbumList.FREQUENT) " played." else ".")
            }
        }
    }
}
