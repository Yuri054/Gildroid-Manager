package com.floe.app.ui.screens

import androidx.compose.ui.unit.isSpecified
import com.floe.app.ui.components.roundClickable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.floe.app.ui.components.LocalPlayerSheet
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.media3.common.Player
import com.floe.app.api.Artist
import com.floe.app.api.LyricLine
import com.floe.app.api.Lyrics
import com.floe.app.api.Song
import com.floe.app.api.StarKind
import com.floe.app.player.showOutputSwitcher
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.SongSheet
import com.floe.app.ui.components.plural
import com.floe.app.ui.components.rememberCoverColor
import com.floe.app.ui.components.rememberProgress
import com.floe.app.ui.components.starred
import kotlinx.coroutines.launch

/**
 * A player that fills the screen in the song's colour and scrolls on to the lyrics and the
 * artist; the covers of the songs either side slide in with a swipe, and the queue is a sheet.
 */
/**
 * The Spotify-style player. As on Spotify, pressing its buttons shows nothing: no ripple and no
 * box behind them (the play button has its own press, a little shrink and grey).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ScrollPlayer() {
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) {
        ScrollPlayerBody()
    }
}

@Composable
private fun ScrollPlayerBody() {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val state by app.player.state.collectAsState()
    val sleep by app.player.sleep.collectAsState()
    val song = state.current
    var menu by remember { mutableStateOf(false) }
    var sleepDialog by remember { mutableStateOf(false) }
    var queueOpen by remember { mutableStateOf(false) }
    var creditsOpen by remember { mutableStateOf(false) }
    // Each time the player opens it starts at the top, not where it was left.
    var lyricsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(song == null) { if (song == null) nav.back() }
    if (song == null) return

    BackHandler(lyricsOpen) { lyricsOpen = false }

    val stage by animateColorAsState(
        stageColour(rememberCoverColor(song.coverArt, shared = true)) ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        tween(700),
        label = "stage",
    )
    val floor = MaterialTheme.colorScheme.surface
    val lyrics = rememberLyrics(song)
    // A background video, as Spotify's Canvas: the song's own or its album's, while they're on.
    val canvasOn by app.settings.canvas.collectAsState()
    val canvasVersion by com.floe.app.data.Canvases.version.collectAsState()
    val canvas = remember(song.id, song.albumId, canvasOn, canvasVersion) {
        if (canvasOn) com.floe.app.data.Canvases.fileFor(context, song) else null
    }

    // Pulling down at the top drags the player down with the finger; far enough, or fast
    // enough, closes it, and pushing back up opens it again.
    val sheet = LocalPlayerSheet.current
    val scroll = remember { androidx.compose.foundation.ScrollState(0) }
    val pull = remember(scroll, sheet) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (sheet != null && sheet.pulledDown && available.y < 0f) {
                    val used = maxOf(available.y, -sheet.pulledPx)
                    sheet.dragBy(used)
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (sheet != null && available.y > 0f && source == NestedScrollSource.UserInput) {
                    sheet.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (sheet == null || !sheet.pulledDown) {
                    sheet?.settle(0f)
                    return Velocity.Zero
                }
                sheet.settle(available.y)
                return available
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // As Spotify's: the colour darkens down the screen but keeps its hue and richness,
            // rather than greying toward the page, and the foot keeps a hint of it.
            .background(
                if (canvas != null) androidx.compose.ui.graphics.SolidColor(canvasFloor(stage, floor))
                else Brush.verticalGradient(listOf(stage, shade(stage, 0.9f, 0.56f), lerp(floor, shade(stage, 0.6f, 0.25f), 0.6f))),
            ),
    ) {
        val screen = maxHeight
        val wide = maxWidth
        if (canvas != null) {
            // The video fills the first screen behind everything, the cover gone, and scrolls
            // away with it, darkened at the top for the bar and toward the foot for the controls.
            val screenPx = with(density) { screen.toPx() }
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxWidth().height(screen).graphicsLayer {
                    translationY = -scroll.value.toFloat()
                    alpha = (1f - scroll.value / screenPx).coerceIn(0f, 1f)
                },
            ) {
                androidx.compose.animation.Crossfade(canvas, animationSpec = tween(500), label = "canvas") { f ->
                    com.floe.app.ui.components.CanvasVideo(f, Modifier.fillMaxSize())
                }
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.4f),
                            0.16f to Color.Transparent,
                            0.5f to Color.Transparent,
                            0.82f to Color.Black.copy(alpha = 0.45f),
                            1f to canvasFloor(stage, floor),
                        ),
                    ),
                )
            }
        }
        Column(Modifier.fillMaxSize().nestedScroll(pull).verticalScroll(scroll)) {
            // Measured against Spotify's player: the cover as wide as the page less 24dp sides,
            // everything under it at set distances, and the lyrics card peeking in below. On a
            // short screen the cover gives way so the controls still fit.
            Column(Modifier.statusBarsPadding()) {
                // Spotify counts Liked songs as a playlist here.
                val from = playingFrom(state.source, song)?.let { if (it == ("Your library" to "Liked songs")) "Playlist" to it.second else it }
                TopRow(from?.first, from?.second, sleep?.let { sleepLabel(it) }, onClose = nav::back, onMore = { menu = true })
                Spacer(Modifier.height(15.dp))
                val side = minOf(wide - 48.dp, screen - 396.dp).coerceAtLeast(160.dp)
                CoverPager(Modifier.fillMaxWidth().height(side), hideCurrent = canvas != null)
                Column(Modifier.padding(horizontal = 24.dp)) {
                    TitleRow(song)
                    SeekBar()
                    state.error?.let { problem ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = app.player::retry) { Text("Try again") }
                        }
                    }
                    // The controls sit where Spotify's do: the outer two at the page's edges, the
                    // skips a little over halfway in, all centred on the play button.
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 17.dp), contentAlignment = Alignment.Center) {
                        val outer = maxWidth / 2 - 12.dp
                        val inner = outer * 0.526f
                        if (com.floe.app.api.Audiobooks.isSpoken(song?.id)) SpeedButton(Modifier.offset(x = -outer))
                        else if (com.floe.app.player.Dj.isDj(state.source)) DjButton(Modifier.offset(x = -outer))
                        else ShuffleButton(state.shuffle, Modifier.offset(x = -outer), smart = state.smart, onClick = app.player::cycleShuffle)
                        IconButton(onClick = app.player::previous, modifier = Modifier.offset(x = -inner)) {
                            Icon(com.floe.app.ui.components.FloeIcons.SkipBack, contentDescription = "Previous", modifier = Modifier.size(21.dp, 24.dp))
                        }
                        BigPlayButton(state.playing, state.buffering, app.player::toggle)
                        IconButton(onClick = app.player::next, modifier = Modifier.offset(x = inner)) {
                            Icon(com.floe.app.ui.components.FloeIcons.SkipAhead, contentDescription = "Next", modifier = Modifier.size(21.dp, 24.dp))
                        }
                        IconButton(onClick = { sleepDialog = true }, modifier = Modifier.offset(x = outer)) {
                            Icon(
                                com.floe.app.ui.components.FloeIcons.Timer,
                                contentDescription = if (sleep != null) "Sleep timer is on" else "Sleep timer",
                                tint = if (sleep != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(27.dp),
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        val output = com.floe.app.player.rememberOutputDevice()
                        // The device's icon hangs a little past the page's edge, as Spotify's does.
                        Row(
                            Modifier.weight(1f).offset(x = (-14).dp).roundClickable { app.showConnect() }.padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val phones = output.kind == com.floe.app.player.OutputDevice.Kind.HEADPHONES
                            Icon(
                                // On the phone's own speaker Spotify shows its Connect icon, in white;
                                // green, with the device's icon and name, only once it plays elsewhere.
                                if (output.isPhone) com.floe.app.ui.components.FloeIcons.Devices else outputIcon(output),
                                contentDescription = "Playing on ${output.name}. Choose where it plays",
                                tint = if (output.isPhone) androidx.compose.material3.LocalContentColor.current else MaterialTheme.colorScheme.primary,
                                // Spotify draws its headphones smaller here than in the mini
                                // player: 58 px across against 68 (2026-12-16 screenshots). The
                                // smaller box keeps its centre and the name where they were.
                                // Its Connect icon is centred 31 dp in and 0.7 dp higher than
                                // Floe's old 25 dp speakers.
                                modifier = when {
                                    phones -> Modifier.padding(start = 2.75.dp, end = 1.75.dp).offset(y = (-0.8).dp).size(20.5.dp)
                                    output.isPhone -> Modifier.padding(start = 1.dp).offset(y = (-0.67).dp).size(24.dp)
                                    else -> Modifier.size(25.dp)
                                },
                            )
                            if (!output.isPhone) {
                                Spacer(Modifier.width(5.dp))
                                Text(output.name, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        // Straight to the song's lyrics, beside the queue, where Spotify has its share button.
                        // An audiobook has neither: no lyrics, and its chapters are on its page.
                        if (!com.floe.app.api.Audiobooks.isSpoken(song?.id)) {
                            IconButton(onClick = { lyricsOpen = true }, modifier = Modifier.offset(x = 13.dp)) {
                                Icon(Icons.Outlined.Lyrics, contentDescription = "Lyrics", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { queueOpen = true }, modifier = Modifier.offset(x = 15.dp)) {
                                Icon(com.floe.app.ui.components.FloeIcons.QueueStack, contentDescription = "Queue", modifier = Modifier.size(19.dp))
                            }
                        } else com.floe.app.ui.components.ChaptersButton(song?.id, Modifier.offset(x = 15.dp))
                    }
                }
            }
            // As Spotify's: the card only shows once there are lyrics to show, opening out and
            // easing the cards below down; a song with none has no card, and they ease up into
            // its place. Moving on from a song whose card showed, it stays (loading) until the
            // next song's answer is in, so it doesn't close and reopen between two songs that
            // both have lyrics.
            var lyricsShown by remember { mutableStateOf(lyrics.loaded && lyrics.lines.isNotEmpty()) }
            LaunchedEffect(lyrics.loaded, lyrics.lines.isNotEmpty()) {
                if (lyrics.loaded) lyricsShown = lyrics.lines.isNotEmpty()
            }
            AnimatedVisibility(
                visible = lyricsShown,
                enter = fadeIn(tween(CARD_MS, delayMillis = CARD_MS / 3)) +
                    androidx.compose.animation.expandVertically(tween(CARD_MS, easing = FastOutSlowInEasing), expandFrom = Alignment.Top),
                exit = fadeOut(tween(CARD_MS / 2)) +
                    androidx.compose.animation.shrinkVertically(tween(CARD_MS, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top),
            ) {
                LyricsCard(lyrics, lift(stage), onOpen = { lyricsOpen = true })
            }
            song.artistId?.let { ArtistCard(it) }
            // Credits, after About the artist as on Spotify; it eases in once they're known.
            if (!com.floe.app.api.Audiobooks.isSpoken(song.id)) {
                val credits = com.floe.app.ui.components.rememberCredits(song)
                AnimatedVisibility(
                    visible = credits != null,
                    enter = fadeIn(tween(CARD_MS, delayMillis = CARD_MS / 3)) +
                        androidx.compose.animation.expandVertically(tween(CARD_MS, easing = FastOutSlowInEasing), expandFrom = Alignment.Top),
                ) {
                    credits?.let { com.floe.app.ui.components.CreditsCard(song, it, onShowAll = { creditsOpen = true }) }
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }

        AnimatedVisibility(
            lyricsOpen,
            enter = slideInVertically(tween(350, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(250)),
            exit = slideOutVertically(tween(300)) { it } + fadeOut(tween(250)),
        ) {
            FullLyrics(song, lyrics, lift(stage), onClose = { lyricsOpen = false })
        }
    }

    if (creditsOpen) com.floe.app.ui.components.CreditsSheet(song, onDismiss = { creditsOpen = false })
    if (queueOpen) QueueSheet(onDismiss = { queueOpen = false }, onTimer = { sleepDialog = true })
    if (menu) SongSheet(listOf(song), title = song.title, subtitle = song.artist, coverArt = song.coverArt, single = song, onDismiss = { menu = false })
    if (sleepDialog) SleepDialog(sleep, onDismiss = { sleepDialog = false })
}

/** How long the player's cards take to open, close and change size. */
private const val CARD_MS = 380

