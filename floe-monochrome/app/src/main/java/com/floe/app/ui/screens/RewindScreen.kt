package com.floe.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.rotate as turn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.floe.app.FloeApp
import com.floe.app.R
import com.floe.app.api.Song
import com.floe.app.data.Period
import com.floe.app.data.Play
import com.floe.app.data.Ranked
import com.floe.app.data.RewindFacts
import com.floe.app.data.Rewinds
import com.floe.app.data.Stats
import com.floe.app.data.StatsResult
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.contentOn
import com.floe.app.ui.components.coverTint
import com.floe.app.ui.components.plural
import com.floe.app.ui.theme.TitleFont
import com.floe.app.ui.theme.TitleWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Floe Rewind, told the way a year-in-music story is: full-screen pages down one river of light
// ([River]), a chapter at a time (minutes, listening age, genres, sound status, top songs, top
// album, a pack of artist cards, a time machine), ending on a card to share. One song plays from
// the start until your top song is revealed, and that one from there to the end.

/** A chapter's look on top of its water: the colour its headlines take, and its shapes' colours. */
private class Look(val accent: Color, val colors: List<Color>)

private val Cyan = Color(0xFF86E6F2)
private val Red = Color(0xFFEF4F5E)
private val Violet = Color(0xFF8E6CF3)
private val Lime = Color(0xFFD7F25B)
private val Lilac = Color(0xFFDCD0FF)
private val Coral = Color(0xFFFFCDBD)

private val LIME = Look(Lime, listOf(Color(0xFFE04CB0), Color(0xFF8E3CF0), Color(0xFFFF8C6E)))
private val CORAL = Look(Coral, listOf(Red, Color(0xFFF2A65A), Cyan))
private val LILAC = Look(Lilac, listOf(Violet, Color(0xFFE04CB0), Cyan))

/** The look that goes with each of [River.WATERS]. */
private val LOOKS = listOf(LIME, LILAC, CORAL, LIME, CORAL, LIME, LILAC, LILAC, CORAL, CORAL, LILAC)

/**
 * One page: what it shows, and the [water] behind it (one of [River.WATERS]). A page that [waits]
 * (a guess, the card pack) doesn't move on until it's answered; one that [shares] offers
 * "Share this story". Pages of one [chapter] share the bar along the bottom.
 */
private class Page(
    val key: String,
    val chapter: Int,
    val waits: Boolean = false,
    val shares: Boolean = false,
    val ms: Int = 6500,
    /** Draws to the edges itself, under the buttons, instead of in the padded middle. */
    val bleed: Boolean = false,
    val water: Int = chapter,
    val content: @Composable () -> Unit,
)

/** Whether the page is on screen or on its way there, so its parts animate in (and again on coming back). */
private val LocalActive = compositionLocalOf { false }

/** Tells the pager that a page that waits has been answered. */
private val LocalAnswered = compositionLocalOf<() -> Unit> { {} }

/** The page's look, for the words and shapes on it. */
private val LocalLook = compositionLocalOf { LIME }

/** Stops the song under the pages, when something else is played from them. */
private val LocalQuiet = compositionLocalOf<() -> Unit> { {} }

/** Floe Rewind: a month or a year of listening, a page at a time. */
@Composable
fun RewindScreen(key: String) {
    val nav = LocalNav.current
    val plays = rememberPlays()
    val period = remember(key) { Period.parse(key) }
    Box(Modifier.fillMaxSize().background(Color(0xFF121212))) {
        val worked = if (period != null && plays != null) rememberWorked(plays, period) {
            val stats = Stats.of(plays, period)
            stats to (if (stats.isEmpty) null else Rewinds.facts(plays, period, stats))
        } else null
        val stats = worked?.first
        val facts = worked?.second
        val ready = period != null && plays != null && stats != null && !stats.isEmpty && facts != null
        when {
            period == null -> Empty("No such Rewind", "")
            plays == null || stats == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Lime)
            stats.isEmpty || facts == null -> Empty("Nothing to look back on", "Nothing was played in ${period.label}.")
            else -> Pages(period, stats, facts, plays)
        }
        if (!ready) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Close Rewind", Modifier.statusBarsPadding().padding(8.dp)) { nav.back() }
    }
}

