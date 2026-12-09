@file:OptIn(ExperimentalFoundationApi::class)

package com.floe.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.floe.app.api.Artist
import com.floe.app.api.Playlist

/** A titled row of things to scroll sideways, with "Show all" when there's more. */
fun LazyListScope.shelf(key: String, title: String, onShowAll: (() -> Unit)? = null, content: LazyListScope.() -> Unit) {
    item(key = "shelf-h-$key") {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (onShowAll != null) TextButton(onClick = onShowAll) { Text("Show all") }
        }
    }
    item(key = "shelf-r-$key") {
        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp), content = content)
    }
}

/** A square of colour with an icon, for things with no cover of their own (starred songs, shuffle). */
@Composable
fun IconCover(icon: ImageVector, size: Dp?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    val scheme = MaterialTheme.colorScheme
    Box(
        (if (size != null) modifier.size(size) else modifier)
            .clip(shape)
            .background(Brush.linearGradient(listOf(scheme.primary, scheme.tertiary))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.fillMaxSize(0.45f))
    }
}

/** One of the home screen's quick picks: a small cover and a name, two to a row. */
@Composable
fun QuickTile(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, cover: @Composable () -> Unit) {
    Row(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cover()
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

/** The big round play button of album, playlist and artist pages. */
@Composable
fun PlayFab(onClick: () -> Unit, playing: Boolean = false, enabled: Boolean = true) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        modifier = Modifier.size(56.dp),
        colors = IconButtonDefaults.filledIconButtonColors(),
    ) {
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (playing) "Pause" else "Play",
            modifier = Modifier.size(32.dp),
        )
    }
}

/** A row in Your Library or search: cover, name, and what it is. */
@Composable
fun LibraryRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    cover: @Composable () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cover()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A cover over a name and a line under it, for shelves and grids. */
@Composable
fun CoverCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    round: Boolean = false,
    cover: @Composable (Modifier) -> Unit,
) {
    Column(
        (if (width != null) modifier.width(width) else modifier)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        cover(Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotEmpty()) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PlaylistCard(playlist: Playlist, modifier: Modifier = Modifier, width: Dp? = null) {
    val nav = LocalNav.current
    CoverCard(playlist.name, plural(playlist.songCount, "song"), onClick = { nav.playlist(playlist.id) }, modifier = modifier, width = width) {
        Cover(playlist.coverArt, null, it, shape = MaterialTheme.shapes.medium)
    }
}

@Composable
fun ArtistCard(artist: Artist, modifier: Modifier = Modifier, width: Dp? = null) {
    val nav = LocalNav.current
    CoverCard(artist.name, "Artist", onClick = { nav.artist(artist.id) }, modifier = modifier, width = width, round = true) {
        Cover(artist.coverArt, null, it, shape = CircleShape)
    }
}
