package com.floe.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.floe.app.api.WorldAlbum
import com.floe.app.data.NewRelease
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.WebCover
import com.floe.app.ui.components.WorldAlbumSheet
import com.floe.app.ui.components.releaseShort
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * What's New, as Spotify's: releases from the artists you follow in the last eight weeks,
 * newest first, the past week under "New" and the rest under "Earlier". Ones on your server
 * open their album; the rest, greyed, open what Deezer knows and where to find them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewScreen() {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val mono by app.settings.monochrome.collectAsState()
    // Monochrome turns off the Deezer-found releases, so only the server's own show while it's on.
    val allReleases by app.newReleases.releases.collectAsState()
    val releases = if (mono) allReleases.filter { it.albumId != null } else allReleases
    val progress by app.newReleases.progress.collectAsState()
    val scope = rememberCoroutineScope()
    var openWorld by remember { mutableStateOf<WorldAlbum?>(null) }
    openWorld?.let { WorldAlbumSheet(it) { openWorld = null } }
    // Seen once you've been here; and looked for again if it's been a day.
    LaunchedEffect(releases) { app.newReleases.markSeen() }
    LaunchedEffect(Unit) { app.newReleases.refreshIfDue() }
    val weekAgo = LocalDate.now().minusDays(7).toString()
    val (fresh, earlier) = releases.partition { it.date >= weekAgo }
    Column(Modifier.fillMaxSize()) {
        BackBar("What's New")
        progress?.let { (done, of) ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    "Checking $done of $of artists you follow",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.padding(top = 4.dp))
                LinearProgressIndicator(progress = { if (of == 0) 0f else done / of.toFloat() }, modifier = Modifier.fillMaxWidth())
            }
        }
        PullToRefreshBox(
            isRefreshing = false,
            onRefresh = { scope.launch { runCatching { app.newReleases.refresh() } } },
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                item {
                    Text(
                        "The latest releases from artists you follow.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (releases.isEmpty() && progress == null) item {
                    Empty(
                        "Nothing new yet",
                        if (mono) "Follow artists and their new releases show up here. While Monochrome is on, only releases already on your server show."
                        else if (app.settings.searchWorld.value) "Follow artists and their new releases show up here. Pull down to look again."
                        else "Follow artists and their new releases show up here. Turn on Search beyond your server in Settings to hear of ones your server doesn't have yet.",
                    )
                }
                if (fresh.isNotEmpty()) {
                    item(key = "new-h") { WhatsNewHeading("New") }
                    items(fresh, key = { "n-" + it.key }) { r -> NewReleaseRow(r) { open(r, nav, { openWorld = it }) } }
                }
                if (earlier.isNotEmpty()) {
                    item(key = "earlier-h") { WhatsNewHeading("Earlier") }
                    items(earlier, key = { "e-" + it.key }) { r -> NewReleaseRow(r) { open(r, nav, { openWorld = it }) } }
                }
            }
        }
    }
}

private fun open(r: NewRelease, nav: com.floe.app.ui.components.Nav, world: (WorldAlbum) -> Unit) {
    if (r.albumId != null) nav.album(r.albumId) else r.world?.let(world)
}

@Composable
private fun WhatsNewHeading(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** A release: its cover, then when it came out, its name, and what it is and whose. */
@Composable
private fun NewReleaseRow(r: NewRelease, onClick: () -> Unit) {
    val owned = r.albumId != null
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NewReleaseCover(r, 72.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).alpha(if (owned) 1f else 0.5f)) {
            Text(
                releaseShort(r.date, null) ?: r.date,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(r.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(r.type, r.artist).joinToString(" • ") + if (owned) "" else " • Not in your library",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun NewReleaseCover(r: NewRelease, size: Dp?, modifier: Modifier = Modifier) {
    if (r.albumId != null) Cover(r.coverArt, size, modifier, shape = MaterialTheme.shapes.small)
    else WebCover(r.world?.coverUrl, size, modifier.alpha(0.4f), shape = MaterialTheme.shapes.small)
}

/** A new release as a card on Home's shelf. */
@Composable
internal fun NewReleaseCard(r: NewRelease, width: Dp, onClick: () -> Unit) {
    Column(Modifier.width(width).clickable(interactionSource = null, indication = null, onClick = onClick).padding(8.dp)) {
        NewReleaseCover(r, width - 16.dp)
        Spacer(Modifier.padding(top = 8.dp))
        Text(r.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOf(r.type, r.artist).joinToString(" • "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