@Composable
private fun Pages(period: Period, s: StatsResult, f: RewindFacts, plays: List<Play>) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Listening ages need the albums' years, which the server knows: asked once, for a few seconds at most.
    val ages by produceState<Ages?>(null, period.key) { value = ages(app, plays, period) }
    val found = ages
    if (found == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Lime) }
        return
    }
    val pages = remember(s, f, found) { pagesFor(period, s, f, plays, found) }
    val pager = rememberPagerState { pages.size }
    val answered = remember { mutableStateMapOf<String, Boolean>() }
    val layers = remember { mutableMapOf<Int, GraphicsLayer>() }
    var held by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var sound by remember { mutableStateOf(true) }
    var picking by remember { mutableStateOf(false) }
    // Before Android 10, saving to Pictures needs a permission, asked for on the first save.
    var pendingSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val askStorage = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) pendingSave?.invoke() else app.say("Floe needs storage access to save the picture")
        pendingSave = null
    }

    fun go(step: Int) {
        val to = (pager.currentPage + step).coerceIn(0, pages.lastIndex)
        if (to != pager.currentPage) scope.launch { pager.animateScrollToPage(to, animationSpec = tween(750, easing = FastOutSlowInEasing)) }
    }
    fun nextChapter() {
        val here = pages[pager.currentPage].chapter
        val to = pages.indexOfFirst { it.chapter > here }.takeIf { it >= 0 } ?: pages.lastIndex
        scope.launch { pager.animateScrollToPage(to, animationSpec = tween(1000, easing = FastOutSlowInEasing)) }
    }

    // Each page fills its part of the bar and then turns; holding a finger down pauses it.
    LaunchedEffect(pager.currentPage) {
        progress = 0f
        var last = 0L
        while (progress < 1f) {
            val now = withFrameMillis { it }
            val step = if (last == 0L) 0L else now - last
            last = now
            val page = pages[pager.currentPage]
            val waiting = page.waits && answered[page.key] != true
            if (!held && !pager.isScrollInProgress && !waiting) {
                // Once a page that waited is answered, it goes on soon after.
                val length = if (page.waits) 2600f else page.ms.toFloat()
                progress = (progress + step / length).coerceAtMost(1f)
            }
        }
        // Turned from outside this effect: it starts again as soon as the next page counts as
        // current (halfway through the turn), which would cancel the turn and leave the pages
        // stopped between two.
        val next = pager.currentPage + 1
        // Slowly, so it drifts down the river.
        if (next <= pages.lastIndex) scope.launch { pager.animateScrollToPage(next, animationSpec = tween(1300, easing = FastOutSlowInEasing)) }
    }
    // Never left between two pages: once nothing's moving them, settle on the nearer.
    LaunchedEffect(pager.isScrollInProgress) {
        if (!pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f) {
            scope.launch { pager.animateScrollToPage(pager.currentPage) }
        }
    }

    // The song under the pages, from your server: one until your top song is revealed, then that
    // one, going round again if it ends. Turning the sound off and on picks up where it was.
    val songs = remember(s, plays) { soundtrack(period, s, plays) }
    val reveal = remember(pages) { pages.indexOfFirst { it.key == "song-top" }.takeIf { it >= 0 } ?: pages.size }
    var failed by remember { mutableStateOf(emptySet<String>()) }
    var loaded by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Play?>(null) }
    val preview = remember {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            addListener(object : androidx.media3.common.Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    // One that won't play gives way to the next.
                    currentMediaItem?.mediaId?.let { failed = failed + it }
                }
            })
        }
    }
    DisposableEffect(Unit) {
        val was = app.player.state.value.playing
        if (was) app.player.toggle()
        onDispose {
            preview.release()
            if (was && !app.player.state.value.playing) app.player.toggle()
        }
    }
    val wanted = songs[if (pager.currentPage >= reveal) 1 else 0].firstOrNull { it.songId !in failed }
    LaunchedEffect(wanted?.songId, sound) {
        suspend fun fade(to: Float, ms: Long) {
            val from = preview.volume
            for (k in 1..20) { preview.volume = from + (to - from) * k / 20f; delay(ms / 20) }
        }
        if (wanted == null || !sound) {
            playing = null
            if (preview.isPlaying) fade(0f, 400)
            preview.pause()
            return@LaunchedEffect
        }
        if (loaded == wanted.songId) {
            preview.play()
            playing = wanted
            fade(1f, 400)
            return@LaunchedEffect
        }
        // Not for a peek at the next page and back.
        if (preview.isPlaying) { delay(400); fade(0f, 700) }
        preview.pause()
        val server = app.settings.server.value ?: return@LaunchedEffect
        // From a little way in, but with three minutes left where there are, so it needn't go round.
        val length: Long = wanted.durationSec * 1000L
        val start: Long = if (length > 60_000) minOf(length * 3 / 10, (length - 180_000).coerceAtLeast(0)) else 0L
        // A Monochrome listen plays from Monochrome; the server has never heard of it.
        val url = if (com.floe.app.api.Monochrome.isTrack(wanted.songId)) {
            com.floe.app.api.Monochrome.resolveStream(wanted.songId, 192) ?: run { failed = failed + wanted.songId; return@LaunchedEffect }
        } else server.streamUrl(wanted.songId, 128) + if (start > 0) "&timeOffset=${start / 1000}" else ""
        loaded = wanted.songId
        preview.setMediaItem(androidx.media3.common.MediaItem.Builder().setUri(url).setMediaId(wanted.songId).build())
        preview.volume = 0f
        preview.prepare()
        preview.play()
        playing = wanted
        withTimeoutOrNull(10_000) { while (!preview.isPlaying) delay(50) }
        fade(1f, 900)
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    held = true
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    held = false
                }
            },
    ) {
        // The river behind the pages. Every page's stretch is drawn once, the nearest first, so it's
        // there when the page comes; the one on screen then moves, from how it was left. None does
        // while the pages turn, when the turning is movement enough.
        val wide = constraints.maxWidth
        val high = constraints.maxHeight
        val place = cardPlace(wide.toFloat(), high.toFloat())
        val river = remember(pages, wide, high, place.top, place.u) { River(IntArray(pages.size) { pages[it].water }, wide, high, place) }
        val stretches = remember(river) { mutableStateMapOf<Int, Bitmap>() }
        LaunchedEffect(river) {
            val clocks = FloatArray(pages.size)
            launch {
                pages.indices.sortedBy { kotlin.math.abs(it - pager.currentPage) }.forEach { p ->
                    if (p !in stretches) {
                        val drawn = withContext(Dispatchers.Default) { river.frame(p, 0f) }
                        if (p !in stretches) stretches[p] = drawn
                    }
                }
            }
            var last = withFrameMillis { it }
            while (true) {
                delay(40)
                val now = withFrameMillis { it }
                val step = (now - last).coerceAtMost(100)
                last = now
                if (pager.isScrollInProgress) continue
                // Round about every 20 seconds.
                val p = pager.settledPage
                clocks[p] += step / 1000f * (2f * PI.toFloat() / 20f)
                stretches[p] = withContext(Dispatchers.Default) { river.frame(p, clocks[p]) }
            }
        }
        VerticalPager(pager, Modifier.fillMaxSize(), key = { pages[it].key }) { i ->
            val page = pages[i]
            val layer = rememberGraphicsLayer()
            SideEffect { layers[i] = layer }
            CompositionLocalProvider(
                LocalActive provides (pager.settledPage == i || pager.targetPage == i),
                LocalAnswered provides { answered[page.key] = true },
                LocalLook provides LOOKS[page.water],
                LocalQuiet provides { sound = false },
            ) {
                // What's shared: the background and the page, without the buttons over them.
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                        .river(river.rows) { stretches[i] }
                        .pointerInput(Unit) {
                            detectTapGestures(onLongPress = {}) { at -> if (at.x < size.width * 0.3f) go(-1) else go(1) }
                        },
                ) {
                    if (page.bleed) page.content()
                    else Box(
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(start = 28.dp, end = 28.dp, top = 64.dp, bottom = 118.dp),
                        contentAlignment = Alignment.Center,
                    ) { page.content() }
                }
            }
        }

        // Darker along the top and the foot, so the buttons stay clear. It stays put as the pages
        // turn: on the pages themselves it would draw a line between them.
        Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(200.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f)))))

        // Along the top: back, the song that's playing (or Floe's mark), and the sound.
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Close Rewind") { nav.back() }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val now = playing
                if (sound && now != null) SongPill(now)
                else Icon(painterResource(R.drawable.ic_floe_mark), contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
            RoundButton(
                if (sound) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                if (sound) "Turn the sound off" else "Turn the sound on",
            ) { sound = !sound }
        }

        // Along the bottom: the chapter's bar, the way on, and sharing.
        val current = pages[pager.currentPage]
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 14.dp)) {
            val inChapter = pages.indices.filter { pages[it].chapter == current.chapter }
            if (inChapter.size > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                inChapter.forEach { i ->
                    val fill = when {
                        i < pager.currentPage -> 1f
                        i == pager.currentPage -> progress
                        else -> 0f
                    }
                    Box(Modifier.weight(1f).height(2.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                        Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(Color.White))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                if (pager.currentPage < pages.lastIndex) Column(Modifier.align(Alignment.BottomStart), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Next", fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).clickable { nextChapter() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Next chapter", tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
                if (current.shares) {
                    val name = "floe-rewind-${period.key}-${current.key}.png"
                    WhitePill("Share this story", Modifier.align(Alignment.BottomCenter)) {
                        val layer = layers[pager.currentPage] ?: return@WhitePill
                        scope.launch {
                            runCatching { shareImage(context, layer.toImageBitmap().asAndroidBitmap(), name) }
                                .onFailure { app.say("Couldn't make the picture.") }
                        }
                    }
                    Column(Modifier.align(Alignment.BottomEnd), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (current.key == "summary") "Cards" else "Save", fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).clickable {
                                // The last page offers the cards to choose from; the others save as they are.
                                if (current.key == "summary") { picking = true; return@clickable }
                                val layer = layers[pager.currentPage] ?: return@clickable
                                val save = {
                                    scope.launch {
                                        runCatching { saveImage(context, layer.toImageBitmap().asAndroidBitmap(), name) }
                                            .onSuccess { app.say("Saved to Pictures/Floe") }
                                            .onFailure { app.say("Couldn't save the picture.") }
                                    }
                                    Unit
                                }
                                if (needsStoragePermission(context)) { pendingSave = save; askStorage.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) }
                                else save()
                            },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Download, contentDescription = "Save the picture", tint = Color.White, modifier = Modifier.size(20.dp)) }
                    }
                }
            }
        }
    }
    if (picking) CardPicker(CardData(period, s, f, found.age)) { picking = false }
}

// ---- The pages ----

private fun Play.asSong() = Song(songId, title, artist, artistId, album, albumId, coverArt, durationSec, genre = genre, tagGenre = tagGenre)

private fun yearOf(at: Long, zone: ZoneId = ZoneId.systemDefault()) = Instant.ofEpochMilli(at).atZone(zone).year

private fun monthName(at: Long): String =
    Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).month.getDisplayName(TextStyle.FULL, Locale.getDefault())

/** A top artist's card: the front's numbers, and the back's. */
private class Card(
    val rank: Int,
    val name: String,
    val cover: String?,
    val plays: Int,
    val minutes: Int,
    val share: Int,
    val first: Long?,
    val songs: Int,
    val days: Int,
    val topSong: Play?,
)

/** Your first year in the play log, and the ones after it, before this one. */
private class Year(val year: Int, val artist: String, val cover: String?, val minutesNow: Int)

/**
 * What plays: a song for the way to your top song, then your top song from there on. Each is the
 * first of a few that plays, in case one has gone from the server. The first isn't one of the
 * countdown's, where there are others, so its name along the top gives nothing away.
 */
