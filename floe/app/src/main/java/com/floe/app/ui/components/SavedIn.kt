package com.floe.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.Playlist
import com.floe.app.api.Song
import com.floe.app.api.StarKind
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private enum class PlaylistSort(val label: String) { RECENT("Recents"), NAME("A–Z") }

/**
 * Where [songs] are saved, as a sheet over the whole screen: Liked songs (for one song), then your
 * playlists with a tick on each one the song is already in and a plus on the rest. Ticks and
 * pluses only change here until Done; Cancel leaves everything as it was. "New playlist" names one
 * and puts the songs in it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedInSheet(songs: List<Song>, onDone: () -> Unit) {
    val app = LocalFloe.current
    val single = songs.singleOrNull()
    val ids = songs.map { it.id }
    val loader = rememberLoader { app.api?.playlists().orEmpty() }
    val playlists = loader.value
    // What each playlist holds, so a song already in one shows ticked and can be taken out.
    val contents = remember { mutableStateMapOf<String, List<Song>>() }
    val chosen = remember { mutableStateMapOf<String, Boolean>() }
    val likedNow = single?.let { starred(it.id, it.starred) } ?: false
    var liked by remember { mutableStateOf<Boolean?>(null) }
    var find by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(PlaylistSort.RECENT) }
    var naming by remember { mutableStateOf(false) }

    LaunchedEffect(playlists, single?.id) {
        val api = app.api ?: return@LaunchedEffect
        if (single == null || playlists == null) return@LaunchedEffect
        val gate = Semaphore(4)
        coroutineScope {
            playlists.filter { it.id !in contents }.map { p ->
                async { gate.withPermit { runCatching { api.playlist(p.id).songs }.getOrNull()?.let { contents[p.id] = it } } }
            }.awaitAll()
        }
    }

    fun holds(p: Playlist) = single != null && contents[p.id]?.any { it.id == single.id } == true
    fun ticked(p: Playlist) = chosen[p.id] ?: holds(p)

    fun save() {
        val api = app.api
        val list = playlists.orEmpty()
        val adds = list.filter { ticked(it) && !holds(it) }
        val removes = list.filter { !ticked(it) && holds(it) }
        val likeChange = liked?.takeIf { single != null && it != likedNow }
        if (likeChange != null && single != null) app.setStarred(single.id, StarKind.SONG, likeChange)
        if (api != null && (adds.isNotEmpty() || removes.isNotEmpty())) {
            app.scope.launch {
                var failed: String? = null
                adds.forEach { p -> runCatching { api.addToPlaylist(p.id, ids) }.onFailure { failed = it.message ?: "Couldn't add to ${p.name}" } }
                removes.forEach { p ->
                    val at = contents[p.id].orEmpty().withIndex().filter { it.value.id == single?.id }.map { it.index }
                    runCatching { api.removeFromPlaylist(p.id, at) }.onFailure { failed = it.message ?: "Couldn't take it out of ${p.name}" }
                }
                app.say(
                    failed ?: when {
                        removes.isEmpty() && adds.size == 1 -> "Added to ${adds[0].name}"
                        adds.isEmpty() && removes.size == 1 -> "Removed from ${removes[0].name}"
                        else -> "Saved your changes"
                    },
                )
            }
        } else if (likeChange != null) {
            app.say(if (likeChange) "Added to Liked songs" else "Removed from Liked songs")
        }
        onDone()
    }

    if (naming) {
        NamePlaylistPage(playlists?.let(::nextPlaylistName), onCancel = { naming = false }) { name ->
            val api = app.api
            if (api != null) app.scope.launch {
                runCatching { api.createPlaylist(name, ids) }
                    .onSuccess { app.say("Added to $name") }
                    .onFailure { app.say(it.message ?: "Couldn't make the playlist") }
            }
            onDone()
        }
        return
    }

    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDone,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surfaceContainer,
    ) {
        SheetUnderNavBar()
        Box(Modifier.fillMaxHeight(0.95f)) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable(onClick = onDone).padding(vertical = 8.dp))
                    Spacer(Modifier.weight(1f))
                    Text("Done", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable(onClick = ::save).padding(vertical = 8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Saved in", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        "New playlist",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        modifier = Modifier.clip(CircleShape).clickable { naming = true }.padding(vertical = 8.dp),
                    )
                }
                LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 96.dp)) {
                    if (single != null) item(key = "liked") {
                        SavedRow("Liked songs", null, liked ?: likedNow, onToggle = { liked = !(liked ?: likedNow) }) { LikedCover(48.dp) }
                    }
                    item(key = "tools") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(6.dp)).background(scheme.surfaceContainerHighest).padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.weight(1f)) {
                                    if (find.isEmpty()) Text("Find playlist", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    BasicTextField(
                                        find,
                                        { find = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.labelLarge.copy(color = scheme.onSurface, fontWeight = FontWeight.Bold),
                                        cursorBrush = SolidColor(scheme.primary),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.height(36.dp).clip(RoundedCornerShape(6.dp)).background(scheme.surfaceContainerHighest)
                                    .clickable { sort = PlaylistSort.entries[(sort.ordinal + 1) % PlaylistSort.entries.size] }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(sort.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    when {
                        playlists == null && loader.state is Load.Failed -> item { Text((loader.state as Load.Failed).message, Modifier.padding(16.dp)) }
                        playlists == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                        else -> {
                            val q = find.trim()
                            val shown = playlists
                                .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
                                .let { l -> if (sort == PlaylistSort.NAME) l.sortedBy { it.name.lowercase() } else l.sortedByDescending { it.changed } }
                            items(shown, key = { it.id }) { p ->
                                SavedRow(p.name, plural(p.songCount, "song"), ticked(p), onToggle = { chosen[p.id] = !ticked(p) }) {
                                    Cover(p.coverArt, 48.dp, shape = RoundedCornerShape(4.dp))
                                }
                            }
                            if (shown.isEmpty()) item {
                                Text(
                                    if (q.isEmpty()) "No playlists yet" else "No playlists match “$q”",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }
                }
            }
            Button(
                onClick = ::save,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SavedRow(title: String, subtitle: String?, on: Boolean, onToggle: () -> Unit, cover: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        cover()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        Crossfade(on, label = "saved") { yes ->
            Icon(
                if (yes) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                contentDescription = if (yes) "Saved in $title" else "Add to $title",
                tint = if (yes) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
