package com.floe.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.floe.app.api.WorldAlbum
import com.floe.app.api.WorldSearch
import com.floe.app.api.WorldTrack
import kotlinx.coroutines.delay

/** A cover from the web (not your server), grey with a note until it loads. */
@Composable
fun WebCover(url: String?, size: Dp?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    Box(
        (if (size != null) modifier.size(size) else modifier).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.fillMaxSize(0.4f))
        if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** "Album • 2019", and "Wanted" when it's on your list. */
private fun WorldAlbum.line(wanted: Boolean) = listOfNotNull(type, year.ifEmpty { null }, if (wanted) "Wanted" else null).joinToString(" • ")

/** A release your server doesn't have, greyed: its cover, name and year. Tap to preview it. */
@Composable
fun WorldAlbumRow(album: WorldAlbum, cover: Dp, onClick: () -> Unit) {
    val app = LocalFloe.current
    val mono by app.settings.monochrome.collectAsState()
    val wanted = !mono && app.wanted.albums.collectAsState().value.any { it.id == album.id }
    Row(
        Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WebCover(album.coverUrl, cover, Modifier.alpha(0.4f), shape = MaterialTheme.shapes.small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).alpha(if (wanted) 0.8f else 0.5f)) {
            Text(album.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                album.line(wanted),
                style = MaterialTheme.typography.bodyMedium,
                color = if (wanted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A wanted release as a card on Home's shelf. */
@Composable
fun WorldAlbumCard(album: WorldAlbum, width: Dp, onClick: () -> Unit) {
    Column(Modifier.width(width).clickable(interactionSource = null, indication = null, onClick = onClick).padding(8.dp)) {
        WebCover(album.coverUrl, null, Modifier.fillMaxWidth().height(width - 16.dp), shape = MaterialTheme.shapes.medium)
        Spacer(Modifier.height(8.dp))
        Text(album.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(album.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A release your server doesn't have: its songs, each with Deezer's 30-second preview (over
 * whatever was playing, which pauses), a button to want it and one to find it on Bandcamp.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldAlbumSheet(album: WorldAlbum, onDismiss: () -> Unit) {
    val app = LocalFloe.current
    val context = LocalContext.current
    val mono by app.settings.monochrome.collectAsState()
    // Albums you want is off while Monochrome is on.
    val wanted = !mono && app.wanted.albums.collectAsState().value.any { it.id == album.id }
    val tracks by produceState<List<WorldTrack>?>(null, album.id) {
        value = runCatching { WorldSearch.tracks(album) }.getOrDefault(emptyList())
    }
    var previewing by remember { mutableStateOf<Int?>(null) }
    val player = remember { androidx.media3.exoplayer.ExoPlayer.Builder(context).build() }
    DisposableEffect(player) {
        val ended = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_ENDED) previewing = null
            }
        }
        player.addListener(ended)
        onDispose { player.removeListener(ended); player.release() }
    }
    LaunchedEffect(previewing) {
        if (previewing != null) { delay(31_000); player.stop(); previewing = null }
    }
    fun preview(i: Int, t: WorldTrack) {
        if (previewing == i) { player.stop(); previewing = null; return }
        val url = t.previewUrl ?: return
        if (app.player.state.value.playing) app.player.toggle()
        player.setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
        player.prepare()
        player.play()
        previewing = i
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            item {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    WebCover(album.coverUrl, 120.dp, shape = MaterialTheme.shapes.small)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(album.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(album.artist, style = MaterialTheme.typography.bodyMedium)
                        Text(album.line(false), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Not on your server", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!mono) com.floe.app.ui.components.PillButton(onClick = { app.wanted.toggle(album) }) {
                        Icon(if (wanted) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp),
                            tint = if (wanted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.width(6.dp))
                        Text(if (wanted) "Wanted" else "Want")
                    }
                    com.floe.app.ui.components.PillButton(onClick = {
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(WorldSearch.bandcampSearch(album)))) }
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Find on Bandcamp")
                    }
                }
            }
            val list = tracks
            when {
                list == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                list.isEmpty() -> item { Text("Deezer has no songs listed for this.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else -> itemsIndexed(list) { i, t ->
                    val on = previewing == i
                    val accent = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = t.previewUrl != null) { preview(i, t) }.padding(horizontal = 16.dp, vertical = 12.dp)
                            .alpha(if (t.previewUrl != null) 1f else 0.5f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(32.dp)) {
                            if (on) Icon(Icons.Rounded.GraphicEq, "Previewing", tint = accent, modifier = Modifier.size(18.dp))
                            else Text("${t.number}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(t.title, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(formatTime(t.seconds * 1000L), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