private fun soundtrack(period: Period, s: StatsResult, plays: List<Play>): List<List<Play>> {
    val last = plays.filter { it.startedAt >= period.start && it.startedAt < period.end }.associateBy { it.songId }
    val tops = s.topSongs.mapNotNull { last[it.key] }
    return listOf(tops.drop(3).take(5) + tops.take(3).reversed(), tops.take(5))
}

private fun pagesFor(period: Period, s: StatsResult, f: RewindFacts, plays: List<Play>, ages: Ages): List<Page> = buildList {
    val year = period.kind == Period.Kind.YEAR
    val span = if (year) "year" else "month"
    val zone = ZoneId.systemDefault()
    val inside = plays.filter { it.startedAt >= period.start && it.startedAt < period.end }
    val tops = s.topSongs
    val genreCount = inside.mapNotNull { it.genre?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }.distinct().size

    // 0: minutes
    add(Page("intro", 0) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Head("You listened a lot this $span", Modifier.reveal(0))
            Spacer(Modifier.height(10.dp))
            Sub("We kept a tally.", Modifier.reveal(1))
        }
    })
    add(Page("minutes", 0, shares = true) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Nice", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.reveal(0))
            Spacer(Modifier.height(8.dp))
            Huge("%,d".format(countUp(s.minutes)), Cyan, Modifier.pop(1))
            Head("minutes listened", Modifier.reveal(2))
            Spacer(Modifier.height(18.dp))
            val days = s.minutes / (60 * 24)
            val more = f.previousMinutes?.let { before ->
                val change = ((s.minutes - before) * 100f / before.coerceAtLeast(1)).roundToInt()
                when {
                    change > 0 -> " $change% more than last $span."
                    change < 0 -> " ${-change}% less than last $span."
                    else -> ""
                }
            }.orEmpty()
            Sub(
                (if (days >= 1) "That's ${plural(days, "whole day")} of music." else "${plural(s.plays, "play")} of ${plural(s.songCount, "song")}.") + more,
                Modifier.reveal(3),
            )
        }
    })

    // 1: listening age
    ages.age?.let { age ->
        add(Page("age-intro", 1) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Head("New $span, new listening age?", Modifier.reveal(0))
                Spacer(Modifier.height(10.dp))
                Sub("Let's find out.", Modifier.reveal(1))
            }
        })
        ages.previousAge?.let { before ->
            add(Page("age-guess", 1, waits = true) { AgeGuess(before, age, span) })
        }
        add(Page("age", 1, shares = true) {
            val before = ages.previousAge
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Head(
                    when {
                        before == null -> "Your listening age is"
                        age - before <= -10 -> "You took decades off"
                        age - before < -1 -> "You took a few years off"
                        age - before <= 1 -> "Same as ever"
                        age - before < 10 -> "You grew up a little"
                        else -> "You aged like a fine record"
                    },
                    Modifier.reveal(0),
                )
                Huge("${countUp(age)}", Lilac, Modifier.pop(1))
                Sub(
                    if (before != null && ages.previousEra != null && ages.previousEra != ages.era) "Your listening moved from the ${ages.previousEra} to the ${ages.era}."
                    else "Your listening leaned on music from the ${ages.era}.",
                    Modifier.reveal(2),
                )
            }
        })
    }

    // 2: genres
    if (s.topGenres.isNotEmpty()) {
        if (genreCount >= 3) add(Page("genre-count", 2) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Head("You jumped between $genreCount genres", Modifier.reveal(0))
                Spacer(Modifier.height(10.dp))
                Sub(
                    when {
                        genreCount >= 20 -> "Your calves must be sore."
                        genreCount >= 8 -> "Quite the range."
                        else -> "A few favourite corners."
                    },
                    Modifier.reveal(1),
                )
            }
        })
        add(Page("genres", 2, shares = true, ms = 8000) { Genres(s.topGenres.take(5), inside, period) })
    }

    // 3: sound status
    val (status, about) = statusOf(f, s, genreCount)
    add(Page("status-intro", 3) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Cube(Modifier.size(170.dp).pop(0))
            Spacer(Modifier.height(28.dp))
            Head("You and your music had chemistry", Modifier.reveal(1))
            Spacer(Modifier.height(10.dp))
            Sub("So, what's your sound status?", Modifier.reveal(2))
        }
    })
    add(Page("status", 3, shares = true) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Your sound status", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Lime, modifier = Modifier.reveal(0))
            Head(status, Modifier.reveal(1), color = Color(0xFFF4F0FF), size = 36.sp)
            Spacer(Modifier.height(20.dp))
            Cube(Modifier.size(190.dp).pop(2))
            Spacer(Modifier.height(20.dp))
            Sub(about, Modifier.reveal(3))
        }
    })

    // 4: top songs, counted down
    if (tops.isNotEmpty()) {
        add(Page("songs-intro", 4) {
            Box(contentAlignment = Alignment.Center) {
                Mosaic(tops.take(16).map { it.coverArt }, Modifier.fillMaxWidth())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Head("${s.songCount} songs kept you company", Modifier.reveal(0))
                    Spacer(Modifier.height(10.dp))
                    Sub("But one rose above them all. Cue the countdown.", Modifier.reveal(1))
                }
            }
        })
        for (k in (minOf(3, tops.size) - 1) downTo 1) {
            val r = tops[k]
            add(Page("song-$k", 4) { Countdown("#${k + 1}", r, songLine(r, inside, year, top = false)) })
        }
        add(Page("song-top", 4, water = 9, shares = true) { Countdown("Your top song", tops[0], songLine(tops[0], inside, year, top = true)) })
        if (tops.size >= 3) add(Page("songs", 4, water = 9, shares = true) { TopSongs(tops.take(5)) })
        add(Page("playlist", 4, water = 9) { PlaylistCard(period, s, plays) })
    }

    // 5: top album
    s.topAlbums.firstOrNull()?.takeIf { it.plays >= 2 }?.let { a ->
        add(Page("album-intro", 5) {
            Head("Speaking of albums, here's the one you played most", Modifier.reveal(0))
        })
        add(Page("album", 5, shares = true) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Cover(a.coverArt, null, Modifier.fillMaxWidth(0.78f).widthIn(max = 300.dp).aspectRatio(1f).pop(0), shape = RoundedCornerShape(4.dp))
                Spacer(Modifier.height(22.dp))
                Text("Your top album", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Lime, modifier = Modifier.reveal(1))
                Head(a.title, Modifier.reveal(2), size = 34.sp)
                Text(a.subtitle, fontSize = 15.sp, color = Lime.copy(alpha = 0.85f), modifier = Modifier.reveal(2))
                Spacer(Modifier.height(12.dp))
                Sub("${plural(a.plays, "total play")}. You spent ${hours(a.minutes)} with it.", Modifier.reveal(3))
            }
        })
    }

    // 6: top artists, as a pack of cards
    val cards = s.topArtists.take(5).mapIndexed { i, r ->
        val ps = inside.filter { it.artist.lowercase() == r.key }
        Card(
            rank = i + 1, name = r.title, cover = r.coverArt, plays = r.plays, minutes = r.minutes,
            share = if (s.minutes > 0) (r.minutes * 100f / s.minutes).roundToInt() else 0,
            first = ps.minOfOrNull { it.startedAt },
            songs = ps.map { it.songId }.distinct().size,
            days = ps.map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }.distinct().size,
            topSong = ps.groupBy { it.songId }.maxByOrNull { it.value.size }?.value?.last(),
        )
    }
    if (cards.isNotEmpty()) {
        add(Page("artists-intro", 6) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Head("You listened to ${s.artistCount} artists", Modifier.reveal(0))
                Spacer(Modifier.height(10.dp))
                Sub(if (cards.size >= 5) "Your top five are sealed inside." else "Your favourites are sealed inside.", Modifier.reveal(1))
            }
        })
        add(Page("pack", 6, waits = true) { Pack(cards.size, period.label) })
        cards.drop(1).reversed().forEach { c ->
            add(Page("artist-${c.rank}", 6, ms = 7500) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("#${c.rank}", fontSize = 26.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = Lilac, modifier = Modifier.reveal(0))
                    Spacer(Modifier.height(14.dp))
                    ArtistCard(c, period.label, Modifier.fillMaxWidth(0.8f).widthIn(max = 320.dp).pop(1))
                    Spacer(Modifier.height(18.dp))
                    Sub("Tap the card to flip it", Modifier.reveal(2), size = 13.sp)
                }
            })
        }
        val top = cards[0]
        add(Page("artist-top", 6, water = 10, shares = true, ms = 8000) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Head("Your top artist", Modifier.reveal(0), color = Lilac)
                Spacer(Modifier.height(6.dp))
                Sub("You spent ${hours(top.minutes)} with them, ${top.share}% of all your listening.", Modifier.reveal(1), size = 14.sp)
                Spacer(Modifier.height(16.dp))
                Box(contentAlignment = Alignment.Center) {
                    ArtistCard(top, period.label, Modifier.fillMaxWidth(0.78f).widthIn(max = 310.dp).pop(2))
                    Sparkles(Modifier.matchParentSize())
                }
            }
        })
        if (cards.size >= 3) add(Page("artists", 6, water = 10, shares = true) { GroupCard(cards) })
    }

    // 7: a time machine, to your first year (Rewinds of a year only)
    if (year) {
        val thisYear = yearOf(period.start, zone)
        val earlier = plays.filter { it.counted && it.startedAt < period.start }.groupBy { yearOf(it.startedAt, zone) }
        val years = earlier.keys.filter { it < thisYear }.sorted().mapNotNull { y ->
            val ps = earlier[y].orEmpty()
            val (artist, mine) = ps.groupBy { it.artist.lowercase() }.maxByOrNull { it.value.size } ?: return@mapNotNull null
            val now = inside.filter { it.artist.lowercase() == artist }
            Year(
                year = y,
                artist = mine.last().artist,
                cover = mine.groupBy { it.coverArt }.maxByOrNull { it.value.size }?.key,
                minutesNow = (now.sumOf { it.listenedMs } / 60_000).toInt(),
            )
        }
        if (years.isNotEmpty()) {
            add(Page("time-intro", 7) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Head("Oh, and one more thing", Modifier.reveal(0))
                    Spacer(Modifier.height(10.dp))
                    Sub("We built you a time machine. See you in ${years.first().year}.", Modifier.reveal(1))
                }
            })
            add(Page("first-year", 7, shares = true, ms = 9000) { FirstYear(years) })
        }
    }

    // 8: the end
    add(Page("outro", 8) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Head("Whew, what a $span", Modifier.reveal(0))
            Spacer(Modifier.height(10.dp))
            Sub("Now go bask in your glory.", Modifier.reveal(1))
        }
    })
    add(Page("summary", 8, shares = true, ms = 15000, bleed = true) { Summary(period, s) })
}

