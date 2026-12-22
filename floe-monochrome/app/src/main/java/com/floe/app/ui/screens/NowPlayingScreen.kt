package com.floe.app.ui.screens

import androidx.compose.foundation.layout.navigationBarsPadding
import com.floe.app.ui.components.roundClickable
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.IconButtonDefaults
import com.floe.app.ui.components.CoverAccent
import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.ui.components.themeGlow
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import com.floe.app.api.Lyrics
import com.floe.app.api.Song
import com.floe.app.player.showOutputSwitcher
import com.floe.app.ui.components.FloeIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.floe.app.api.StarKind
import com.floe.app.player.SleepTimer
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.coverTint
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.SongSheet
import com.floe.app.ui.components.formatTime
import com.floe.app.ui.components.rememberProgress
import com.floe.app.ui.components.starred
import kotlinx.coroutines.delay

/** The song that's on, big, with every control. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen() {
    val app = LocalFloe.current
    val song = app.player.state.collectAsState().value.current
    // A theme with a cover accent colours the player's buttons in the song's colour.
    val scroll = LocalFloeStyle.current.layout.player == "scroll"
    CoverAccent(song?.coverArt) { if (scroll) ScrollPlayer() else PlayerScreen() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerScreen() {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val state by app.player.state.collectAsState()
    val sleep by app.player.sleep.collectAsState()
    val song = state.current
    var menu by remember { mutableStateOf(false) }
    var sleepDialog by remember { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(song == null) { if (song == null) nav.back() }
    if (song == null) return

    val surface = MaterialTheme.colorScheme.surface
    val tint = coverTint(song.coverArt, surface, strength = 1.3f)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val layout = LocalFloeStyle.current.layout
    val sheet = com.floe.app.ui.components.LocalPlayerSheet.current
    Column(
        Modifier
            .fillMaxSize()
            // Down, it closes with the finger.
            .then(
                sheet?.let { sh ->
                    Modifier.draggable(
                        androidx.compose.foundation.gestures.rememberDraggableState { sh.dragBy(it) },
                        androidx.compose.foundation.gestures.Orientation.Vertical,
                        onDragStopped = { v -> sh.settle(v) },
                    )
                } ?: Modifier,
            )
            .then(
                // A theme with a glow lights the player with it too.
                if (layout.glow == "none") {
                    Modifier.background(Brush.verticalGradient(0f to tint, 0.7f to surface))
                } else {
                    Modifier.themeGlow(layout.glow, song.coverArt, layout.glowStrength, layout.glowMotion == "drift", state.playing)
                },
            )
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav::back) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close the player") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val source = playingFrom(state.source, song)?.let { (kind, name) -> com.floe.app.player.PlaySource(kind, name) }
                Text(
                    if (source != null) "Playing from ${source.kind.lowercase()}" else "Playing ${state.index + 1} of ${state.queue.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = quiet,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                if (source != null) {
                    Text(
                        source.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (sleep != null) {
                    Text(sleepLabel(sleep), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
            }
            IconButton(onClick = { sleepDialog = true }) {
                Icon(
                    if (sleep != null) Icons.Rounded.Bedtime else Icons.Outlined.Bedtime,
                    contentDescription = if (sleep != null) "Sleep timer is on" else "Sleep timer",
                    tint = if (sleep != null) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            if (showLyrics && !com.floe.app.api.Audiobooks.isSpoken(song?.id)) {
                LyricsPane(song)
            } else {
                Cover(
                    song.coverArt, null,
                    Modifier.widthIn(max = 480.dp).aspectRatio(1f, matchHeightConstraintsFirst = true),
                    shape = MaterialTheme.shapes.extraLarge,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clickable(enabled = song.albumId != null) { song.albumId?.let(nav::album) }
                        .basicMarquee(),
                )
                Text(
                    song.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = quiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = song.artistId != null) { song.artistId?.let(nav::artist) },
                )
            }
            Spacer(Modifier.width(8.dp))
            val isStarred = starred(song.id, song.starred)
            LikeOrMoreButton(onClick = { app.setStarred(song.id, StarKind.SONG, !isStarred, song) }) {
                Icon(
                    if (isStarred) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isStarred) "Unlike" else "Like",
                    tint = if (isStarred) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
            }
            LikeOrMoreButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More for this song")
            }
        }

        SeekBar()

        state.error?.let { problem ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = app.player::retry) { Text("Try again") }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (com.floe.app.api.Audiobooks.isSpoken(state.current?.id)) {
                SpeedButton()
            } else if (com.floe.app.player.Dj.isDj(state.source)) DjButton()
            else IconButton(onClick = app.player::cycleShuffle) {
                com.floe.app.ui.components.FlowingShuffleIcon(
                    on = state.shuffle,
                    onColor = MaterialTheme.colorScheme.primary,
                    offColor = quiet,
                    contentDescription = if (state.smart) "Smart Shuffle is on" else if (state.shuffle) "Shuffle is on" else "Shuffle is off",
                    image = if (state.smart) com.floe.app.ui.components.FloeIcons.SmartShuffle else com.floe.app.ui.components.FloeIcons.Shuffle,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = app.player::previous, modifier = Modifier.size(60.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(40.dp))
            }
            val lightPlay = LocalFloeStyle.current.layout.playButton == "light"
            FilledIconButton(
                onClick = app.player::toggle,
                modifier = Modifier.size(72.dp),
                colors = if (lightPlay) {
                    IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black)
                } else {
                    IconButtonDefaults.filledIconButtonColors()
                },
            ) {
                if (state.buffering && !state.playing) {
                    CircularProgressIndicator(Modifier.size(30.dp), color = if (lightPlay) Color.Black else MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp)
                } else {
                    Icon(
                        if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.playing) "Pause" else "Play",
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
            IconButton(onClick = app.player::next, modifier = Modifier.size(60.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(40.dp))
            }
            IconButton(onClick = app.player::cycleRepeat) {
                Icon(
                    if (state.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = when (state.repeat) {
                        Player.REPEAT_MODE_ONE -> "Repeating this song"
                        Player.REPEAT_MODE_ALL -> "Repeating the queue"
                        else -> "Repeat is off"
                    },
                    tint = if (state.repeat != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else quiet,
                )
            }
        }

        // Lyrics, where it plays, and the queue.
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // An audiobook has neither lyrics nor a queue to show: its chapters are on its page.
            val book = com.floe.app.api.Audiobooks.isSpoken(song?.id)
            if (book) Unit
            else if (showLyrics) {
                FilledTonalIconButton(onClick = { showLyrics = false }) { Icon(FloeIcons.Lyrics, contentDescription = "Hide the lyrics") }
            } else {
                IconButton(onClick = { showLyrics = true }) { Icon(FloeIcons.Lyrics, contentDescription = "Lyrics") }
            }
            com.floe.app.ui.components.ConnectButton()
            com.floe.app.ui.components.ChaptersButton(song?.id)
            if (!book) IconButton(onClick = nav::queue) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Queue") }
        }
    }

    if (menu) SongSheet(listOf(song), title = song.title, subtitle = song.artist, coverArt = song.coverArt, single = song, onDismiss = { menu = false })
    if (sleepDialog) SleepDialog(sleep, onDismiss = { sleepDialog = false })
}

/** The song's words in place of the cover; synced ones follow the song, and a tap on a line goes there. */
@Composable
private fun LyricsPane(song: Song) {
    val app = LocalFloe.current
    val online by app.settings.lyricsOnline.collectAsState()
    var loaded by remember(song.id) { mutableStateOf(false) }
    var lyrics by remember(song.id) { mutableStateOf<Lyrics?>(null) }
    LaunchedEffect(song.id, online) {
        loaded = false
        lyrics = app.lyrics.of(song)
        loaded = true
    }
    val l = lyrics
    when {
        !loaded -> CircularProgressIndicator()
        l == null || l.instrumental || l.lines.all { it.text.isBlank() } -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (l?.instrumental == true) "Instrumental" else "No lyrics for this song",
                style = MaterialTheme.typography.titleMedium,
            )
            if (l == null && !online) {
                Text(
                    "Find lyrics online is off in Settings",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        else -> {
            val translation = rememberTranslation(song, l)
            SyncedLines(l, translations = translation.lines)
        }
    }
}

@Composable
internal fun SyncedLines(
    lyrics: Lyrics,
    /** While choosing lines to share: the ones chosen; a tap then picks rather than seeks. */
    picked: Set<Int>? = null,
    onPick: (Int) -> Unit = {},
    /** Each line's translation, under it, as Spotify's; null for none. */
    translations: List<String>? = null,
) {
    val app = LocalFloe.current
    val list = rememberLazyListState()
    val progress = rememberProgress(app.player, everyMs = 200)
    val current = lyrics.lineAt(progress.positionMs)
    LaunchedEffect(current) {
        if (picked == null && current >= 0 && !list.isScrollInProgress) list.animateScrollToItem((current - 2).coerceAtLeast(0))
    }
    // The lines fade out toward the top and bottom edges rather than being cut off.
    val fadeTop = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
    val fadeBottom = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
    LazyColumn(
        Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val h = size.height
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        (fadeTop / h).coerceIn(0f, 0.5f) to Color.Black,
                        (1f - fadeBottom / h).coerceIn(0.5f, 1f) to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            },
        state = list,
        contentPadding = PaddingValues(top = 56.dp, bottom = 72.dp),
    ) {
        itemsIndexed(lyrics.lines) { i, line ->
            val on = !lyrics.synced || i == current
            val past = lyrics.synced && i < current
            // As on Spotify, the line being sung grows a little and takes more room around it.
            val lit = lyrics.synced && i == current
            val grow by animateFloatAsState(if (lit) 1f else 0f, androidx.compose.animation.core.tween(320), label = "lyric-grow")
            val alpha by animateFloatAsState(
                if (picked != null) (if (i in picked) 1f else 0.35f) else if (on) 1f else if (past) 0.55f else 0.35f,
                androidx.compose.animation.core.tween(320), label = "lyric-alpha",
            )
            val base = MaterialTheme.typography.headlineSmall
            val scale = 1f + 0.16f * grow
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = picked != null || line.startMs != null) {
                        if (picked != null) onPick(i) else line.startMs?.let(app.player::seekTo)
                    }
                    .padding(vertical = (6f + 12f * grow).dp),
            ) {
                Text(
                    line.text.ifBlank { "♪" },
                    style = base.copy(fontSize = if (base.fontSize.isSpecified) base.fontSize * scale else base.fontSize, lineHeight = if (base.lineHeight.isSpecified) base.lineHeight * scale else base.lineHeight),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                )
                // Its translation, as Spotify's: about two thirds the size, plain, a little dimmer.
                translations?.getOrNull(i)?.takeIf { it.isNotBlank() && line.text.isNotBlank() && it.trim() != line.text.trim() }?.let { t ->
                    Text(
                        t,
                        style = base.copy(
                            fontSize = if (base.fontSize.isSpecified) base.fontSize * 0.68f * scale else base.fontSize,
                            lineHeight = if (base.lineHeight.isSpecified) base.lineHeight * 0.68f * scale else base.lineHeight,
                        ),
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha * 0.85f),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        item {
            Text(
                "Lyrics from ${lyrics.source}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
    }
}

@Composable
internal fun sleepLabel(sleep: SleepTimer?): String {
    if (sleep == null) return "Sleep timer"
    if (sleep.endOfSong) {
        val id = LocalFloe.current.player.state.collectAsState().value.current?.id
        return when {
            com.floe.app.api.Podcasts.isEpisode(id) -> "Stops after this episode"
            com.floe.app.api.Audiobooks.isBook(id) -> "Stops after this chapter"
            else -> "Stops after this song"
        }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sleep) { while (true) { now = System.currentTimeMillis(); delay(1_000) } }
    val left = ((sleep.atMs ?: now) - now).coerceAtLeast(0)
    return "Stops in ${formatTime(left)}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SeekBar() {
    val app = LocalFloe.current
    val progress = rememberProgress(app.player)
    var dragging by remember { mutableStateOf<Float?>(null) }
    // Where a seek was asked to go: shown until the player reports it's there, so the bar doesn't jump back.
    var target by remember { mutableStateOf<Long?>(null) }
    val duration = progress.durationMs
    LaunchedEffect(progress.positionMs) { target?.let { t -> if (kotlin.math.abs(progress.positionMs - t) < 1_500) target = null } }
    LaunchedEffect(target) { if (target != null) { delay(5_000); target = null } }
    val shown = dragging ?: target?.let { if (duration > 0) (it.toFloat() / duration).coerceIn(0f, 1f) else null } ?: progress.fraction
    // Encore's bar is Spotify's: thinner around it, a smaller ball and a lighter line.
    val encore = LocalFloeStyle.current.layout.player == "scroll"
    Column(Modifier.fillMaxWidth().padding(top = if (encore) 11.dp else 8.dp)) {
        val active = if (LocalFloeStyle.current.layout.coverAccent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = if (encore) 0.3f else 0.2f)
        // Our own bar rather than Material's slider, whose line and thumb are measured
        // differently, leaving the filled part short of the ball. The line runs the full width,
        // lined up with the cover and the times, as on Spotify; the ball sits where the line ends.
        val density = androidx.compose.ui.platform.LocalDensity.current
        val enabled = duration > 0
        fun finish() {
            dragging?.let { f -> if (duration > 0) (f * duration).toLong().let { ms -> target = ms; app.player.seekTo(ms) } }
            dragging = null
        }
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .height(if (encore) 22.dp else 28.dp)
                .semantics {
                    contentDescription = "Seek"
                    progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(shown, 0f..1f)
                    if (enabled) setProgress { v -> dragging = v.coerceIn(0f, 1f); finish(); true }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        dragging = (down.position.x / size.width).coerceIn(0f, 1f)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                            change.consume()
                        }
                        finish()
                    }
                },
        ) {
            val line = with(density) { 3.dp.toPx() }
            val y = size.height / 2
            val x = size.width * shown.coerceIn(0f, 1f)
            drawLine(inactive, Offset(line / 2, y), Offset(size.width - line / 2, y), strokeWidth = line, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            if (x > 0f) drawLine(active, Offset(line / 2, y), Offset(maxOf(x, line / 2), y), strokeWidth = line, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val r = with(density) { (if (dragging != null) 7.dp else if (encore) 4.dp else 5.dp).toPx() }
            if (enabled) drawCircle(active, r, Offset(x, y))
        }
        Row(Modifier.fillMaxWidth()) {
            Text(formatTime((shown * duration).toLong()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(formatTime(duration), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Audiobook speeds, as Spotify offers them. */
internal val bookSpeeds = listOf(0.5f, 0.8f, 1f, 1.2f, 1.5f, 1.8f, 2f, 2.5f, 3f, 3.5f)

internal fun speedText(speed: Float): String =
    (if (speed % 1f == 0f) speed.toInt().toString() else "%.1f".format(java.util.Locale.US, speed)) + "x"

/** In shuffle's place while the DJ's on: something different, now. */
@Composable
internal fun DjButton(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    IconButton(onClick = app.dj::change, modifier = modifier) {
        Icon(com.floe.app.ui.components.FloeIcons.Sparkle, contentDescription = "Change it up", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
    }
}

/** Shows the audiobook speed, and opens the choices when tapped. Takes shuffle's place. */
@Composable
internal fun SpeedButton(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val speed by app.settings.bookSpeed.collectAsState()
    // A radio station's live: it only has the one speed.
    if (com.floe.app.api.Stations.isStation(app.player.state.collectAsState().value.current?.id)) { Spacer(modifier.size(48.dp)); return }
    var open by remember { mutableStateOf(false) }
    Box(
        modifier.size(48.dp).roundClickable { open = true }
            .semantics { contentDescription = "Playback speed ${speedText(speed)}" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            speedText(speed),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = if (speed != 1f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
    if (open) SpeedSheet(speed) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedSheet(current: Float, onDismiss: () -> Unit) {
    val app = LocalFloe.current
    val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Color(0xFF1F1F1F),
        contentColor = Color.White,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        dragHandle = {
            Box(
                Modifier.padding(top = 10.dp).size(width = 36.dp, height = 4.dp)
                    .background(Color(0xFF626262), androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
            )
        },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                "Playback speed",
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 14.dp),
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF3E3E3E)))
            Spacer(Modifier.height(4.dp))
            bookSpeeds.forEach { speed ->
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clickable {
                        app.player.setBookSpeed(app, speed)
                        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
                    }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val on = speed == current
                    Text(
                        speedText(speed) + if (speed == 1f) " (normal)" else "",
                        fontSize = 16.sp,
                        color = if (on) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    if (on) Icon(Icons.Rounded.Check, contentDescription = "Chosen", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
internal fun SleepDialog(current: SleepTimer?, onDismiss: () -> Unit) {
    val app = LocalFloe.current
    if (LocalFloeStyle.current.layout.listHeader == "find") {
        SleepSheet(current, onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sleep timer") },
        text = {
            Column {
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    ListItem(
                        headlineContent = { Text("In $m minutes") },
                        modifier = Modifier.clickable { app.player.sleepIn(m); onDismiss() },
                    )
                }
                val id = app.player.state.value.current?.id
                ListItem(
                    headlineContent = {
                        Text(
                            when {
                                com.floe.app.api.Podcasts.isEpisode(id) -> "At the end of this episode"
                                com.floe.app.api.Audiobooks.isBook(id) -> "At the end of this chapter"
                                else -> "At the end of this song"
                            },
                        )
                    },
                    modifier = Modifier.clickable { app.player.sleepAtEndOfSong(); onDismiss() },
                )
            }
        },
        confirmButton = {
            if (current != null) TextButton(onClick = { app.player.cancelSleep(); onDismiss() }) { Text("Turn off") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Encore's sleep timer, measured against Spotify's: a sheet in #1F1F1F with a 36dp handle, the
 * title centred in bold, a hairline under it, then a choice every 48dp, 16dp in. On, it ends with
 * Turn off timer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepSheet(current: SleepTimer?, onDismiss: () -> Unit) {
    val app = LocalFloe.current
    val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun pick(then: () -> Unit) {
        scope.launch { sheet.hide() }.invokeOnCompletion { then(); onDismiss() }
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Color(0xFF1F1F1F),
        contentColor = Color.White,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        dragHandle = {
            Box(
                Modifier.padding(top = 10.dp).size(width = 36.dp, height = 4.dp)
                    .background(Color(0xFF626262), androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
            )
        },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                "Sleep timer",
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 14.dp),
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF3E3E3E)))
            Spacer(Modifier.height(4.dp))
            val choices = listOf(
                "5 minutes" to { app.player.sleepIn(5) },
                "10 minutes" to { app.player.sleepIn(10) },
                "15 minutes" to { app.player.sleepIn(15) },
                "30 minutes" to { app.player.sleepIn(30) },
                "45 minutes" to { app.player.sleepIn(45) },
                "1 hour" to { app.player.sleepIn(60) },
                (app.player.state.value.current?.id.let { if (com.floe.app.api.Podcasts.isEpisode(it)) "End of episode" else if (com.floe.app.api.Audiobooks.isBook(it)) "End of chapter" else "End of track" }) to { app.player.sleepAtEndOfSong() },
            ) + listOfNotNull(if (current != null) "Turn off timer" to { app.player.cancelSleep() } else null)
            choices.forEach { (label, act) ->
                Box(
                    Modifier.fillMaxWidth().height(48.dp).clickable { pick(act) }.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Text(label, fontSize = 16.sp) }
            }
        }
    }
}

/** The player's like and more buttons: in tonal circles, or plain icons when the theme says so. */
@Composable
private fun LikeOrMoreButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    if (LocalFloeStyle.current.layout.playerButtons == "plain") {
        IconButton(onClick = onClick, content = content)
    } else {
        FilledTonalIconButton(onClick = onClick, content = content)
    }
}