/** Under a background video, past its foot: the cover's colour, deep, as the plain player's foot. */
private fun canvasFloor(stage: Color, floor: Color): Color = lerp(floor, shade(stage, 0.6f, 0.25f), 0.6f)

/** The cover's colour as a backdrop: kept deep enough for white text on it. */
private fun stageColour(c: Color?): Color? {
    c ?: return null
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    // Measured against Spotify's player (Nightmare: saturation 0.49, brightness 0.45 at the top).
    hsv[1] = (hsv[1] * 1.2f).coerceAtMost(0.75f)
    hsv[2] = 0.44f + hsv[1] * 0.04f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** [c] with its saturation and brightness scaled, its hue kept. */
private fun shade(c: Color, saturation: Float, brightness: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[1] *= saturation
    hsv[2] *= brightness
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * A card's colour, as Spotify's lyrics card: the backdrop's hue much richer and a shade darker
 * (Nightmare: saturation 0.85, brightness 0.38). Grey backdrops stay grey.
 */
private fun lift(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[1] = (hsv[1] * 1.75f).coerceAtMost(0.88f)
    hsv[2] = (hsv[2] - 0.07f).coerceAtLeast(0.3f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** A song's lyrics as they load: [loaded] false while they're on their way. */
private class LyricsLoad(val loaded: Boolean, val lyrics: Lyrics?) {
    val lines get() = lyrics?.takeIf { !it.instrumental }?.lines?.filter { it.text.isNotBlank() }.orEmpty()
}

@Composable
private fun rememberLyrics(song: Song): LyricsLoad {
    val app = LocalFloe.current
    val online by app.settings.lyricsOnline.collectAsState()
    // Known already (looked up before, or ahead of time while the last song played): shown at
    // once, with no loading bars, and a song with none never shows the card at all.
    val known = remember(song.id, online) { app.lyrics.known(song) }
    val load by produceState(known?.let { LyricsLoad(true, it.lyrics) } ?: LyricsLoad(false, null), song.id, online) {
        if (known != null) { value = LyricsLoad(true, known.lyrics); return@produceState }
        value = LyricsLoad(false, null)
        value = LyricsLoad(true, runCatching { app.lyrics.of(song) }.getOrNull())
    }
    // The next song's lyrics are looked up while this one plays, so they're ready when it starts.
    val state by app.player.state.collectAsState()
    val next = state.order.ifEmpty { state.queue.indices.toList() }.let { order ->
        order.getOrNull(order.indexOf(state.index) + 1)?.let { state.queue.getOrNull(it) }
    }
    LaunchedEffect(next?.id, online) { next?.let { app.lyrics.prefetch(it) } }
    return load
}

/**
 * What the player says it's playing from. A search isn't a place to go back to, so a song
 * started from one shows its album instead.
 */
internal fun playingFrom(source: com.floe.app.player.PlaySource?, song: Song?): Pair<String, String>? = when {
    source == null -> null
    source.kind == "Search" && !song?.album.isNullOrEmpty() -> "Album" to song!!.album
    else -> source.kind to source.name
}

@Composable
private fun TopRow(kind: String?, name: String?, sleep: String?, onClose: () -> Unit, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(com.floe.app.ui.components.FloeIcons.ChevronDown, contentDescription = "Close the player") }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (kind != null) "Playing from $kind" else "Now playing",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                maxLines = 1,
            )
            if (name != null) {
                Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (sleep != null) Text(sleep, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
        IconButton(onClick = onMore) { com.floe.app.ui.components.MoreDots("More for this song") }
    }
}

/** The covers in the order the songs play: swipe to the next or the last one. */
@Composable
private fun CoverPager(modifier: Modifier, hideCurrent: Boolean = false) {
    val app = LocalFloe.current
    val state by app.player.state.collectAsState()
    val order = state.order.ifEmpty { state.queue.indices.toList() }
    val at = order.indexOf(state.index).coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = at) { order.size }
    val now by rememberUpdatedState(state)
    val nowOrder by rememberUpdatedState(order)

    // When the song changes some other way, the covers slide along to it.
    LaunchedEffect(at, order) {
        if (pager.currentPage != at && !pager.isScrollInProgress) {
            if (kotlin.math.abs(pager.currentPage - at) > 2) pager.scrollToPage(at) else pager.animateScrollToPage(at)
        }
    }
    // A swipe plays the song it lands on.
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    var swiped by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) { if (dragged) swiped = true }
    LaunchedEffect(pager.settledPage, swiped, pager.isScrollInProgress) {
        if (swiped && !pager.isScrollInProgress) {
            swiped = false
            nowOrder.getOrNull(pager.settledPage)?.let { if (it != now.index) app.player.skipTo(it, play = now.playing) }
        }
    }

    HorizontalPager(
        pager,
        modifier.fillMaxWidth(),
        pageSpacing = 32.dp,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp),
        beyondViewportPageCount = 1,
        key = { order.getOrNull(it) ?: it },
    ) { page ->
        val s = state.queue.getOrNull(order.getOrNull(page) ?: -1)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // Behind a background video the playing song's cover steps aside; the others still
            // show as they slide in, so a swipe still has something to land on.
            val hidden = hideCurrent && order.getOrNull(page) == state.index
            val coverAlpha by animateFloatAsState(if (hidden) 0f else 1f, tween(400), label = "cover")
            Cover(
                s?.coverArt, null,
                Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true).graphicsLayer { alpha = coverAlpha },
                shape = RoundedCornerShape(8.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TitleRow(song: Song) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().padding(top = 27.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            song,
            transitionSpec = { fadeIn(tween(300, delayMillis = 80)) togetherWith fadeOut(tween(150)) },
            contentKey = { it.id },
            modifier = Modifier.weight(1f),
            label = "title",
        ) { s ->
            Column {
                Text(
                    s.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .clickable(enabled = s.albumId != null) { s.albumId?.let(nav::album) }
                        .basicMarquee(initialDelayMillis = 1_500),
                )
                Text(
                    s.artist,
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = s.artistId != null) { s.artistId?.let(nav::artist) },
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        val isStarred = starred(song.id, song.starred)
        // As on Spotify: saved means liked or in one of your playlists; tapping a song saved only in
        // a playlist shows where, rather than liking it.
        val listed = com.floe.app.ui.components.inOwnPlaylist(song)
        var savedIn by remember { mutableStateOf(false) }
        if (savedIn) com.floe.app.ui.components.AddToPlaylistDialog(listOf(song), onDone = { savedIn = false })
        IconButton(onClick = { if (listed && !isStarred) savedIn = true else app.setStarred(song.id, StarKind.SONG, !isStarred, song) }, modifier = Modifier.offset(x = 8.dp)) {
            // A like pops in; taking it back just fades.
            com.floe.app.ui.components.PlusCheck(
                isStarred || listed,
                size = 29.dp,
                contentDescription = if (isStarred) "Unlike" else "Like",
                ring = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ShuffleButton(on: Boolean, modifier: Modifier = Modifier, smart: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier) {
        Box(contentAlignment = Alignment.Center) {
            com.floe.app.ui.components.FlowingShuffleIcon(
                on = on,
                onColor = MaterialTheme.colorScheme.primary,
                offColor = MaterialTheme.colorScheme.onSurface,
                contentDescription = if (smart) "Smart Shuffle is on" else if (on) "Shuffle is on" else "Shuffle is off",
                image = if (smart) com.floe.app.ui.components.FloeIcons.SmartShuffle else com.floe.app.ui.components.FloeIcons.Shuffle,
                // Spotify's arrows sit half a dp above the row's middle.
                modifier = Modifier.offset(y = (-0.5).dp).size(27.dp),
            )
            // The little dot under it when it's on, hanging below so the arrows stay level with play:
            // 3.5 dp, its middle 15 dp below theirs, as Spotify's.
            val dot by animateFloatAsState(if (on) 1f else 0f, label = "dot")
            Box(
                Modifier
                    .offset(y = 15.dp)
                    .size(3.5.dp)
                    .graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}

/** The white play button, which sinks and dims a little while it's pressed. */
@Composable
private fun BigPlayButton(playing: Boolean, buffering: Boolean, onClick: () -> Unit, size: Int = 64) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(stiffness = 800f), label = "press")
    val fill by animateColorAsState(if (pressed) Color(0xFFB3B3B3) else Color.White, tween(120), label = "fill")
    Box(
        Modifier
            .size(size.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(fill)
            .clickable(interactionSource = press, indication = null, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = if (playing) "Pause" else "Play"
            },
        contentAlignment = Alignment.Center,
    ) {
        if (buffering && !playing) {
            CircularProgressIndicator(Modifier.size((size * 0.45f).dp), color = Color.Black, strokeWidth = 3.dp)
        } else {
            Crossfade(playing, animationSpec = tween(150), label = "play") { p ->
                Icon(if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size((size * 0.55f).dp))
            }
        }
    }
}

/** Grey bars that breathe, where words are on their way. */
@Composable
private fun LoadingBars(count: Int, height: Int = 18) {
    val pulse = rememberInfiniteTransition(label = "loading")
    val a by pulse.animateFloat(0.12f, 0.28f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "bars")
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(count) { i ->
            Box(
                Modifier
                    .fillMaxWidth(listOf(0.7f, 0.85f, 0.55f, 0.75f, 0.6f)[i % 5])
                    .height(height.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = a)),
            )
        }
    }
}

@Composable
private fun LyricsCard(load: LyricsLoad, colour: Color, onOpen: () -> Unit) {
    val lines = load.lines
    val bg by animateColorAsState(colour, tween(700), label = "lyrics card")
    Column(
        Modifier
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .animateContentSize(tween(CARD_MS, easing = FastOutSlowInEasing))
            .clickable(enabled = lines.isNotEmpty(), onClick = onOpen)
            .padding(16.dp),
    ) {
        Text("Lyrics preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        when {
            !load.loaded -> LoadingBars(4)
            lines.isEmpty() -> Text(
                if (load.lyrics?.instrumental == true) "Instrumental" else "No lyrics for this song",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            else -> {
                if (load.lyrics?.synced == true) LiveLines(lines)
                else lines.take(4).forEach {
                    Text(it.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onOpen)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("Show lyrics", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.Black)
                }
            }
        }
    }
}

/**
 * Four lines that follow the song, like the lyrics page: the line before, the one being sung
 * in full white, and the two after, sliding up as each new line starts.
 */
@Composable
private fun LiveLines(lines: List<LyricLine>) {
    val app = LocalFloe.current
    val progress = rememberProgress(app.player, everyMs = 200)
    val current = lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= progress.positionMs }
    val first = (current - 1).coerceIn(0, (lines.size - 4).coerceAtLeast(0))
    AnimatedContent(
        first,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically(tween(350)) { h -> if (up) h / 4 else -h / 4 } + fadeIn(tween(350))) togetherWith
                (slideOutVertically(tween(350)) { h -> if (up) -h / 4 else h / 4 } + fadeOut(tween(200)))
        },
        label = "live lyrics",
    ) { start ->
        Column {
            // drop/take, not subList: while a song changes, the old lines slide out with their
            // place in the old song's lyrics, which the new song's may not reach.
            lines.drop(start).take(4).forEachIndexed { k, line ->
                val i = start + k
                val alpha by animateFloatAsState(if (i == current) 1f else if (i < current) 0.55f else 0.4f, tween(300), label = "line")
                // The line being sung grows a little, with more room around it, as on Spotify.
                val grow by animateFloatAsState(if (i == current) 1f else 0f, tween(320), label = "line-grow")
                val base = MaterialTheme.typography.titleMedium
                val scale = 1f + 0.16f * grow
                Text(
                    line.text,
                    style = base.copy(fontSize = if (base.fontSize.isSpecified) base.fontSize * scale else base.fontSize, lineHeight = if (base.lineHeight.isSpecified) base.lineHeight * scale else base.lineHeight),
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = alpha),
                    modifier = Modifier.padding(top = (8f * grow).dp, bottom = (6f + 8f * grow).dp),
                )
            }
        }
    }
}

@Composable
private fun ArtistCard(artistId: String) {
    val app = LocalFloe.current
    // The last artist stays until the next one is in, so the card changes over rather than
    // vanishing and coming back; it eases in the first time.
    // Its name, picture and bio are all looked up first and then change together, so the new
    // artist never shows under the last one's bio.
    var shown by remember { mutableStateOf<Pair<Artist, com.floe.app.data.Bio?>?>(null) }
    LaunchedEffect(artistId) {
        // Monochrome's artists aren't on the server; no server card to fetch (or break on).
        if (com.floe.app.api.Monochrome.isId(artistId)) return@LaunchedEffect
        val api = app.api ?: return@LaunchedEffect
        val a = runCatching { api.artist(artistId).artist }.getOrNull() ?: return@LaunchedEffect
        val info = runCatching { api.artistInfo(artistId, 0) }.getOrNull()
        val bio = runCatching { app.bios.of(a.name, info?.biography, info?.musicBrainzId) }.getOrNull()
        shown = a to bio
    }
    AnimatedVisibility(
        visible = shown != null,
        enter = fadeIn(tween(CARD_MS, delayMillis = CARD_MS / 3)) +
            androidx.compose.animation.expandVertically(tween(CARD_MS, easing = FastOutSlowInEasing), expandFrom = Alignment.Top),
    ) {
        shown?.let { (a, bio) -> ArtistCardBody(a, bio) }
    }
}

@Composable
private fun ArtistCardBody(a: Artist, bio: com.floe.app.data.Bio?) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val following = com.floe.app.ui.components.starred(a.id, a.starred)
    val scheme = MaterialTheme.colorScheme
    // Measured against Spotify's: 16dp in from the sides, a 220dp picture with "About the
    // artist" over its corner, then the name (21sp, with the badge), a grey line under it and
    // Follow beside them, and the start of the bio, three lines ending "… see more".
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceContainerHigh)
            // A bio arriving (or a shorter one replacing it) eases the card's height.
            .animateContentSize(tween(CARD_MS, easing = FastOutSlowInEasing))
            .clickable { nav.aboutArtist(a.id) },
    ) {
        Box(Modifier.fillMaxWidth().height(220.dp)) {
            Cover(a.coverArt, null, Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp))
            Box(Modifier.fillMaxWidth().height(80.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.4f), Color.Transparent))))
            Text(
                "About the artist",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            )
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 19.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.name, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(6.dp))
                        com.floe.app.ui.components.VerifiedBadge(size = 16.dp)
                    }
                    if (a.albumCount > 0) Text(
                        plural(a.albumCount, "album") + " on your server",
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier
                        .height(31.dp)
                        .clip(CircleShape)
                        .border(1.dp, scheme.onSurfaceVariant, CircleShape)
                        .clickable { app.setStarred(a.id, com.floe.app.api.StarKind.ARTIST, !following, artist = a) }
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (following) "Following" else "Follow", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
            bio?.let { b ->
                Spacer(Modifier.height(20.dp))
                SeeMoreText(b.text, scheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * [text] cut to three lines, the last ending "… see more" in bold white, as Spotify's bios are;
 * shorter text shows whole.
 */
@Composable
private fun SeeMoreText(text: String, colour: Color) {
    val flat = remember(text) { text.replace(Regex("""\s*\n+\s*"""), " ") }
    var cut by remember(flat) { mutableStateOf<Int?>(null) }
    val shown = cut?.let { end ->
        androidx.compose.ui.text.buildAnnotatedString {
            append(flat.take(end).trimEnd().trimEnd(',', '.', ';', ':') + "… ")
            withStyle(androidx.compose.ui.text.SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append("see more") }
        }
    } ?: androidx.compose.ui.text.AnnotatedString(flat)
    Text(
        shown,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        color = colour,
        maxLines = 3,
        overflow = TextOverflow.Clip,
        onTextLayout = { layout ->
            // Too long: end the third line early enough for "… see more" to fit after it.
            if (cut == null && layout.hasVisualOverflow) cut = (layout.getLineEnd(2, visibleEnd = true) - 13).coerceAtLeast(0)
            else if (cut != null && layout.hasVisualOverflow) cut = (cut!! - 4).coerceAtLeast(0)
        },
    )
}

/** The lyrics on their own, over the song's colour, with the seek bar and play under them. */
@Composable
private fun FullLyrics(song: Song, load: LyricsLoad, colour: Color, onClose: () -> Unit) {
    val app = LocalFloe.current
    val state by app.player.state.collectAsState()
    val bg by animateColorAsState(colour, tween(700), label = "lyrics")
    // Sharing: choose up to five lines, then share them on a picture.
    var picked by remember(song.id) { mutableStateOf<Set<Int>?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val translation = rememberTranslation(song, load.lyrics)
    var choosingLanguage by remember { mutableStateOf(false) }
    BackHandler(picked != null) { picked = null }
    Column(Modifier.fillMaxSize().background(bg).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close the lyrics") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(song.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (load.lines.isNotEmpty()) IconButton(onClick = { picked = if (picked == null) emptySet() else null }) {
                Icon(
                    if (picked == null) Icons.Outlined.Share else Icons.Rounded.Close,
                    contentDescription = if (picked == null) "Share lyrics" else "Stop choosing lines",
                )
            } else Spacer(Modifier.width(48.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
            val l = load.lyrics
            when {
                !load.loaded -> Box(Modifier.padding(top = 24.dp)) { LoadingBars(10, height = 24) }
                l == null || load.lines.isEmpty() -> Text(
                    if (l?.instrumental == true) "Instrumental" else "No lyrics for this song",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> SyncedLines(l, picked, onPick = { i ->
                    val now = picked.orEmpty()
                    picked = if (i in now) now - i else if (now.size < 5) now + i else now.also { app.say("Up to five lines") }
                }, translations = translation.lines)
            }
        }
        val chosen = picked
        if (chosen != null) Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (chosen.isEmpty()) "Tap the lines to share, up to five" else plural(chosen.size, "line") + " chosen",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(12.dp))
            androidx.compose.material3.Button(
                onClick = {
                    val words = load.lyrics?.lines.orEmpty()
                    com.floe.app.ui.components.ShareCard.share(app, context, song, chosen.sorted().mapNotNull { words.getOrNull(it)?.text?.takeIf { t -> t.isNotBlank() } })
                    picked = null
                },
                enabled = chosen.isNotEmpty(),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text("Share", fontWeight = FontWeight.Bold) }
        } else Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            // Translate, bottom left over the seek bar, as on Spotify, when the lyrics are in another language.
            if (translation.offered) TranslatePill(translation.target, onClick = { choosingLanguage = true }, modifier = Modifier.padding(bottom = 12.dp))
            SeekBar()
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                BigPlayButton(state.playing, state.buffering, app.player::toggle, size = 60)
            }
        }
    }
    if (choosingLanguage) TranslateSheet(onDismiss = { choosingLanguage = false })
}

/** The queue as a sheet over the player: what's on, then what plays next, in order. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(onDismiss: () -> Unit, onTimer: () -> Unit) {
    val app = LocalFloe.current
    val state by app.player.state.collectAsState()
    val sleep by app.player.sleep.collectAsState()
    val current = state.current
    val order = state.order.ifEmpty { state.queue.indices.toList() }
    val upcoming = order.drop(order.indexOf(state.index) + 1)
    val from = state.source?.name
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Column(Modifier.fillMaxHeight(0.94f)) {
            Text("Queue", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Text(
                if (from != null) "Playing $from" else plural(state.queue.size, "song"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (current != null) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(current.coverArt, 48.dp, shape = RoundedCornerShape(4.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(current.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(current.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BigPlayButton(state.playing, state.buffering, app.player::toggle, size = 32)
                }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.shuffle) {
                    Icon(com.floe.app.ui.components.FloeIcons.Shuffle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    (if (state.shuffle) "Shuffling from" else "Next from") + (from?.let { " $it" } ?: ""),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            // What autoplay added comes under its own heading, after the album or playlist.
            val firstAuto = upcoming.indexOfFirst { state.queue.getOrNull(it)?.id in state.autoplay }
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(upcoming, key = { _, i -> "${i}-${state.queue.getOrNull(i)?.id}" }) { n, i ->
                    val s = state.queue.getOrNull(i) ?: return@itemsIndexed
                    if (n == firstAuto) Text(
                        "Autoplay: similar music",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                    Box(Modifier.animateItem()) {
                        QueueRow(
                            s,
                            current = false,
                            played = false,
                            canUp = i > 0,
                            canDown = i < state.queue.lastIndex,
                            onClick = { app.player.skipTo(i) },
                            onUp = { app.player.move(i, i - 1) },
                            onDown = { app.player.move(i, i + 1) },
                            onNext = { app.player.move(i, if (i < state.index) state.index else state.index + 1) },
                            onRemove = { app.player.remove(i) },
                            smart = s.id in state.smartIds,
                            onKeep = if (app.player.canKeep()) ({ app.player.keepSmart(s) }) else null,
                        )
                    }
                }
                if (upcoming.isEmpty()) item {
                    Text(
                        "Nothing after this song",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetToggle(
                    if (state.smart) "Smart Shuffle" else "Shuffle",
                    if (state.smart) com.floe.app.ui.components.FloeIcons.SmartShuffle else com.floe.app.ui.components.FloeIcons.Shuffle,
                    state.shuffle,
                    app.player::cycleShuffle,
                )
                SheetToggle(
                    "Repeat",
                    if (state.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    state.repeat != Player.REPEAT_MODE_OFF,
                    app.player::cycleRepeat,
                )
                SheetToggle("Timer", com.floe.app.ui.components.FloeIcons.Timer, sleep != null, onTimer)
            }
        }
    }
}

@Composable
private fun RowScope.SheetToggle(label: String, icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, label = label)
    Column(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

/** The icon for where the music is coming out. */
internal fun outputIcon(output: com.floe.app.player.OutputDevice): ImageVector = when (output.kind) {
    com.floe.app.player.OutputDevice.Kind.PHONE -> Icons.Rounded.SpeakerGroup
    com.floe.app.player.OutputDevice.Kind.HEADPHONES -> com.floe.app.ui.components.FloeIcons.Headphones
    com.floe.app.player.OutputDevice.Kind.CAR -> Icons.Rounded.DirectionsCar
    com.floe.app.player.OutputDevice.Kind.SPEAKER -> Icons.Rounded.Speaker
}