/** A name for how you listened, and a line about it. */
private fun statusOf(f: RewindFacts, s: StatsResult, genres: Int): Pair<String, String> {
    val skips = (f.skipRate * 100).roundToInt()
    val (name, line) = when {
        skips >= 35 -> "It's Complicated" to "You skipped $skips% of what came on, and kept coming back for more."
        f.variety >= 0.6f -> "Always Curious" to "Rarely the same song twice: ${plural(s.songCount, "different song")}, and on to the next."
        f.variety <= 0.3f -> "Ride or Die" to "When you love a song, you stay with it. Again. And again."
        else -> "Easy Rotation" to "Half old favourites, half something new, and happy that way."
    }
    val moods = if (genres >= 3) " You moved between $genres genres," else " Mostly"
    val h = s.peakHour % 12
    val clock = "${if (h == 0) 12 else h} ${if (s.peakHour < 12) "am" else "pm"}"
    return name to "$line$moods most of it around $clock."
}

/** When a song was played most: the month (or, in a month's Rewind, the day). */
private fun songLine(r: Ranked, inside: List<Play>, year: Boolean, top: Boolean): String {
    val ps = inside.filter { it.songId == r.key && it.counted }.ifEmpty { inside.filter { it.songId == r.key } }
    val first = ps.minOfOrNull { it.startedAt } ?: return ""
    val zone = ZoneId.systemDefault()
    return if (top) {
        if (year) "You first played this in ${monthName(first)} and went on to listen ${plural(r.plays, "time")}."
        else "You first played this on ${dayLabel(Instant.ofEpochMilli(first).atZone(zone).toLocalDate())} and went on to listen ${plural(r.plays, "time")}."
    } else if (year) {
        val month = ps.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).month }.maxByOrNull { it.value.size }?.value?.first()?.startedAt ?: first
        "You played this most in ${monthName(month)}. Right time, right song."
    } else {
        val day = ps.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).dayOfWeek }.maxByOrNull { it.value.size }?.key
        if (day != null) "You played this most on ${day.getDisplayName(TextStyle.FULL, Locale.getDefault())}s." else ""
    }
}

// ---- Listening age ----

/** How old your listening is: the age you'd be if the music you played most came out in your late teens. */
private class Ages(val age: Int?, val era: String?, val previousAge: Int?, val previousEra: String?)

private fun previousOf(period: Period): Period? {
    val date = Instant.ofEpochMilli(period.start).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (period.kind) {
        Period.Kind.YEAR -> Period.year(date.year - 1)
        Period.Kind.MONTH -> Period.month(YearMonth.from(date).minusMonths(1))
        else -> null
    }
}

private fun eraOf(year: Int): String {
    val decade = year / 10 * 10
    val part = when (year % 10) { in 0..3 -> "early"; in 4..6 -> "mid"; else -> "late" }
    return "$part ${if (decade < 2000) "${decade % 100}s" else "${decade}s"}"
}

private suspend fun ages(app: FloeApp, plays: List<Play>, period: Period): Ages {
    val none = Ages(null, null, null, null)
    val api = app.api ?: return none
    val previous = previousOf(period)
    fun inside(p: Period) = plays.filter { it.startedAt >= p.start && it.startedAt < p.end }
    // The albums you spent most time with, by how long.
    fun weights(ps: List<Play>) = ps.filter { it.albumId != null }.groupBy { it.albumId!! }
        .mapValues { (_, v) -> v.sumOf { it.listenedMs } }.entries.sortedByDescending { it.value }.take(30)
    val now = weights(inside(period))
    val before = previous?.let { p -> inside(p).takeIf { ps -> ps.sumOf { it.listenedMs } >= 30 * 60_000L }?.let(::weights) }.orEmpty()
    val years = java.util.concurrent.ConcurrentHashMap<String, Int>()
    withTimeoutOrNull(6000) {
        coroutineScope {
            (now + before).map { it.key }.distinct().chunked(6).forEach { chunk ->
                chunk.map { id ->
                    async {
                        val y = runCatching { api.album(id).album.year }.getOrNull()
                        if (y != null && y in 1900..2100) years[id] = y
                        Unit
                    }
                }.awaitAll()
            }
        }
    }
    fun centre(w: List<Map.Entry<String, Long>>): Int? {
        val known = w.mapNotNull { e -> years[e.key]?.let { it to e.value } }.sortedBy { it.first }
        val total = known.sumOf { it.second }
        if (known.size < 3 || total <= 0) return null
        var run = 0L
        return known.first { (_, ms) -> run += ms; run * 2 >= total }.first
    }
    fun age(at: Period, centre: Int) = (yearOf(at.start) - centre + 17).coerceIn(5, 99)
    val c = centre(now) ?: return none
    val p = if (previous != null) centre(before) else null
    return Ages(age(period, c), eraOf(c), p?.let { age(previous!!, it) }, p?.let(::eraOf))
}

/** "Your listening age last year was…": younger, the same, or older? The page waits for a guess. */
@Composable
private fun AgeGuess(before: Int, age: Int, span: String) {
    val answered = LocalAnswered.current
    var picked by remember { mutableStateOf<Int?>(null) }
    val truth = when { age - before < -1 -> 0; age - before > 1 -> 2; else -> 1 }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Head("Your listening age last $span was", Modifier.reveal(0), color = Lilac, size = 24.sp)
        Huge("$before", Lilac, Modifier.pop(1))
        Spacer(Modifier.height(8.dp))
        val shown = picked
        if (shown == null) {
            Sub("But what about this $span?", Modifier.reveal(2), size = 14.sp)
            Spacer(Modifier.height(14.dp))
            listOf("Younger", "The same", "Older").forEachIndexed { i, label ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .reveal(3 + i)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable { picked = i; answered() }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Lilac) }
            }
        } else {
            Spacer(Modifier.height(20.dp))
            Head(if (shown == truth) "You got it" else "Not quite", Modifier.pop(0), color = Lilac)
        }
    }
}

