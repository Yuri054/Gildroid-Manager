package com.floe.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.floe.app.api.Song
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.LocalFloe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One of the playlist's tool pills: an icon and a word, filled in the accent when [on]. */
@Composable
private fun ToolPill(label: String, icon: ImageVector, on: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(if (on) scheme.primary else scheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) scheme.onPrimary else scheme.onSurface, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (on) scheme.onPrimary else scheme.onSurface)
    }
}

/** Add, Edit, Name & details, Sort and Select, in a row that scrolls sideways. */
@Composable
internal fun PlaylistTools(
    selecting: Boolean,
    onAdd: () -> Unit,
    onEdit: () -> Unit,
    onDetails: () -> Unit,
    onSort: () -> Unit,
    onSelect: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ToolPill("Add", Icons.Rounded.Add, onClick = onAdd)
        ToolPill("Edit", Icons.Rounded.SwapVert, onClick = onEdit)
        ToolPill("Name & details", Icons.Outlined.Edit, onClick = onDetails)
        ToolPill("Sort", Icons.AutoMirrored.Rounded.Sort, onClick = onSort)
        ToolPill("Select", Icons.Outlined.Checklist, on = selecting, onClick = onSelect)
    }
}

/** A page over everything, with its own back arrow and title. */
@Composable
private fun FullPage(title: String, onClose: () -> Unit, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) { action?.invoke() }
                }
                Box(Modifier.weight(1f)) { content() }
            }
        }
    }
}

@Composable
private fun SongLine(song: Song, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null, trailing: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(4.dp)) }
        Cover(song.coverArt, 48.dp, shape = RoundedCornerShape(4.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

private enum class AddFrom(val label: String) { SUGGESTED("Suggested"), LIKED("Liked songs"), SEARCH("Search") }

/**
 * "Add to this playlist": songs to add with a plus each (a tick once added), from suggestions,
 * your liked songs, or a search at the bottom. [onClose] says whether anything was added.
 */
@Composable
internal fun AddToThisPlaylistPage(playlistId: String, already: Set<String>, onClose: (added: Boolean) -> Unit) {
    val app = LocalFloe.current
    var from by remember { mutableStateOf(AddFrom.SUGGESTED) }
    var query by remember { mutableStateOf("") }
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    val added = remember { mutableStateListOf<String>() }
    BackHandler { onClose(added.isNotEmpty()) }
    LaunchedEffect(from, query) {
        val api = app.api ?: return@LaunchedEffect
        songs = null
        songs = try {
            when (from) {
                AddFrom.SUGGESTED -> api.randomSongs(50)
                AddFrom.LIKED -> api.starred().songs
                AddFrom.SEARCH -> if (query.isBlank()) emptyList() else { delay(300); api.search(query.trim(), artists = 0, albums = 0, songs = 50).songs }
            }.filter { it.id !in already }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    fun add(song: Song) {
        val api = app.api ?: return
        if (song.id in added) return
        added += song.id
        app.scope.launch {
            runCatching { api.addToPlaylist(playlistId, listOf(song.id)) }.onFailure {
                added -= song.id
                app.say(it.message ?: "Couldn't add ${song.title}")
            }
        }
    }
    FullPage("Add to this playlist", onClose = { onClose(added.isNotEmpty()) }) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AddFrom.entries.filter { it != AddFrom.SEARCH }.forEach { f ->
                    com.floe.app.ui.components.Pill(f.label, from == f && query.isBlank()) { query = ""; from = f }
                }
            }
            Box(Modifier.weight(1f)) {
                val list = songs
                when {
                    list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    list.isEmpty() -> Text(
                        if (from == AddFrom.SEARCH) "No songs match “${query.trim()}”" else "Nothing to add from here",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                        items(list, key = { it.id }) { s ->
                            val done = s.id in added
                            SongLine(s, Modifier.clickable { add(s) }) {
                                IconButton(onClick = { add(s) }) {
                                    Icon(
                                        if (done) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                        contentDescription = if (done) "Added" else "Add ${s.title}",
                                        tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val scheme = MaterialTheme.colorScheme
            Row(
                Modifier.padding(16.dp).fillMaxWidth().height(48.dp).clip(CircleShape).background(scheme.surfaceContainerHighest).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("What would you like to add?", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                    BasicTextField(
                        query,
                        { query = it; from = if (it.isBlank()) AddFrom.SUGGESTED else AddFrom.SEARCH },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * "Edit playlist": the songs in their order, each with a minus to take it out and a handle to
 * drag it somewhere else. Nothing changes until Save, which writes the new order to the server.
 */
@Composable
internal fun EditPlaylistPage(songs: List<Song>, onCancel: () -> Unit, onSave: (List<Song>) -> Unit) {
    val list = remember { mutableStateListOf<Song>().apply { addAll(songs) } }
    var changed by remember { mutableStateOf(false) }
    var dragging by remember { mutableIntStateOf(-1) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 64.dp.toPx() }
    BackHandler(onBack = onCancel)
    FullPage("Edit playlist", onClose = onCancel, action = {
        Text(
            "Save",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clip(CircleShape).clickable(enabled = changed) { onSave(list.toList()) }.padding(12.dp),
        )
    }) {
        LazyColumn(Modifier.fillMaxSize()) {
            // Keyed by place too: a playlist can hold the same song twice.
            itemsIndexed(list, key = { i, s -> "${s.id}-${System.identityHashCode(s)}" }) { i, s ->
                val lifted = i == dragging
                SongLine(
                    s,
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) offset else 0f; shadowElevation = if (lifted) 12f else 0f }
                        .background(if (lifted) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface),
                    leading = {
                        IconButton(onClick = { list.removeAt(i); changed = true }) {
                            Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Take out ${s.title}")
                        }
                    },
                ) {
                    Box(
                        Modifier.size(48.dp).pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { dragging = list.indexOfFirst { it === s }; offset = 0f },
                                onDragEnd = { dragging = -1; offset = 0f },
                                onDragCancel = { dragging = -1; offset = 0f },
                            ) { change, amount ->
                                change.consume()
                                offset += amount.y
                                val at = dragging
                                if (at < 0) return@detectDragGestures
                                if (offset > rowPx / 2 && at < list.lastIndex) {
                                    list.add(at + 1, list.removeAt(at)); dragging = at + 1; offset -= rowPx; changed = true
                                } else if (offset < -rowPx / 2 && at > 0) {
                                    list.add(at - 1, list.removeAt(at)); dragging = at - 1; offset += rowPx; changed = true
                                }
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.DragHandle, contentDescription = "Drag to move ${s.title}")
                    }
                }
            }
        }
    }
}

/** What to do with the songs you've picked: take them out, add them to a playlist, or queue them. */
@Composable
internal fun SelectionBar(count: Int, canRemove: Boolean, onRemove: () -> Unit, onAddTo: () -> Unit, onQueue: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (count == 1) "1 song" else "$count songs", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
        if (canRemove) IconButton(onClick = onRemove, enabled = count > 0) { Icon(Icons.Outlined.Delete, contentDescription = "Remove from this playlist") }
        IconButton(onClick = onAddTo, enabled = count > 0) { Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = "Add to a playlist") }
        IconButton(onClick = onQueue, enabled = count > 0) { Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = "Add to queue") }
    }
}
