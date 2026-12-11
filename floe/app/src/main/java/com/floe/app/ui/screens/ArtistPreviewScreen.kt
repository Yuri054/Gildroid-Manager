package com.floe.app.ui.screens

import android.content.Intent
import android.net.ConnectivityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.floe.app.api.Artist
import com.floe.app.api.Song
import com.floe.app.api.StarKind
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.PlusCheck
import com.floe.app.ui.components.SongSheet
import com.floe.app.ui.components.plural
import com.floe.app.ui.components.rememberCoverColor
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.components.starred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** How long each song's preview plays before it starts over. */
private const val CLIP_MS = 30_000L

/** The most a preview streams at, in kbps. */
private const val PREVIEW_KBPS = 96

private class PreviewFeed(val artist: Artist, val songs: List<Song>, val total: Int)

/**
 * A full-screen feed of an artist's songs, one per screen: swipe up for the next. Each plays a
 * 30-second clip from about a third of the way in, over its cover. Subsonic servers have no
 * music videos or looping clips, so the cover itself moves instead.
 */
@Composable
fun ArtistPreviewScreen(id: String) {
    val app = LocalFloe.current
    val loader = rememberLoader(id) {
        val api = app.api ?: error("Not signed in.")
        val detail = api.artist(id)
        coroutineScope {
            val top = async { runCatching { api.topSongs(detail.artist.name, 10) }.getOrDefault(emptyList()) }
            val tracks = detail.albums.take(15).map { album ->
                async { runCatching { api.album(album.id).songs }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
            // Their best-known songs first, then the rest of their library in a shuffle.
            val seen = HashSet<String>()
            val songs = (top.await() + tracks.shuffled()).filter { seen.add(it.id) }.take(80)
            if (songs.isEmpty()) error("${detail.artist.name} has no songs on your server.")
            PreviewFeed(detail.artist, songs, detail.albums.sumOf { it.songCount })
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Loaded(loader, Modifier.fillMaxSize()) { feed -> Feed(feed) }
        // Back stays reachable while it loads, or if it fails.
        if (loader.value == null) {
            IconButton(onClick = LocalNav.current::back, modifier = Modifier.statusBarsPadding().padding(4.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
            }
        }
    }
}

@Composable
private fun Feed(feed: PreviewFeed) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val server by app.settings.server.collectAsState()
    val songs = feed.songs
    val pager = rememberPagerState { songs.size }

    // A small buffer: a clip starts playing after half a second of it, rather than waiting for more.
    val preview = remember {
        ExoPlayer.Builder(context)
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(5_000, 20_000, 500, 1_000)
                    .build(),
            )
            .build()
    }
    var playing by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    DisposableEffect(preview) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        }
        preview.addListener(listener)
        onDispose {
            preview.removeListener(listener)
            preview.release()
        }
    }
    // The previews take over from whatever was playing.
    LaunchedEffect(Unit) { if (app.player.state.value.playing) app.player.toggle() }
    LaunchedEffect(muted) { preview.volume = if (muted) 0f else 1f }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { preview.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (!paused) preview.play() }

    // Play the clip of the song on screen, and start it over when it's done.
    LaunchedEffect(pager.settledPage, server) {
        val song = songs.getOrNull(pager.settledPage) ?: return@LaunchedEffect
        val srv = server ?: return@LaunchedEffect
        // Clips stream small, so they start at once and swiping stays smooth: never more than
        // PREVIEW_KBPS, and less where the quality setting asks for less.
        val metered = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
        val chosen = if (metered) app.settings.mobileBitrate.value else app.settings.wifiBitrate.value
        val bitrate = if (chosen in 1 until PREVIEW_KBPS) chosen else PREVIEW_KBPS
        val length = song.duration * 1000L
        val start = if (length > CLIP_MS * 2) length * 3 / 10 else 0L
        val clip = if (length > 0) minOf(CLIP_MS, length - start) else CLIP_MS
        paused = false
        progress = 0f
        preview.setMediaItem(MediaItem.fromUri(srv.streamUrl(song.id, bitrate)), start)
        preview.prepare()
        preview.play()
        while (true) {
            delay(100)
            val at = preview.currentPosition
            progress = ((at - start).toFloat() / clip).coerceIn(0f, 1f)
            if (at >= start + clip || preview.playbackState == Player.STATE_ENDED) {
                preview.seekTo(start)
                if (!paused) preview.play()
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        VerticalPager(pager, Modifier.fillMaxSize(), key = { songs[it].id }) { page ->
            val song = songs[page]
            val current = page == pager.settledPage
            Page(
                song = song,
                artist = feed.artist,
                total = feed.total,
                style = page % 2,
                moving = current && playing,
                progress = if (current) progress else 0f,
                paused = current && paused,
                onTap = {
                    paused = !paused
                    if (paused) preview.pause() else preview.play()
                },
            )
        }
        // The bar over the feed: back, the artist, and sound on or off.
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
            Text(
                feed.artist.name,
                Modifier.weight(1f),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { muted = !muted }) {
                Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, if (muted) "Sound on" else "Sound off", tint = Color.White)
            }
        }
    }
}