// ---- Genres, songs and the playlist ----

@Composable
private fun Genres(genres: List<Ranked>, inside: List<Play>, period: Period) {
    val app = LocalFloe.current
    val quiet = LocalQuiet.current
    val look = LocalLook.current
    Column(Modifier.fillMaxWidth()) {
        Head("Your top genres", Modifier.reveal(0), size = 26.sp)
        Spacer(Modifier.height(16.dp))
        genres.forEachIndexed { i, g ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.25f)))
            Row(
                Modifier
                    .fillMaxWidth()
                    .reveal(1 + i)
                    .clickable {
                        val songs = inside.filter { it.genre?.trim()?.lowercase() == g.key }.distinctBy { it.songId }.map { it.asSong() }
                        quiet()
                        app.player.play(songs, shuffle = true, source = PlaySource("Floe Rewind", "${g.title} · ${period.label}"))
                    }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", fontSize = 18.sp, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.width(30.dp))
                Text(
                    g.title.replaceFirstChar { it.titlecase() }, fontSize = if (i == 0) 28.sp else 24.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold,
                    color = look.accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play ${g.title}", tint = Color.White)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.25f)))
    }
}

@Composable
private fun Countdown(label: String, r: Ranked, line: String) {
    val look = LocalLook.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Cover(r.coverArt, null, Modifier.fillMaxWidth(0.74f).widthIn(max = 290.dp).aspectRatio(1f).pop(0), shape = RoundedCornerShape(4.dp))
        Spacer(Modifier.height(20.dp))
        Text(label, fontSize = 18.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = look.accent, modifier = Modifier.reveal(1))
        Head(r.title, Modifier.reveal(2), size = 32.sp)
        Text(r.subtitle, fontSize = 15.sp, color = look.accent.copy(alpha = 0.85f), modifier = Modifier.reveal(2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (line.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Sub(line, Modifier.reveal(3), size = 14.sp)
        }
    }
}

@Composable
private fun TopSongs(songs: List<Ranked>) {
    val look = LocalLook.current
    Column(Modifier.fillMaxWidth()) {
        Head("Your top songs", Modifier.reveal(0).fillMaxWidth(), size = 26.sp)
        Spacer(Modifier.height(18.dp))
        songs.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).reveal(1 + i), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", fontSize = 16.sp, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.width(24.dp))
                Cover(r.coverArt, 60.dp, shape = RoundedCornerShape(2.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.title, fontSize = 18.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = look.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.subtitle, fontSize = 13.sp, color = look.accent.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Your top songs as a playlist, to save or play. */
@Composable
private fun PlaylistCard(period: Period, s: StatsResult, plays: List<Play>) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val quiet = LocalQuiet.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val songs = remember(s, plays) { songsOf(s.topSongs.take(if (period.kind == Period.Kind.YEAR) 50 else 25), plays) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth(0.72f).widthIn(max = 280.dp).aspectRatio(0.86f).pop(0).clip(RoundedCornerShape(6.dp)).stillRiver(9, 1),
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(R.drawable.ic_floe_mark), contentDescription = null, tint = Coral, modifier = Modifier.align(Alignment.Start).size(26.dp))
                Spacer(Modifier.weight(0.4f))
                Text("Your Top Songs", fontSize = 30.sp, lineHeight = 30.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = Coral, textAlign = TextAlign.Center)
                Spacer(Modifier.weight(0.2f))
                Text(period.label, fontSize = if (period.label.length > 6) 34.sp else 64.sp, lineHeight = 64.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center, maxLines = 2)
                Spacer(Modifier.weight(0.4f))
            }
        }
        Spacer(Modifier.height(24.dp))
        Head("Tada, all your favourite songs in one playlist", Modifier.reveal(1), size = 24.sp)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.reveal(2)) {
            WhitePill(if (saving) "Saving…" else "Save to your library") {
                val api = app.api ?: return@WhitePill
                if (saving) return@WhitePill
                saving = true
                scope.launch {
                    val ids = songs.map { it.id }
                    if (ids.isEmpty()) { app.say("There is nothing in this Rewind to save"); saving = false; return@launch }
                    // Monochrome songs are kept with the playlist on the phone, as they are in
                    // playlists made from its albums and songs.
                    api.know(songs)
                    runCatching { api.createPlaylist("Floe Rewind · ${period.label}", ids) }
                        .onSuccess { id -> app.say("Saved as a playlist"); id?.let(nav::playlist) }
                        .onFailure { app.say(it.message ?: "Couldn't save it.") }
                    saving = false
                }
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable {
                    quiet()
                    app.player.play(songs, source = PlaySource("Floe Rewind", period.label))
                },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Play your top songs", tint = Color.Black) }
        }
    }
}

// ---- Artist cards ----

/** The sealed pack of artist cards: tap it to tear it open. */
@Composable
private fun Pack(count: Int, label: String) {
    val answered = LocalAnswered.current
    var torn by remember { mutableStateOf(false) }
    val tear by animateFloatAsState(if (torn) 1f else 0f, tween(700, easing = FastOutSlowInEasing), label = "tear")
    val shine = rememberInfiniteTransition(label = "shine").animateFloat(-1f, 2f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "sweep")
    val foil = listOf(Color(0xFFBDF3F2), Color(0xFFF3C6E8), Color(0xFFD6C8FA), Color(0xFFBDE9F6), Color(0xFFF5D3EC))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth(0.76f)
                .widthIn(max = 300.dp)
                .aspectRatio(0.74f)
                .pop(0)
                .graphicsLayer { alpha = 1f - (tear - 0.6f).coerceAtLeast(0f) * 2.5f; scaleX = 1f - tear * 0.1f; scaleY = 1f - tear * 0.1f }
                .clickable(interactionSource = null, indication = null) { if (!torn) { torn = true; answered() } },
        ) {
            val strip = maxHeight * 0.12f
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = strip)
                    .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                    .background(Brush.linearGradient(foil))
                    .drawWithContent {
                        drawContent()
                        val x = size.width * shine.value
                        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent), start = Offset(x - 120f, 0f), end = Offset(x + 120f, size.height)))
                    },
            ) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight().padding(14.dp)) {
                        Text("Your\nTop $count\nArtists", fontSize = 46.sp, lineHeight = 44.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = Color.Black)
                        Spacer(Modifier.weight(1f))
                        Row {
                            Text("TRADING CARD PACK", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.weight(1f))
                            Text("#1–$count", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                        }
                    }
                    SideStrip("FLOE REWIND $label", Color.Black, Color.Transparent, Modifier.width(30.dp).fillMaxHeight())
                }
            }
            // The strip along the top, crimped, that tears away.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(strip + 6.dp)
                    .graphicsLayer {
                        translationY = -tear * 260.dp.toPx()
                        translationX = tear * 60.dp.toPx()
                        rotationZ = -14f * tear
                        alpha = 1f - tear
                    }
                    .drawBehind {
                        val teeth = 18
                        val path = Path().apply {
                            moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - 6.dp.toPx())
                            for (k in teeth downTo 0) lineTo(size.width * k / teeth, if (k % 2 == 0) size.height else size.height - 6.dp.toPx())
                            close()
                        }
                        drawPath(path, Brush.linearGradient(foil.reversed()))
                        for (k in 0..teeth) drawLine(Color.Black.copy(alpha = 0.12f), Offset(size.width * k / teeth, 0f), Offset(size.width * k / teeth, size.height * 0.7f), 1.dp.toPx())
                    },
            )
        }
        Spacer(Modifier.height(20.dp))
        Sub(if (torn) "*crinkle crinkle*" else "Tap to tear it open", Modifier.reveal(1), size = 14.sp)
    }
}

