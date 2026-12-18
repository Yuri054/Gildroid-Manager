package com.floe.app.ui.screens

import com.floe.app.ui.components.datedWith
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.Album
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.Pill
import com.floe.app.ui.components.isSource
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.components.shelfTitleStyle

/** The kinds of release the Releases page sorts an artist's into, in its order. */
private enum class ReleaseKind(val label: String) { ALBUMS("Albums"), SINGLES("Singles and EPs"), COMPILATIONS("Compilations") }

/**
 * Which kind [album] is: as the server says where it does (OpenSubsonic's release types), or
 * else a short one (six songs or fewer, under half an hour) counts as a single or EP.
 */
/** What Spotify calls [album]: "Album", "Single", "EP" or "Compilation". */
internal fun releaseNoun(album: Album): String {
    val types = album.releaseTypes
    return when {
        album.compilation || "compilation" in types -> "Compilation"
        "ep" in types -> "EP"
        "single" in types -> "Single"
        "album" in types -> "Album"
        album.songCount in 1..3 && album.duration in 1 until 30 * 60 -> "Single"
        album.songCount in 4..6 && album.duration in 1 until 30 * 60 -> "EP"
        else -> "Album"
    }
}

private fun kindOf(album: Album): ReleaseKind {
    val types = album.releaseTypes
    return when {
        album.compilation || "compilation" in types -> ReleaseKind.COMPILATIONS
        "single" in types || "ep" in types -> ReleaseKind.SINGLES
        "album" in types -> ReleaseKind.ALBUMS
        album.songCount in 1..6 && album.duration in 1 until 30 * 60 -> ReleaseKind.SINGLES
        else -> ReleaseKind.ALBUMS
    }
}

/**
 * Everything by an artist, newest first, under Albums, Singles and EPs, and Compilations, as on
 * Spotify: a chip for each up top narrows it to that one, and the cross beside it goes back to all.
 */
@Composable
fun ReleasesScreen(artistId: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader(artistId) {
        if (com.floe.app.api.Monochrome.isArtist(artistId)) com.floe.app.api.Monochrome.artist(artistId).detail
        else {
            val api = app.api ?: error("Not signed in.")
            withMonochromeReleases(app, api.artist(artistId))
        }
    }
    var chosen by rememberSaveable(artistId) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Releases", centred = true)
        Loaded(loader, Modifier.weight(1f)) { detail ->
            // Albums without a date (Bandcamp's) get one found elsewhere, so they sort into place.
            val found = com.floe.app.ui.components.rememberFoundDates(detail.albums)
            val groups = remember(detail, found) {
                detail.albums.map { it.datedWith(found) }
                    .sortedWith(compareByDescending<Album> { it.releaseDate ?: it.year?.toString() ?: "" }.thenBy { it.name.lowercase() })
                    .groupBy(::kindOf)
            }
            val kinds = ReleaseKind.entries.filter { groups[it].orEmpty().isNotEmpty() }
            val pick = kinds.firstOrNull { it.name == chosen }
            Column(Modifier.fillMaxSize()) {
                if (kinds.size > 1) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (pick != null) {
                            // The cross to show every kind again, then just the chosen chip.
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { chosen = null }
                                    .semantics { contentDescription = "Show every kind" },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            Pill(pick.label, selected = true, compact = true) { chosen = null }
                        } else {
                            kinds.forEach { k -> Pill(k.label, selected = false, compact = true) { chosen = k.name } }
                        }
                    }
                }
                Crossfade(pick, animationSpec = tween(220), label = "releases") { only ->
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                        (if (only == null) kinds else listOf(only)).forEach { k ->
                            item(key = "h-${k.name}") {
                                Text(k.label, style = shelfTitleStyle(), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp))
                            }
                            items(groups[k].orEmpty(), key = { "${k.name}-${it.id}" }) { album ->
                                ReleaseLine(album, current = isSource("Album", album.name)) { nav.album(album.id) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A release: its cover, its name, and its year. */
@Composable
private fun ReleaseLine(album: Album, current: Boolean, onClick: () -> Unit) {
    Row(
        // No light-up when pressed, as in Your Library and on Spotify.
        Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(album.coverArt, 88.dp, shape = MaterialTheme.shapes.small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                album.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val year = album.year?.toString() ?: album.releaseDate?.take(4)
            if (year != null) {
                Text(year, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