@Composable
private fun Page(
    song: Song,
    artist: Artist,
    total: Int,
    style: Int,
    moving: Boolean,
    progress: Float,
    paused: Boolean,
    onTap: () -> Unit,
) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val tint = rememberCoverColor(song.coverArt) ?: Color(0xFF3A3A3A)
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap),
    ) {
        if (style == 0) Drifting(song.coverArt) else Centred(song.coverArt, tint, moving)
        // Darken the top and bottom so the words over them read.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f),
                    0.18f to Color.Transparent,
                    0.55f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.85f),
                ),
            ),
        )
        AnimatedVisibility(
            paused,
            Modifier.align(Alignment.Center),
            enter = fadeIn() + scaleIn(initialScale = 1.3f),
            exit = fadeOut(),
        ) {
            Icon(
                Icons.Rounded.PlayArrow, "Play",
                Modifier.size(84.dp).graphicsLayer { alpha = 0.8f },
                tint = Color.White,
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp),
        ) {
            // Who it's by, with Follow and Share.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(
                    artist.coverArt ?: song.coverArt, 36.dp,
                    Modifier.clickable { nav.artist(artist.id) },
                    shape = CircleShape,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(artist.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(plural(total, "song"), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                val following = starred(artist.id, artist.starred)
                Box(
                    Modifier
                        .clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = if (following) 0.5f else 0.9f), CircleShape)
                        .clickable { app.setStarred(artist.id, StarKind.ARTIST, !following) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(if (following) "Following" else "Follow", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${song.title} by ${song.artist.ifEmpty { artist.name }}")
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, "Share")) }
                }) { Icon(Icons.Rounded.Share, "Share", tint = Color.White) }
            }
            Spacer(Modifier.height(10.dp))
            // A few tags, from what the server knows about the song.
            Row(verticalAlignment = Alignment.CenterVertically) {
                val tags = buildList {
                    song.genre?.split(';', '/', ',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(2)?.forEach { add(it) }
                    song.year?.takeIf { it > 0 }?.let { add("${it / 10 * 10}s") }
                    song.album.takeIf { it.isNotBlank() && it != song.title }?.let { add(it) }
                }.map { "#" + it.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "") }.filter { it.length > 1 }
                Text(
                    tags.joinToString("  "),
                    Modifier.weight(1f),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More", tint = Color.White) }
            }
            Spacer(Modifier.height(6.dp))
            // The song: tap it for its album; the plus saves it.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(lerp(tint, Color.Black, 0.55f).copy(alpha = 0.85f))
                    .clickable { song.albumId?.let(nav::album) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(song.coverArt, 44.dp, shape = RoundedCornerShape(5.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist.ifEmpty { artist.name }, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val saved = starred(song.id, song.starred)
                PlusCheck(
                    saved,
                    Modifier
                        .clip(CircleShape)
                        .clickable { app.setStarred(song.id, StarKind.SONG, !saved) }
                        .padding(8.dp),
                    contentDescription = if (saved) "Saved" else "Save",
                    ring = Color.White,
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Color.White))
            }
        }
    }
    if (menu) SongSheet(listOf(song), title = song.title, subtitle = song.artist, coverArt = song.coverArt, single = song, onDismiss = { menu = false })
}

/** The cover, filling the screen and slowly drifting and zooming. */
@Composable
private fun Drifting(coverArt: String?) {
    val drift = rememberInfiniteTransition(label = "drift")
    val t = drift.animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse), label = "t")
    Cover(
        coverArt, null,
        Modifier.fillMaxSize().graphicsLayer {
            val k = t.value
            scaleX = 1.25f + 0.15f * k
            scaleY = scaleX
            translationX = (k - 0.5f) * size.width * 0.12f
            translationY = (0.5f - k) * size.height * 0.04f
        },
        shape = RoundedCornerShape(0.dp),
    )
}

/** The cover in the middle of its own colour, with sound bars either side that move to the music. */
@Composable
private fun Centred(coverArt: String?, tint: Color, moving: Boolean) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(lerp(tint, Color.Black, 0.2f), lerp(tint, Color.Black, 0.75f))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Bars(moving, mirrored = true)
            Spacer(Modifier.width(14.dp))
            Cover(
                coverArt, 240.dp,
                Modifier.shadow(24.dp, RoundedCornerShape(6.dp)),
                shape = RoundedCornerShape(6.dp),
            )
            Spacer(Modifier.width(14.dp))
            Bars(moving, mirrored = false)
        }
    }
}

@Composable
private fun Bars(moving: Boolean, mirrored: Boolean) {
    val beat = rememberInfiniteTransition(label = "bars")
    val t by beat.animateFloat(0f, 1f, infiniteRepeatable(tween(1_200, easing = LinearEasing)), label = "t")
    val count = 4
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until count) {
            val n = if (mirrored) count - 1 - i else i
            // Bars further from the cover are shorter; each moves at its own pace.
            val reach = 1f - n * 0.18f
            val wave = if (moving) {
                val phase = (t * (2 + n % 3) + n * 0.37f) * 2f * Math.PI.toFloat()
                0.35f + 0.65f * ((kotlin.math.sin(phase) + 1f) / 2f)
            } else 0.25f
            Box(
                Modifier
                    .width(5.dp)
                    .height((90 * reach * wave).coerceAtLeast(6f).dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f)),
            )
        }
    }
}