/** A strip down the side of a card, with [text] running along it. */
@Composable
private fun SideStrip(text: String, ink: Color, fill: Color, modifier: Modifier, brush: Brush? = null) {
    Box(modifier.then(if (brush != null) Modifier.background(brush) else Modifier.background(fill)), contentAlignment = Alignment.Center) {
        Text(
            text, fontSize = 12.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = ink, maxLines = 1, softWrap = false,
            modifier = Modifier.wrapContentSize(unbounded = true).rotate(90f),
        )
    }
}

private val CardStrip = Brush.verticalGradient(listOf(Color(0xFFF2C14E), Color(0xFFF08A5D), Color(0xFFB06CF3), Color(0xFF8E6CF3)))

/** An artist's card: a picture, a name and two numbers on the front, more on the back. Tap to flip. */
@Composable
private fun ArtistCard(c: Card, label: String, modifier: Modifier) {
    var flipped by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (flipped) 180f else 0f, tween(600, easing = FastOutSlowInEasing), label = "flip")
    Box(
        modifier
            .aspectRatio(0.68f)
            .graphicsLayer { rotationY = turn; cameraDistance = 14f * density }
            .clickable(interactionSource = null, indication = null) { flipped = !flipped },
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .graphicsLayer { if (turn > 90f) rotationY = 180f }
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF141414)),
        ) {
            if (turn <= 90f) CardFront(c, Modifier.weight(1f)) else CardBack(c, Modifier.weight(1f))
            SideStrip("FLOE REWIND $label", Color.Black, Color.Transparent, Modifier.width(30.dp).fillMaxHeight(), brush = CardStrip)
        }
    }
}

@Composable
private fun CardFront(c: Card, modifier: Modifier) {
    Column(modifier.fillMaxHeight().padding(16.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Cover(c.cover, null, Modifier.fillMaxWidth(0.8f).aspectRatio(1f).border(3.dp, Color.White.copy(alpha = 0.9f), CircleShape), shape = CircleShape)
        }
        Spacer(Modifier.weight(1f))
        Text(
            c.name, fontSize = if (c.name.length > 14) 28.sp else 38.sp, lineHeight = if (c.name.length > 14) 28.sp else 36.sp,
            fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.3f)))
        Spacer(Modifier.height(8.dp))
        Row {
            CardStat("OF YOUR LISTENING", "${c.share}%", Modifier.weight(1f))
            CardStat("PLAYS", "%,d".format(c.plays), Modifier.weight(1f))
        }
    }
}

