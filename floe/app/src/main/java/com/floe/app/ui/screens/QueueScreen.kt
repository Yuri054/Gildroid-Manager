package com.floe.app.ui.screens

import com.floe.app.ui.components.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.Song
import com.floe.app.ui.components.AddToPlaylistDialog
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.formatLength
import com.floe.app.ui.components.formatTime
import com.floe.app.ui.components.plural

/** What's playing and what's next: tap to jump, reorder or remove. */
@Composable
fun QueueScreen() {
    val app = LocalFloe.current
    val state by app.player.state.collectAsState()
    val list = rememberLazyListState()
    var save by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (state.index > 0) list.scrollToItem((state.index - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Queue") {
            IconButton(onClick = { save = true }, enabled = state.queue.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = "Save the queue as a playlist")
            }
            IconButton(onClick = app.player::clearUpcoming, enabled = state.queue.size > 1) {
                Icon(Icons.Outlined.ClearAll, contentDescription = "Clear the queue")
            }
        }
        if (state.queue.isEmpty()) {
            Empty("Nothing queued", "Play a song, an album or a playlist and it shows up here.")
            return@Column
        }
        Text(
            "${plural(state.queue.size, "song")} · ${formatLength(state.queue.sumOf { it.duration })}" +
                if (state.smart) " · Smart Shuffle" else if (state.shuffle) " · shuffled" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
            itemsIndexed(state.queue, key = { i, s -> "$i-${s.id}" }) { i, song ->
                QueueRow(
                    song,
                    current = i == state.index,
                    played = i < state.index,
                    canUp = i > 0,
                    canDown = i < state.queue.lastIndex,
                    onClick = { app.player.skipTo(i) },
                    onUp = { app.player.move(i, i - 1) },
                    onDown = { app.player.move(i, i + 1) },
                    onNext = { app.player.move(i, if (i < state.index) state.index else state.index + 1) },
                    onRemove = { app.player.remove(i) },
                    smart = song.id in state.smartIds,
                    onKeep = if (app.player.canKeep()) ({ app.player.keepSmart(song) }) else null,
                )
            }
        }
    }
    if (save) AddToPlaylistDialog(state.queue, onDone = { save = false })
}

@Composable
internal fun QueueRow(
    song: Song,
    current: Boolean,
    played: Boolean,
    canUp: Boolean,
    canDown: Boolean,
    onClick: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onNext: () -> Unit,
    onRemove: () -> Unit,
    /** Whether Smart Shuffle added it, marked with a sparkle. */
    smart: Boolean = false,
    /** Keeps a Smart Shuffle song in the playlist it's mixed into (the plus beside it). */
    onKeep: (() -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    val alpha = if (played) 0.6f else 1f
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (current) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.coverArt, 44.dp, shape = MaterialTheme.shapes.small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (current) FontWeight.SemiBold else null,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (smart) {
                    Icon(
                        com.floe.app.ui.components.FloeIcons.Sparkle,
                        contentDescription = "Added by Smart Shuffle",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    listOf(song.artist, if (song.duration > 0) formatTime(song.duration * 1000L) else "").filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (smart && onKeep != null) IconButton(onClick = onKeep) {
            com.floe.app.ui.components.PlusCheck(false, size = 22.dp, contentDescription = "Add to the playlist")
        }
        Box {
            IconButton(onClick = { menu = true }) { com.floe.app.ui.components.MoreDots("More for ${song.title}", muted = true) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (!current) DropdownMenuItem(text = { Text("Play next") }, onClick = { menu = false; onNext() })
                if (canUp) DropdownMenuItem(
                    text = { Text("Move up") },
                    leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null) },
                    onClick = { menu = false; onUp() },
                )
                if (canDown) DropdownMenuItem(
                    text = { Text("Move down") },
                    leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null) },
                    onClick = { menu = false; onDown() },
                )
                DropdownMenuItem(
                    text = { Text("Remove from the queue") },
                    leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                    onClick = { menu = false; onRemove() },
                )
            }
        }
    }
}