@Composable
private fun CardBack(c: Card, modifier: Modifier) {
    Column(modifier.fillMaxHeight().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(c.name, fontSize = 22.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.3f)))
        Row {
            CardStat("FIRST LISTEN", c.first?.let { at -> Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().let { "${it.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${it.dayOfMonth}" } } ?: "—", Modifier.weight(1f))
            CardStat("SONGS PLAYED", "${c.songs}", Modifier.weight(1f))
        }
        Row {
            CardStat("DAYS LISTENED", "${c.days}", Modifier.weight(1f))
            CardStat("MINUTES", "%,d".format(c.minutes), Modifier.weight(1f))
        }
        Spacer(Modifier.weight(1f))
        c.topSong?.let { song ->
            Text("TOP SONG", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.6f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(song.coverArt, 44.dp, shape = RoundedCornerShape(2.dp))
                Spacer(Modifier.width(10.dp))
                Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CardStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
        Text(value, fontSize = 20.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
    }
}

/** All the top artists on one card: their pictures gathered, and the list. */
@Composable
private fun GroupCard(cards: List<Card>) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Head("Your top artists", Modifier.reveal(0), color = Lilac, size = 28.sp)
        Spacer(Modifier.height(18.dp))
        Column(
            Modifier
                .fillMaxWidth(0.82f)
                .widthIn(max = 320.dp)
                .pop(1)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF4A35C8), Color(0xFF2A1F6E))))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                cards.take(2).forEach { Cover(it.cover, 96.dp, Modifier.border(2.dp, Color.White, CircleShape), shape = CircleShape) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                cards.drop(2).forEach { Cover(it.cover, 60.dp, Modifier.border(2.dp, Color.White, CircleShape), shape = CircleShape) }
            }
            Spacer(Modifier.height(16.dp))
            cards.forEach { c ->
                Text("${c.rank}  ${c.name}", fontSize = 18.sp, fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---- The time machine ----

@Composable
private fun FirstYear(years: List<Year>) {
    var shown by remember { mutableStateOf(0) }
    val y = years[shown.coerceIn(0, years.lastIndex)]
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (shown == 0) "Your first year" else "Back in", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Lilac, modifier = Modifier.reveal(0))
        Huge("${y.year}", Lilac, Modifier.reveal(0), size = 72.sp)
        Spacer(Modifier.height(10.dp))
        Cover(y.cover, 180.dp, Modifier.pop(1).border(3.dp, Color.White.copy(alpha = 0.6f), CircleShape), shape = CircleShape)
        Spacer(Modifier.height(20.dp))
        Sub(
            when {
                y.minutesNow == 0 -> "${y.artist} was your most played. You two haven't crossed paths since."
                y.minutesNow < 15 -> "You and ${y.artist} lost touch after this year. You still got ${plural(y.minutesNow, "minute")} in."
                else -> "${y.artist} was your most played, and still is around: ${hours(y.minutesNow)} this year."
            },
            Modifier.reveal(2),
        )
        if (years.size > 1) {
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.reveal(3)) {
                years.take(4).forEachIndexed { i, each ->
                    Text(
                        "${each.year}", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        color = if (i == shown) Color(0xFF221B58) else Color.White,
                        modifier = Modifier.clip(CircleShape).background(if (i == shown) Lilac else Color.Transparent).clickable { shown = i }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

// ---- The summary card ----

/**
 * The card to end on and share: your top artist's picture where the river ends in blades of light,
 * then your top artists and songs, minutes and top genre, big, on black. It fills the page.
 */
@Composable
private fun Summary(period: Period, s: StatsResult) {
    val card = YearCard
    val ink = Color(card.INK)
    val density = LocalDensity.current
    // Laid out as Spotify's year card, from the same measurements as the saved card ([YearCard]):
    // every size and gap is a share of the card's width [u], so it keeps its proportions on any
    // phone and at any font size. The river behind it is drawn to fit the same place ([cardPlace]).
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val place = cardPlace(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val u = place.u
        val left = place.left
        val t = place.top
        fun sp(px: Float) = with(density) { px.toSp() }
        fun dp(px: Float) = with(density) { px.toDp() }
        // The card's pixels as the page's: a length, a place across and a place down.
        fun len(v: Float) = v / card.WIDTH * u
        fun x(v: Float) = left + len(v)
        fun y(v: Float) = t + len(v - card.COVER_TOP)

        Cover(
            s.topArtists.firstOrNull()?.coverArt ?: s.topSongs.firstOrNull()?.coverArt, dp(len(card.COVER)),
            Modifier.offset { IntOffset(x(card.COVER_LEFT).roundToInt(), t.roundToInt()) }.pop(0),
            shape = RoundedCornerShape(0.dp),
        )

        // Two columns; each line set by its baseline.
        val colX = card.COLUMNS.map { x(it) }
        val colW = len(card.COLUMN_WIDTH)
        val indent = len(card.NAME_INDENT)
        val label = sp(len(card.LABEL))
        val line = sp(len(card.LINE))
        val big = len(card.BIG)
        Box(Modifier.fillMaxSize().reveal(1)) {
            listOf("Top Artists" to s.topArtists.take(5).map { it.title }, "Top Songs" to s.topSongs.take(5).map { it.title })
                .forEachIndexed { c, (title, items) ->
                    Text(title, fontSize = label, color = ink, maxLines = 1, modifier = Modifier.baselineAt(colX[c], y(card.LISTS_LABEL), colW))
                    items.forEachIndexed { i, name ->
                        // The number, then the name, the names lined up with each other.
                        val at = y(card.FIRST_LINE + card.LINE_GAP * i)
                        Text(
                            "${i + 1}", fontSize = line, fontFamily = TitleFont, fontWeight = FontWeight.Bold,
                            color = ink, maxLines = 1, softWrap = false, modifier = Modifier.baselineAt(colX[c], at, indent),
                        )
                        Text(
                            name, fontSize = line, fontFamily = TitleFont, fontWeight = FontWeight.Bold,
                            color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.baselineAt(colX[c] + indent, at, colW - indent),
                        )
                    }
                }
        }
        Box(Modifier.fillMaxSize().reveal(2)) {
            listOf(
                "Minutes Listened" to "%,d".format(s.minutes),
                "Top Genre" to (s.topGenres.firstOrNull()?.title?.replaceFirstChar { it.titlecase() } ?: "—"),
            ).forEachIndexed { c, (title, value) ->
                Text(title, fontSize = label, color = ink, maxLines = 1, modifier = Modifier.baselineAt(colX[c], y(card.TOTALS_LABEL), colW))
                // A long value ("Heavy Metal", say) gets smaller to fit whole, rather than cut off.
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val face = TitleFont
                val fitted = remember(value, u) {
                    var px = big
                    while (px > big * 0.55f) {
                        val wide = measurer.measure(
                            value,
                            androidx.compose.ui.text.TextStyle(fontSize = sp(px), fontFamily = face, fontWeight = FontWeight.ExtraBold),
                            maxLines = 1, softWrap = false,
                        ).size.width
                        if (wide <= colW) break
                        px *= 0.96f
                    }
                    px
                }
                Text(
                    value, fontSize = sp(fitted), fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold,
                    color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.baselineAt(colX[c], y(card.TOTALS), colW),
                )
            }
        }
        Box(Modifier.fillMaxSize().reveal(3)) {
            // Floe's mark, as big as the card's logo.
            Icon(
                painterResource(R.drawable.ic_floe_mark), contentDescription = null, tint = ink,
                modifier = Modifier.offset { IntOffset(x(card.LOGO_LEFT).roundToInt(), y(card.LOGO_TOP).roundToInt()) }.size(dp(len(card.LOGO))),
            )
            val text = "FLOE REWIND ${period.label.uppercase()}"
            // A long month ("FLOE REWIND SEPTEMBER 2026") gets smaller to fit whole, rather than cut off.
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val face = TitleFont
            val wide = len(card.FOOT_WIDTH)
            val full = len(card.FOOT_SIZE)
            val fitted = remember(text, u) {
                var px = full
                while (px > full * 0.6f) {
                    val long = measurer.measure(
                        text,
                        androidx.compose.ui.text.TextStyle(fontSize = sp(px), fontFamily = face, fontWeight = FontWeight.ExtraBold),
                        maxLines = 1, softWrap = false,
                    ).size.width
                    if (long <= wide) break
                    px *= 0.96f
                }
                px
            }
            Text(
                text, fontSize = sp(fitted), fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = ink,
                maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                modifier = Modifier.baselineAt(x(card.FOOT_RIGHT) - wide, y(card.FOOT), wide),
            )
        }
    }
}

/** Where the summary's card goes on a page [w]×[h]: between the bar at the top and the buttons along the foot. */
@Composable
private fun cardPlace(w: Float, h: Float): CardPlace {
    val density = LocalDensity.current
    val above = WindowInsets.statusBars.getTop(density) + with(density) { 64.dp.toPx() }
    val below = WindowInsets.navigationBars.getBottom(density) + with(density) { 156.dp.toPx() }
    return CardPlace(w, h, above, below)
}

/** Places this with its first baseline at [y] and its left edge at [x], [width] wide (all in pixels). */
private fun Modifier.baselineAt(x: Float, y: Float, width: Float) = layout { m, c ->
    val p = m.measure(androidx.compose.ui.unit.Constraints(minWidth = width.roundToInt(), maxWidth = width.roundToInt(), maxHeight = c.maxHeight))
    val base = p[androidx.compose.ui.layout.FirstBaseline].takeIf { it != androidx.compose.ui.layout.AlignmentLine.Unspecified } ?: p.height
    layout(c.minWidth, c.minHeight) { p.place(x.roundToInt(), (y - base).roundToInt()) }
}

// ---- Words and buttons ----

@Composable
private fun Head(text: String, modifier: Modifier = Modifier, color: Color? = null, size: TextUnit = 30.sp) = Text(
    text,
    fontSize = size,
    lineHeight = size * 1.08f,
    fontFamily = TitleFont,
    fontWeight = FontWeight.ExtraBold,
    letterSpacing = (-0.3).sp,
    color = color ?: LocalLook.current.accent,
    textAlign = TextAlign.Center,
    maxLines = 3,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

@Composable
private fun Sub(text: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp) = Text(
    text, fontSize = size, lineHeight = size * 1.3f, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center, modifier = modifier,
)

/** A big number. */
@Composable
private fun Huge(text: String, color: Color, modifier: Modifier = Modifier, size: TextUnit? = null) = Text(
    text,
    fontSize = size ?: when { text.length <= 3 -> 120.sp; text.length <= 4 -> 104.sp; text.length <= 6 -> 80.sp; else -> 62.sp },
    lineHeight = (size ?: 120.sp) * 1.0f,
    fontFamily = TitleFont,
    fontWeight = FontWeight.ExtraBold,
    letterSpacing = (-2).sp,
    color = color,
    maxLines = 1,
    modifier = modifier,
)

@Composable
private fun WhitePill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Text(
    text,
    fontSize = 14.sp,
    fontWeight = FontWeight.Bold,
    color = Color.Black,
    modifier = modifier.clip(CircleShape).background(Color.White).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
)

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

/** The song playing under the pages, with bars bouncing beside it. */
@Composable
private fun SongPill(play: Play) {
    val t = rememberInfiniteTransition(label = "bars")
    val bars = (0..2).map { k ->
        t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(380 + k * 130, easing = LinearEasing), RepeatMode.Reverse), label = "bar$k")
    }
    Row(
        Modifier.widthIn(max = 230.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(12.dp)) {
            bars.forEachIndexed { k, b ->
                val w = size.width / 5
                val h = size.height * b.value
                drawRect(Color.White, topLeft = Offset(k * 2 * w, size.height - h), size = androidx.compose.ui.geometry.Size(w, h))
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("${play.title} • ${play.artist}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---- Shapes ----

/** A cube turning slowly, its faces in the page's colours. */
@Composable
private fun Cube(modifier: Modifier) {
    val look = LocalLook.current
    val t = rememberInfiniteTransition(label = "cube")
    val a = t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "turn")
    Canvas(modifier) {
        val yaw = a.value
        val pitch = 0.45f + 0.15f * sin(a.value * 2)
        val corners = listOf(
            floatArrayOf(-1f, -1f, -1f), floatArrayOf(1f, -1f, -1f), floatArrayOf(1f, 1f, -1f), floatArrayOf(-1f, 1f, -1f),
            floatArrayOf(-1f, -1f, 1f), floatArrayOf(1f, -1f, 1f), floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, 1f),
        ).map { (x, y, z) ->
            val x1 = x * cos(yaw) + z * sin(yaw)
            val z1 = -x * sin(yaw) + z * cos(yaw)
            val y2 = y * cos(pitch) - z1 * sin(pitch)
            val z2 = y * sin(pitch) + z1 * cos(pitch)
            floatArrayOf(x1, y2, z2)
        }
        val faces = listOf(intArrayOf(0, 1, 2, 3), intArrayOf(4, 5, 6, 7), intArrayOf(0, 1, 5, 4), intArrayOf(2, 3, 7, 6), intArrayOf(1, 2, 6, 5), intArrayOf(0, 3, 7, 4))
        val r = size.minDimension * 0.27f
        fun at(p: FloatArray) = Offset(center.x + p[0] * r, center.y + p[1] * r)
        val colors = listOf(look.colors[0], look.colors[1], look.colors[2], Lime, Cyan, Red)
        faces.mapIndexed { i, face -> i to face }
            .sortedBy { (_, face) -> face.sumOf { corners[it][2].toDouble() } }
            .takeLast(3)
            .forEach { (i, face) ->
                val pts = face.map { at(corners[it]) }
                val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(path, Brush.linearGradient(listOf(colors[i % colors.size], colors[(i + 2) % colors.size]), start = pts[0], end = pts[2]))
                drawPath(path, Color.White.copy(alpha = 0.35f), style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
                // A softer square inside each face, like a raised panel.
                val mid = Offset(pts.map { it.x }.average().toFloat(), pts.map { it.y }.average().toFloat())
                val inner = Path().apply {
                    pts.forEachIndexed { k, p -> val q = mid + (p - mid) * 0.55f; if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }
                    close()
                }
                drawPath(inner, Color.White.copy(alpha = 0.18f))
            }
    }
}

/** Covers in a grid, dim, behind the words. */
@Composable
private fun Mosaic(covers: List<String?>, modifier: Modifier) {
    if (covers.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (row in 0 until 5) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (col in 0 until 4) {
                    val i = row * 4 + col
                    val dim = 0.12f + Random(i * 17 + 3).nextFloat() * 0.3f
                    Cover(covers[i % covers.size], 52.dp, Modifier.graphicsLayer { alpha = dim }.reveal(i % 6), shape = RoundedCornerShape(2.dp))
                }
            }
        }
    }
}

/** Four-pointed stars twinkling round the top artist's card. */
@Composable
private fun Sparkles(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "sparkles")
    val p = t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "twinkle")
    val spots = remember { List(9) { i -> Random(i * 41 + 9).let { r -> floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat()) } } }
    Canvas(modifier) {
        spots.forEach { (x, y, z) ->
            val s = (6f + z * 14f).dp.toPx() * (0.5f + 0.5f * ((sin(p.value + z * 6.28f) + 1f) / 2f))
            val c = Offset(x * size.width, y * size.height)
            val star = Path().apply {
                moveTo(c.x, c.y - s); quadraticBezierTo(c.x, c.y, c.x + s, c.y); quadraticBezierTo(c.x, c.y, c.x, c.y + s)
                quadraticBezierTo(c.x, c.y, c.x - s, c.y); quadraticBezierTo(c.x, c.y, c.x, c.y - s); close()
            }
            drawPath(star, Color(0xFFDDF3FF))
        }
    }
}

// ---- The river behind the pages ----

/** A page's stretch of the river, [rows] rows down it and one over at each end, with a fine grain over it. */
@Composable
private fun Modifier.river(rows: Int, stretch: () -> Bitmap?): Modifier {
    val smooth = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG) }
    val grain = remember { android.graphics.Paint().apply { shader = Slick.specks(16) } }
    return clipToBounds().drawBehind {
        val drawn = stretch() ?: return@drawBehind
        val row = size.height / rows
        val canvas = drawContext.canvas.nativeCanvas
        canvas.drawBitmap(drawn, null, android.graphics.RectF(0f, -row, size.width, size.height + row), smooth)
        canvas.drawRect(0f, 0f, size.width, size.height, grain)
    }
}

/** A still piece of it in water [water], for a cover. */
@Composable
private fun Modifier.stillRiver(water: Int, page: Int): Modifier {
    val piece = remember(water) { River(IntArray(page + 3) { water }, 860, 1000, null) }
    val drawn by produceState<Bitmap?>(null, piece) { value = withContext(Dispatchers.Default) { piece.frame(page, 0f) } }
    return this.river(piece.rows) { drawn }
}

// ---- Movement ----

/** Overshoots a little and settles, for things that pop in. */
private val Overshoot = Easing { t -> val x = t - 1f; x * x * (2.7f * x + 1.7f) + 1f }

/** Fades and lifts in when the page comes on screen, after the parts [order] puts before it. */
@Composable
private fun Modifier.reveal(order: Int): Modifier {
    val active = LocalActive.current
    val p by animateFloatAsState(
        if (active) 1f else 0f,
        if (active) tween<Float>(650, delayMillis = 150 + order * 220, easing = FastOutSlowInEasing) else snap<Float>(),
        label = "reveal",
    )
    return graphicsLayer { alpha = p; translationY = (1f - p) * 30.dp.toPx() }
}

/** Grows in from smaller with a little bounce. */
@Composable
private fun Modifier.pop(order: Int = 1): Modifier {
    val active = LocalActive.current
    val p by animateFloatAsState(
        if (active) 1f else 0f,
        if (active) tween<Float>(750, delayMillis = 150 + order * 220, easing = Overshoot) else snap<Float>(),
        label = "pop",
    )
    return graphicsLayer { alpha = p.coerceIn(0f, 1f); scaleX = 0.6f + 0.4f * p; scaleY = 0.6f + 0.4f * p }
}

/** [target], counting up from nothing when the page comes on screen. */
@Composable
private fun countUp(target: Int, delay: Int = 300): Int {
    val active = LocalActive.current
    val v by animateIntAsState(
        if (active) target else 0,
        if (active) tween<Int>(1800, delayMillis = delay, easing = FastOutSlowInEasing) else snap<Int>(),
        label = "count",
    )
    return v
}

private fun darker(c: Color) = Color(c.red * 0.45f, c.green * 0.45f, c.blue * 0.45f, 1f)

private fun dayLabel(d: LocalDate) =
    "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}"

internal suspend fun shareImage(context: Context, bitmap: Bitmap, name: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        File(dir, name).also { f -> f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share your Rewind").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/**
 * The Rewind to offer from the side menu: the one Home's banner would show, or else the latest
 * one there's enough listening for; null before there's any.
 */
@Composable
fun rememberRewindPick(): Period? {
    val plays = rememberPlays() ?: return null
    val today = java.time.LocalDate.now()
    return rememberWorked(plays, today) {
        val all = Stats.rewinds(plays)
        val ready = all.associateBy { it.key }
        listOfNotNull(
            if (today.monthValue == 12) Period.year(today.year) else null,
            if (today.monthValue == 1) Period.year(today.year - 1) else null,
            if (today.dayOfMonth <= 10) Period.month(java.time.YearMonth.from(today).minusMonths(1)) else null,
        ).firstOrNull { it.key in ready } ?: all.firstOrNull()
    }
}

/**
 * On Home, when a Rewind has just become ready: last month's in its first ten days, this
 * year's through December, last year's through January. Nothing otherwise.
 */
@Composable
fun RewindBanner(modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val plays = rememberPlays() ?: return
    val today = java.time.LocalDate.now()
    val worked = rememberWorked(plays, today) {
        val ready = Stats.rewinds(plays).associateBy { it.key }
        listOfNotNull(
            if (today.monthValue == 12) Period.year(today.year) else null,
            if (today.monthValue == 1) Period.year(today.year - 1) else null,
            if (today.dayOfMonth <= 10) Period.month(java.time.YearMonth.from(today).minusMonths(1)) else null,
        ).firstOrNull { it.key in ready }?.let { p -> p to Stats.of(plays, p, top = 1) }
    } ?: return
    val (period, stats) = worked
    val cover = stats.topArtists.firstOrNull()?.coverArt
    val tint = coverTint(cover, MaterialTheme.colorScheme.primaryContainer, strength = 1.8f)
    val ink = contentOn(tint)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(tint, darker(tint))))
            .clickable { nav.rewind(period.key) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Floe Rewind", style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.8f))
            Text(
                if (System.currentTimeMillis() < period.end) "Your ${period.label} so far" else "Your ${period.label} is ready",
                style = MaterialTheme.typography.titleLarge, fontFamily = TitleFont, fontWeight = TitleWeight, color = ink,
            )
            Text("${hours(stats.minutes)} · top artist ${stats.topArtists.firstOrNull()?.title.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Cover(cover, 64.dp, shape = CircleShape)
    }
}

private fun needsStoragePermission(context: Context): Boolean =
    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q &&
        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED

/** Saves [bitmap] as a PNG in Pictures/Floe, where the gallery finds it. */
internal suspend fun saveImage(context: Context, bitmap: Bitmap, name: String) = withContext(Dispatchers.IO) {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Floe")
            put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw java.io.IOException("No place to save")
        try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: throw java.io.IOException("Couldn't write")
            values.clear()
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    } else {
        @Suppress("DEPRECATION")
        val dir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "Floe").apply { mkdirs() }
        val file = File(dir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
    }
}
