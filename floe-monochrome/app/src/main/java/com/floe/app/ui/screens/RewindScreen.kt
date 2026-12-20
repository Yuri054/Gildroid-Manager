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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.unit.Dp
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

// Floe Rewind, told the way a year-in-music story is: full-screen pages over glowing ribbons and
// ripples, a chapter at a time (minutes, listening age, genres, sound status, top songs, top
// album, a pack of artist cards, a time machine), ending on a card to share. The song the page is
// about plays under it.

/** The background a page is drawn on. */
private enum class Backdrop { RIBBONS, RIPPLES, AURORA, RAYS, SWIRL, WAVES, STRIPES, ORBS, PRISM }

/** A page's look: what's drawn behind, its colours, and the colour its headlines take. */
private class Look(val backdrop: Backdrop, val base: Color, val colors: List<Color>, val accent: Color)

private val Cyan = Color(0xFF86E6F2)
private val Red = Color(0xFFEF4F5E)
private val Green = Color(0xFF55D67E)
private val Violet = Color(0xFF8E6CF3)
private val Lime = Color(0xFFD7F25B)
private val Lilac = Color(0xFFA990FA)
private val Coral = Color(0xFFF47C6C)
private val Grass = Color(0xFF9BE15D)
private val Sky = Color(0xFF5DA9F5)

private val NEON = Look(Backdrop.RIBBONS, Color(0xFF121212), listOf(Cyan, Red, Green, Violet), Lime)
private val CORAL = Look(Backdrop.RIBBONS, Color(0xFF141212), listOf(Red, Cyan, Color(0xFF3FBF8F), Color(0xFFF2A65A)), Coral)
private val MOSS = Look(Backdrop.RIBBONS, Color(0xFF131A0E), listOf(Green, Lime, Cyan, Violet), Lime)
private val RIPPLE = Look(Backdrop.RIPPLES, Color(0xFF1E1840), listOf(Grass, Sky, Violet), Lilac)
private val VIOLET = Look(Backdrop.AURORA, Color(0xFF231446), listOf(Color(0xFF8E3CF0), Color(0xFFE04CB0), Color(0xFF5B48F0)), Lime)
private val PACK = Look(Backdrop.AURORA, Color(0xFF1C1838), listOf(Color(0xFF6C4CF0), Color(0xFF4A3AC8), Color(0xFF2E2368)), Lilac)
private val RAYS = Look(Backdrop.RAYS, Color(0xFF221B58), listOf(Sky, Grass, Violet), Lilac)
private val SWIRL = Look(Backdrop.SWIRL, Color(0xFF121212), listOf(Cyan, Green, Lime, Red, Violet, Sky), Lime)
private val SWIRL_CORAL = Look(Backdrop.SWIRL, Color(0xFF141212), listOf(Red, Color(0xFFF2A65A), Cyan, Green, Violet), Coral)
private val WAVES = Look(Backdrop.WAVES, Color(0xFF191433), listOf(Lilac, Sky, Grass), Lilac)
private val WAVES_PACK = Look(Backdrop.WAVES, Color(0xFF1C1838), listOf(Violet, Color(0xFFE04CB0), Sky), Lilac)
private val STRIPES = Look(Backdrop.STRIPES, Color(0xFF161010), listOf(Red, Coral, Color(0xFFF2A65A), Color(0xFF3FBF8F)), Coral)
private val ORBS = Look(Backdrop.ORBS, Color(0xFF1E1036), listOf(Color(0xFF8E3CF0), Color(0xFFE04CB0), Lime, Color(0xFF5B48F0)), Lime)
private val ORBS_PACK = Look(Backdrop.ORBS, Color(0xFF1A1640), listOf(Violet, Sky, Color(0xFFE04CB0)), Lilac)
private val PRISM = Look(Backdrop.PRISM, Color(0xFF141212), listOf(Red, Color(0xFFF2A65A), Lime, Cyan, Violet), Coral)
private val PRISM_PACK = Look(Backdrop.PRISM, Color(0xFF16142E), listOf(Violet, Sky, Cyan, Color(0xFFE04CB0)), Lilac)
/** The last card's swirl: warm reds round to teal, green and blue, as on a foil. */
private val HOLO = Look(Backdrop.SWIRL, Color(0xFF181818), listOf(Color(0xFFD9473F), Color(0xFF7A2B2B), Color(0xFF2EC4B6), Color(0xFF55D67E), Color(0xFF4F8DF5), Color(0xFFB8E0F0), Color(0xFFD9473F)), Coral)
private val TEAL = Look(Backdrop.ORBS, Color(0xFF0E1C1E), listOf(Cyan, Green, Sky), Lime)

/**
 * One page: its [look], the [song] that plays under it, and what it shows. A page that [waits]
 * (a guess, the card pack) doesn't move on until it's answered; one that [shares] offers
 * "Share this story". Pages of one [chapter] share the bar along the bottom.
 */
private class Page(
    val key: String,
    val chapter: Int,
    val look: Look,
    val song: Play?,
    val waits: Boolean = false,
    val shares: Boolean = false,
    val ms: Int = 6500,
    /** Draws to the edges itself, under the buttons, instead of in the padded middle. */
    val bleed: Boolean = false,
    val content: @Composable () -> Unit,
)

/** Whether the page is the one on screen, so its parts animate in (and again on coming back). */
private val LocalActive = compositionLocalOf { false }

/** Tells the pager that a page that waits has been answered. */
private val LocalAnswered = compositionLocalOf<() -> Unit> { {} }

/** The page's look, for the words and shapes on it. */
private val LocalLook = compositionLocalOf { NEON }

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
        if (to != pager.currentPage) scope.launch { pager.animateScrollToPage(to) }
    }
    fun nextChapter() {
        val here = pages[pager.currentPage].chapter
        val to = pages.indexOfFirst { it.chapter > here }.takeIf { it >= 0 } ?: pages.lastIndex
        scope.launch { pager.animateScrollToPage(to) }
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
        if (next <= pages.lastIndex) scope.launch { pager.animateScrollToPage(next) }
    }
    // Never left between two pages: once nothing's moving them, settle on the nearer.
    LaunchedEffect(pager.isScrollInProgress) {
        if (!pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f) {
            scope.launch { pager.animateScrollToPage(pager.currentPage) }
        }
    }

    // The song under the page: from your server, a stretch from its middle, faded in and out.
    val preview = remember { androidx.media3.exoplayer.ExoPlayer.Builder(context).build() }
    var playing by remember { mutableStateOf<Play?>(null) }
    DisposableEffect(Unit) {
        val was = app.player.state.value.playing
        if (was) app.player.toggle()
        onDispose {
            preview.release()
            if (was && !app.player.state.value.playing) app.player.toggle()
        }
    }
    val wanted = pages.getOrNull(pager.currentPage)?.song?.takeIf { sound }
    LaunchedEffect(wanted?.songId) {
        suspend fun fade(to: Float) {
            val from = preview.volume
            for (k in 1..10) { preview.volume = from + (to - from) * k / 10f; delay(40) }
        }
        if (wanted == null) {
            if (preview.isPlaying) fade(0f)
            preview.pause()
            playing = null
            return@LaunchedEffect
        }
        if (playing?.songId == wanted.songId) return@LaunchedEffect
        if (preview.isPlaying) fade(0f)
        val server = app.settings.server.value ?: return@LaunchedEffect
        val length = wanted.durationSec * 1000L
        val start = if (length > 60_000) length * 3 / 10 else 0L
        // Deezer's ready-made clip where it has the same song (a developer option), else the server's.
        val deezer = if (app.settings.deezerPreviews.value) com.floe.app.api.DeezerPreview.find(wanted.artist, wanted.title, wanted.durationSec) else null
        // A Monochrome listen plays from Monochrome; the server has never heard of it.
        val url = deezer ?: if (com.floe.app.api.Monochrome.isTrack(wanted.songId)) {
            com.floe.app.api.Monochrome.resolveStream(wanted.songId, 192) ?: return@LaunchedEffect
        } else server.streamUrl(wanted.songId, 128) + if (start > 0) "&timeOffset=${start / 1000}" else ""
        preview.setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
        preview.volume = 0f
        preview.prepare()
        preview.play()
        playing = wanted
        fade(1f)
    }

    Box(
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
        VerticalPager(pager, Modifier.fillMaxSize(), key = { pages[it].key }) { i ->
            val page = pages[i]
            val layer = rememberGraphicsLayer()
            SideEffect { layers[i] = layer }
            CompositionLocalProvider(
                LocalActive provides (pager.settledPage == i),
                LocalAnswered provides { answered[page.key] = true },
                LocalLook provides page.look,
                LocalQuiet provides { sound = false },
            ) {
                // What's shared: the background and the page, without the buttons over them.
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                        .backdrop(page.look, i)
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
private class Year(val year: Int, val artist: String, val cover: String?, val song: Play?, val minutesNow: Int)

private fun pagesFor(period: Period, s: StatsResult, f: RewindFacts, plays: List<Play>, ages: Ages): List<Page> = buildList {
    val year = period.kind == Period.Kind.YEAR
    val span = if (year) "year" else "month"
    val zone = ZoneId.systemDefault()
    val inside = plays.filter { it.startedAt >= period.start && it.startedAt < period.end }
    val lastOf = inside.associateBy { it.songId }
    fun song(r: Ranked?): Play? = r?.let { lastOf[it.key] }
    val tops = s.topSongs
    fun theme(i: Int): Play? = song(tops.getOrNull(i) ?: tops.lastOrNull())
    val genreCount = inside.mapNotNull { it.genre?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }.distinct().size

    // 0: minutes
    add(Page("intro", 0, NEON, theme(4)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Head("You listened a lot this $span", Modifier.reveal(0))
            Spacer(Modifier.height(10.dp))
            Sub("We kept a tally.", Modifier.reveal(1))
        }
    })
    add(Page("minutes", 0, SWIRL, theme(4), shares = true) {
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
        add(Page("age-intro", 1, RIPPLE, theme(5)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Head("New $span, new listening age?", Modifier.reveal(0))
                Spacer(Modifier.height(10.dp))
                Sub("Let's find out.", Modifier.reveal(1))
            }
        })
        ages.previousAge?.let { before ->
            add(Page("age-guess", 1, WAVES, theme(5), waits = true) { AgeGuess(before, age, span) })
        }
        add(Page("age", 1, RIPPLE, theme(5), shares = true) {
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
        val genreSong = inside.filter { it.genre?.trim()?.lowercase() == s.topGenres.first().key }
            .groupBy { it.songId }.maxByOrNull { it.value.size }?.value?.last()
        if (genreCount >= 3) add(Page("genre-count", 2, STRIPES, genreSong) {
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
        add(Page("genres", 2, CORAL, genreSong, shares = true, ms = 8000) { Genres(s.topGenres.take(5), inside, period) })
    }

    // 3: sound status
    val (status, about) = statusOf(f, s, genreCount)
    add(Page("status-intro", 3, VIOLET, theme(6)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Cube(Modifier.size(170.dp).pop(0))
            Spacer(Modifier.height(28.dp))
            Head("You and your music had chemistry", Modifier.reveal(1))
            Spacer(Modifier.height(10.dp))
            Sub("So, what's your sound status?", Modifier.reveal(2))
        }
    })
    add(Page("status", 3, ORBS, theme(6), shares = true) {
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
        add(Page("songs-intro", 4, CORAL, theme(3)) {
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
            add(Page("song-$k", 4, if (k == 1) STRIPES else CORAL, song(r)) { Countdown("#${k + 1}", r, songLine(r, inside, year, top = false)) })
        }
        add(Page("song-top", 4, PRISM, song(tops[0]), shares = true) { Countdown("Your top song", tops[0], songLine(tops[0], inside, year, top = true)) })
        if (tops.size >= 3) add(Page("songs", 4, CORAL, song(tops[0]), shares = true) { TopSongs(tops.take(5)) })
        add(Page("playlist", 4, SWIRL_CORAL, song(tops[0])) { PlaylistCard(period, s, plays) })
    }

    // 5: top album
    s.topAlbums.firstOrNull()?.takeIf { it.plays >= 2 }?.let { a ->
        val ofAlbum = inside.filter { (it.albumId ?: it.album) == a.key }
        val albumSong = ofAlbum.groupBy { it.songId }.maxByOrNull { it.value.size }?.value?.last()
        add(Page("album-intro", 5, TEAL, albumSong) {
            Head("Speaking of albums, here's the one you played most", Modifier.reveal(0))
        })
        add(Page("album", 5, MOSS, albumSong, shares = true) {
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
        add(Page("artists-intro", 6, PACK, theme(2)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Head("You listened to ${s.artistCount} artists", Modifier.reveal(0))
                Spacer(Modifier.height(10.dp))
                Sub(if (cards.size >= 5) "Your top five are sealed inside." else "Your favourites are sealed inside.", Modifier.reveal(1))
            }
        })
        add(Page("pack", 6, PRISM_PACK, theme(2), waits = true) { Pack(cards.size, period.label) })
        cards.drop(1).reversed().forEach { c ->
            add(Page("artist-${c.rank}", 6, PACK, c.topSong, ms = 7500) {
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
        add(Page("artist-top", 6, ORBS_PACK, top.topSong, shares = true, ms = 8000) {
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
        if (cards.size >= 3) add(Page("artists", 6, WAVES_PACK, top.topSong, shares = true) { GroupCard(cards) })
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
                song = mine.groupBy { it.songId }.maxByOrNull { it.value.size }?.value?.last(),
                minutesNow = (now.sumOf { it.listenedMs } / 60_000).toInt(),
            )
        }
        if (years.isNotEmpty()) {
            add(Page("time-intro", 7, RAYS, years.first().song) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Head("Oh, and one more thing", Modifier.reveal(0))
                    Spacer(Modifier.height(10.dp))
                    Sub("We built you a time machine. See you in ${years.first().year}.", Modifier.reveal(1))
                }
            })
            add(Page("first-year", 7, RAYS, years.first().song, shares = true, ms = 9000) { FirstYear(years) })
        }
    }

    // 8: the end
    add(Page("outro", 8, RIPPLE, theme(0)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Head("Whew, what a $span", Modifier.reveal(0))
            Spacer(Modifier.height(10.dp))
            Sub("Now go bask in your glory.", Modifier.reveal(1))
        }
    })
    add(Page("summary", 8, NEON, theme(0), shares = true, ms = 15000, bleed = true) { Summary(period, s) })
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
            Modifier.fillMaxWidth(0.72f).widthIn(max = 280.dp).aspectRatio(0.86f).pop(0).clip(RoundedCornerShape(6.dp)).backdrop(NEON),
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
 * The card to end on and share: neon ribbons with your top artist's picture across the top, then
 * your top artists and songs, minutes and top genre, big, on black. It fills the page.
 */
@Composable
private fun Summary(period: Period, s: StatsResult) {
    val ink = Color(0xFFF0897A)
    val density = LocalDensity.current
    // Laid out as Spotify's year card, measured from it: every size and gap is a share of the
    // card's width [u], so it keeps its proportions on any phone and at any font size. The card
    // sits between the bar at the top and the buttons along the foot, a little smaller where
    // the phone is too short for it at full width.
    BoxWithConstraints(Modifier.fillMaxSize().background(HOLO.base)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val top = WindowInsets.statusBars.getTop(density) + with(density) { 64.dp.toPx() }
        val bottom = WindowInsets.navigationBars.getBottom(density) + with(density) { 156.dp.toPx() }
        // From the cover's top to the foot of the logo, the card is 1.693 widths tall.
        val room = (h - top - bottom).coerceAtLeast(1f)
        val u = minOf(w, room / 1.693f)
        val left = (w - u) / 2f
        val t = top + (room - 1.693f * u) / 2f
        fun sp(px: Float) = with(density) { px.toSp() }
        fun dp(px: Float) = with(density) { px.toDp() }
        val coverSide = 0.594f * u

        // An oil-slick of colour flowing behind the picture, as on Spotify's card: over the top left,
        // ending in a long curve with a pale rim, from below the picture at the left edge up to
        // beside it at the right. It's drawn small, a frame every 50ms, and stretched over the
        // card, which softens its bands as on the card; a fine grain goes over it at full size.
        val fadeEnd = t + 0.72f * u
        val edgeCentre = Offset(-0.15f * w, t - 0.55f * u)
        val edgeX = 1.45f * w
        val edgeY = 1.25f * u
        val frameW = 240
        val frameH = (fadeEnd / w * frameW).roundToInt().coerceAtLeast(1)
        val slick by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, frameW, frameH, u) {
            val scale = frameW / w
            val centre = Offset(w * 0.62f * scale, (t + coverSide * 1.5f) * scale)
            val reach = 1.7f * w * scale
            val start = System.nanoTime()
            while (true) {
                // The phases go once round every 30 seconds.
                val flow = (System.nanoTime() - start) / 1e9f * (2f * PI.toFloat() / 30f)
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    slickFrame(frameW, frameH, centre, reach, flow).asImageBitmap()
                }
                kotlinx.coroutines.delay(50)
            }
        }
        val grain = remember { grainTile() }
        Box(
            Modifier.fillMaxSize().drawBehind {
                slick?.let {
                    drawImage(
                        it,
                        dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), fadeEnd.roundToInt()),
                        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                    )
                }
                drawRect(
                    androidx.compose.ui.graphics.ShaderBrush(
                        androidx.compose.ui.graphics.ImageShader(grain, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated),
                    ),
                    size = androidx.compose.ui.geometry.Size(size.width, fadeEnd),
                )
                // Everything outside the curve goes to the page's colour, through a pale rim.
                scale(edgeX / edgeY, 1f, pivot = edgeCentre) {
                    drawRect(
                        Brush.radialGradient(
                            0f to Color.Transparent,
                            0.88f to Color.Transparent,
                            0.94f to Color(0xFFB8E0F0).copy(alpha = 0.35f),
                            0.985f to HOLO.base,
                            1f to HOLO.base,
                            center = edgeCentre,
                            radius = edgeY,
                        ),
                        topLeft = Offset(edgeCentre.x - 10f * size.width, -size.height),
                        size = androidx.compose.ui.geometry.Size(20f * size.width, 3f * size.height),
                    )
                }
            },
        )
        Cover(
            s.topArtists.firstOrNull()?.coverArt ?: s.topSongs.firstOrNull()?.coverArt, dp(coverSide),
            Modifier.offset { IntOffset((left + 0.206f * u).roundToInt(), t.roundToInt()) }.pop(0),
            shape = RoundedCornerShape(0.dp),
        )

        // Two columns, at 7.2% and 53% across; each line set by its baseline.
        val colX = listOf(left + 0.072f * u, left + 0.530f * u)
        val colW = listOf(0.40f * u, 0.40f * u)
        val label = sp(0.0236f * u)
        val line = sp(0.0463f * u)
        val big = 0.077f * u
        Box(Modifier.fillMaxSize().reveal(1)) {
            listOf("Top Artists" to s.topArtists.take(5).map { it.title }, "Top Songs" to s.topSongs.take(5).map { it.title })
                .forEachIndexed { c, (title, items) ->
                    Text(title, fontSize = label, color = ink, maxLines = 1, modifier = Modifier.baselineAt(colX[c], t + 0.873f * u, colW[c]))
                    items.forEachIndexed { i, name ->
                        Text(
                            "${i + 1} $name", fontSize = line, fontFamily = TitleFont, fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp, color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.baselineAt(colX[c], t + (0.944f + 0.0551f * i) * u, colW[c]),
                        )
                    }
                }
        }
        Box(Modifier.fillMaxSize().reveal(2)) {
            listOf(
                "Minutes Listened" to "%,d".format(s.minutes),
                "Top Genre" to (s.topGenres.firstOrNull()?.title?.replaceFirstChar { it.titlecase() } ?: "—"),
            ).forEachIndexed { c, (title, value) ->
                Text(title, fontSize = label, color = ink, maxLines = 1, modifier = Modifier.baselineAt(colX[c], t + 1.2845f * u, colW[c]))
                // A long value ("Heavy Metal", say) gets smaller to fit whole, rather than cut off.
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val face = TitleFont
                val fitted = remember(value, u) {
                    var px = big
                    while (px > big * 0.55f) {
                        val wide = measurer.measure(
                            value,
                            androidx.compose.ui.text.TextStyle(fontSize = sp(px), fontFamily = face, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp),
                            maxLines = 1, softWrap = false,
                        ).size.width
                        if (wide <= colW[c]) break
                        px *= 0.96f
                    }
                    px
                }
                Text(
                    value, fontSize = sp(fitted), fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp,
                    color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.baselineAt(colX[c], t + 1.385f * u, colW[c]),
                )
            }
        }
        Box(Modifier.fillMaxSize().reveal(3)) {
            // Floe's mark, as big as the card's logo.
            val logo = 0.095f * u
            Icon(
                painterResource(R.drawable.ic_floe_mark), contentDescription = null, tint = ink,
                modifier = Modifier.offset { IntOffset((left + 0.057f * u).roundToInt(), (t + 1.598f * u).roundToInt()) }.size(dp(logo)),
            )
            val text = "FLOE REWIND ${period.label.uppercase()}"
            // A long month ("FLOE REWIND SEPTEMBER 2026") gets smaller to fit whole, rather than cut off.
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val face = TitleFont
            val room = 0.748f * u
            val fitted = remember(text, u) {
                var px = 0.0524f * u
                while (px > 0.0524f * u * 0.6f) {
                    val wide = measurer.measure(
                        text,
                        androidx.compose.ui.text.TextStyle(fontSize = sp(px), fontFamily = face, fontWeight = FontWeight.ExtraBold),
                        maxLines = 1, softWrap = false,
                    ).size.width
                    if (wide <= room) break
                    px *= 0.96f
                }
                px
            }
            Text(
                text, fontSize = sp(fitted), fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, color = ink,
                maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                modifier = Modifier.baselineAt(left + 0.20f * u, t + 1.666f * u, 0.748f * u),
            )
        }
    }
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

// ---- Backgrounds ----

/**
 * The page's background, moving slowly. [seed] (the page's place) varies where things fall, so
 * pages with the same look still differ.
 */
@Composable
private fun Modifier.backdrop(look: Look, seed: Int = 0): Modifier {
    val t = rememberInfiniteTransition(label = "backdrop")
    val a = t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "drift")
    val f = t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "flow")
    val variant = Math.floorMod(seed, 4)
    // Kept inside its own box: the bands are wide, and would spill onto what's beside it.
    return clipToBounds().drawBehind {
        drawRect(look.base)
        val w = size.width
        val h = size.height
        when (look.backdrop) {
            Backdrop.RIBBONS -> when (variant) {
                // Top and bottom, as at the start.
                0 -> {
                    ribbon(h * 0.1f, -0.22f, h * 0.05f, a.value, look.colors)
                    ribbon(h * 0.9f, -0.12f, h * 0.04f, a.value + 2f, look.colors.reversed())
                }
                // One steep band from the top left, one across the foot.
                1 -> {
                    ribbon(h * 0.14f, -0.55f, h * 0.03f, a.value + 1f, look.colors)
                    ribbon(h * 0.94f, 0.18f, h * 0.05f, a.value + 3f, look.colors.reversed(), thick = 0.8f)
                }
                // Three thinner bands, the middle one faint, behind the words.
                2 -> {
                    ribbon(h * 0.06f, 0.1f, h * 0.03f, a.value, look.colors, thick = 0.6f)
                    ribbon(h * 0.5f, -0.35f, h * 0.06f, a.value + 1.5f, look.colors.map { it.copy(alpha = 0.35f) }, thick = 0.45f, glow = 0.35f)
                    ribbon(h * 0.95f, 0.1f, h * 0.03f, a.value + 3f, look.colors.reversed(), thick = 0.6f)
                }
                // A single big band sweeping down the right side.
                else -> {
                    ribbon(h * 0.2f, 0.9f, h * 0.03f, a.value + 0.5f, look.colors, thick = 1.15f)
                    ribbon(h * 0.98f, -0.1f, h * 0.02f, a.value + 2.5f, look.colors.reversed(), thick = 0.5f)
                }
            }
            Backdrop.RIPPLES -> when (variant) {
                1 -> ripples(Offset(-w * 0.1f, h * 0.5f), look.colors, f.value, flatX = 0.72f, flatY = 1.5f)
                    .also { ripples(Offset(w * 1.1f, h * 0.5f), look.colors, f.value, flatX = 0.72f, flatY = 1.5f) }
                2 -> ripples(Offset(w * 0.5f, h * 1.08f), look.colors, f.value, flatX = 1.3f, flatY = 1.0f, reachBy = 1.8f)
                else -> {
                    ripples(Offset(w / 2, -h * 0.04f), look.colors, f.value)
                    ripples(Offset(w / 2, h * 1.04f), look.colors, f.value)
                }
            }
            Backdrop.AURORA -> {
                fun blob(x: Float, y: Float, r: Float, c: Color, alpha: Float) {
                    val at = Offset(x, y)
                    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = alpha), Color.Transparent), center = at, radius = r), radius = r, center = at)
                }
                val rnd = Random(seed * 7 + 3)
                val spots = List(3) { Offset(rnd.nextFloat(), rnd.nextFloat()) }
                blob(w * (spots[0].x * 0.6f + 0.2f + 0.2f * cos(a.value)), h * (spots[0].y * 0.4f + 0.1f + 0.06f * sin(a.value * 2)), w * 1.0f, look.colors[0], 0.75f)
                blob(w * (spots[1].x * 0.5f + 0.5f + 0.1f * sin(a.value)), h * (spots[1].y * 0.3f + 0.6f + 0.06f * cos(a.value)), w * 0.9f, look.colors[1], 0.5f)
                blob(w * (spots[2].x * 0.3f + 0.1f * cos(a.value + 1f)), h * (spots[2].y * 0.5f + 0.35f), w * 0.8f, look.colors[2], 0.6f)
            }
            Backdrop.RAYS -> rays(look.colors, f.value, if (variant % 2 == 0) center else Offset(w / 2, h * 0.92f))
            Backdrop.SWIRL -> {
                swirl(if (variant % 2 == 0) Offset(w * 0.85f, -h * 0.06f) else Offset(w * 0.1f, -h * 0.04f), w * 1.25f, look, a.value * 57.3f)
                swirl(if (variant % 2 == 0) Offset(-w * 0.15f, h * 1.02f) else Offset(w * 0.95f, h * 1.04f), w * 0.85f, look, -a.value * 57.3f * 1.3f)
            }
            Backdrop.WAVES -> waves(look.colors, a.value, tilt = if (variant % 2 == 0) 0f else -0.25f)
            Backdrop.STRIPES -> stripes(look, f.value, angle = if (variant % 2 == 0) -32f else 28f)
            Backdrop.ORBS -> orbs(look.colors, a.value, seed)
            Backdrop.PRISM -> prism(look.colors, a.value, fromTop = variant % 2 == 1)
        }
        // Darker at the foot, so the buttons there stay clear.
        drawRect(Brush.verticalGradient(0.75f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f)))
    }
}

/** The summary card's oil-slick colours, round and round: red, maroon, near black, salmon, sky, blue, green, teal, black. */
private val SLICK = intArrayOf(0xFFD9473F.toInt(), 0xFF5A1E1E.toInt(), 0xFF1A1212.toInt(), 0xFFD07060.toInt(), 0xFF6FD3F0.toInt(), 0xFF3A7BE0.toInt(), 0xFF3EE07A.toInt(), 0xFF1F8F8A.toInt(), 0xFF141414.toInt())

private fun slickColour(at: Float): Int {
    val n = SLICK.size
    val x = ((at % n) + n) % n
    val i = x.toInt() % n
    var f = x - x.toInt()
    f = f * f * (3f - 2f * f)
    val a = SLICK[i]
    val b = SLICK[(i + 1) % n]
    fun ch(c: Int, shift: Int) = (c shr shift) and 0xFF
    fun mix(shift: Int) = (ch(a, shift) + (ch(b, shift) - ch(a, shift)) * f).roundToInt()
    return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}

/**
 * One frame of the oil-slick, [w]×[h] pixels: rings round [centre], each wobbled by a few waves
 * that drift with [flow], filled from the outside in so each shows as a band, its colour moving
 * outward along [SLICK] as [flow] grows. Neighbouring rings drift apart a little, so the bands
 * fold and pinch like oil on water.
 */
private fun slickFrame(w: Int, h: Int, centre: Offset, reach: Float, flow: Float): android.graphics.Bitmap {
    val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(SLICK.last())
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL }
    val path = android.graphics.Path()
    val rings = 110
    val step = reach / rings
    val points = 120
    val drift = flow / (2f * PI.toFloat()) * SLICK.size
    for (k in rings downTo 1) {
        val r0 = k * step
        path.reset()
        for (i in 0 until points) {
            val th = i / points.toFloat() * 2f * PI.toFloat()
            val r = r0 * (1f + 0.16f * sin(3f * th + flow + k * 0.035f) + 0.09f * sin(5f * th - flow * 0.7f + k * 0.06f) + 0.06f * sin(2f * th + flow * 0.4f - k * 0.05f))
            val x = centre.x + r * cos(th)
            val y = centre.y + r * sin(th) * 0.8f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        paint.color = slickColour(k / 3.2f + drift)
        canvas.drawPath(path, paint)
    }
    return bitmap
}

/** A tile of fine grain, light and dark specks, to repeat over the oil-slick as on the card. */
private fun grainTile(): androidx.compose.ui.graphics.ImageBitmap {
    val n = 128
    val random = Random(7)
    val pixels = IntArray(n * n) {
        val alpha = random.nextInt(0, 34)
        if (random.nextBoolean()) (alpha shl 24) or 0xFFFFFF else alpha shl 24
    }
    return android.graphics.Bitmap.createBitmap(pixels, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** A disc of colour turning round from [centre], hollowed out so only an iridescent rim shows. */
private fun DrawScope.swirl(centre: Offset, radius: Float, look: Look, degrees: Float) {
    val colors = look.colors + look.colors.first()
    turn(degrees, centre) { drawCircle(Brush.sweepGradient(colors, center = centre), radius, centre) }
    // Hollow it, softly, and soften its outer edge into the page.
    drawCircle(
        Brush.radialGradient(0f to look.base, 0.72f to look.base, 0.84f to look.base.copy(alpha = 0f), center = centre, radius = radius),
        radius, centre,
    )
    drawCircle(
        Brush.radialGradient(0.88f to Color.Transparent, 1f to look.base, center = centre, radius = radius * 1.04f),
        radius * 1.04f, centre,
    )
}

/** Contour lines flowing across the page, brighter toward the top and the foot. */
private fun DrawScope.waves(colors: List<Color>, phase: Float, tilt: Float) {
    val w = size.width
    val h = size.height
    val lines = 22
    for (k in 0 until lines) {
        val y0 = h * (k + 0.5f) / lines
        val away = kotlin.math.abs(y0 / h - 0.5f) * 2f
        val path = Path()
        var x = -20f
        path.moveTo(x, y0)
        while (x <= w + 20f) {
            x += 12f
            val y = y0 + tilt * (x - w / 2) + h * 0.025f * sin(x / w * 2f * PI.toFloat() * 1.3f + phase + k * 0.35f) + h * 0.012f * sin(x / w * 9f + phase * 2f)
            path.lineTo(x, y)
        }
        val c = colors[k % colors.size]
        drawPath(path, c.copy(alpha = 0.12f + 0.7f * away * away), style = Stroke((1.5f + 3f * away).dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Neon bars on a slant, sliding along, dimmed in the middle. */
private fun DrawScope.stripes(look: Look, flow: Float, angle: Float) {
    val w = size.width
    val h = size.height
    val bar = w * 0.09f
    turn(angle, center) {
        val step = bar * 2.2f
        var i = -14
        while (i < 26) {
            val x = i * step + flow * step
            val c = look.colors[Math.floorMod(i, look.colors.size)]
            drawRect(Brush.horizontalGradient(listOf(c.copy(alpha = 0.15f), c.copy(alpha = 0.75f), Color.White.copy(alpha = 0.45f), c.copy(alpha = 0.75f), c.copy(alpha = 0.15f)), startX = x, endX = x + bar), topLeft = Offset(x, -h), size = androidx.compose.ui.geometry.Size(bar, h * 3))
            i++
        }
    }
    drawRect(Brush.radialGradient(0f to look.base.copy(alpha = 0.92f), 0.55f to look.base.copy(alpha = 0.7f), 1f to Color.Transparent, center = center, radius = w * 0.95f))
}

/** Glowing spheres drifting about, lit from the top left. */
private fun DrawScope.orbs(colors: List<Color>, phase: Float, seed: Int) {
    val w = size.width
    val h = size.height
    for (i in 0 until 7) {
        val r = Random(seed * 31 + i * 17 + 5)
        val radius = w * (0.1f + r.nextFloat() * 0.22f)
        val c = colors[i % colors.size]
        val at = Offset(
            w * (r.nextFloat() * 1.1f - 0.05f) + w * 0.04f * sin(phase + i),
            h * (if (i % 2 == 0) r.nextFloat() * 0.3f else 0.7f + r.nextFloat() * 0.3f) + h * 0.02f * cos(phase * 1.5f + i),
        )
        drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.45f), Color.Transparent), center = at, radius = radius * 1.7f), radius * 1.7f, at)
        drawCircle(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.75f), 0.22f to c, 0.75f to c.copy(alpha = 0.75f), 1f to c.copy(alpha = 0.2f),
                center = at + Offset(-radius * 0.35f, -radius * 0.35f), radius = radius * 1.4f,
            ),
            radius, at,
        )
    }
}

/** Beams of light fanning out from the foot (or the top), shifting slowly. */
private fun DrawScope.prism(colors: List<Color>, phase: Float, fromTop: Boolean) {
    val w = size.width
    val h = size.height
    val pivot = if (fromTop) Offset(w / 2, -h * 0.08f) else Offset(w / 2, h * 1.08f)
    val beam = w * 0.2f
    val length = h * 1.4f
    for (i in 0 until 7) {
        val deg = -63f + i * 21f + 5f * sin(phase + i * 0.9f)
        val c = colors[i % colors.size]
        turn(if (fromTop) 180f + deg else deg, pivot) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, c.copy(alpha = 0.45f), Color.White.copy(alpha = 0.22f), c.copy(alpha = 0.45f), Color.Transparent), startX = pivot.x - beam / 2, endX = pivot.x + beam / 2),
                topLeft = Offset(pivot.x - beam / 2, pivot.y - length),
                size = androidx.compose.ui.geometry.Size(beam, length),
            )
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), center = pivot, radius = w * 0.6f), w * 0.6f, pivot)
}

/** A glowing band across the page, layer on layer from wide and faint to thin and bright. */
private fun DrawScope.ribbon(y0: Float, slope: Float, amp: Float, phase: Float, colors: List<Color>, thick: Float = 1f, glow: Float = 1f) {
    val w = size.width
    val path = Path()
    var x = -w * 0.15f
    var first = true
    while (x <= w * 1.15f) {
        val y = y0 + slope * (x - w / 2) + amp * sin(x / w * 2f * PI.toFloat() * 0.8f + phase)
        if (first) path.moveTo(x, y) else path.lineTo(x, y)
        first = false
        x += 10f
    }
    val widths = listOf(0.42f, 0.29f, 0.19f, 0.1f, 0.035f)
    val alphas = listOf(0.3f, 0.55f, 0.8f, 0.9f, 0.65f)
    widths.forEachIndexed { i, k ->
        val c = if (i == 4) Color.White else colors[i % colors.size]
        drawPath(path, c.copy(alpha = alphas[i] * glow * c.alpha), style = Stroke(w * k * thick, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Rings spreading out from [centre], flattened, fading towards the middle of the page. */
private fun DrawScope.ripples(centre: Offset, colors: List<Color>, flow: Float, flatX: Float = 1.5f, flatY: Float = 0.72f, reachBy: Float = 1.35f) {
    val ring = size.width * 0.17f
    val reach = size.width * reachBy
    scale(flatX, flatY, pivot = centre) {
        for (k in 0..9) {
            val r = (k + flow) * ring
            val fade = (1f - r / reach).coerceIn(0f, 1f)
            if (fade <= 0f) continue
            val c = colors[k % colors.size]
            drawCircle(c.copy(alpha = 0.35f * fade), r, centre, style = Stroke(ring * 0.9f))
            drawCircle(c.copy(alpha = 0.85f * fade), r, centre, style = Stroke(ring * 0.42f))
            drawCircle(Color.White.copy(alpha = 0.3f * fade), r, centre, style = Stroke(ring * 0.1f))
        }
    }
}

/** Streaks rushing out from the middle, like going back in time. */
private fun DrawScope.rays(colors: List<Color>, flow: Float, c: Offset) {
    val reach = size.maxDimension * 0.75f
    for (i in 0 until 34) {
        val r = Random(i * 53 + 11)
        val angle = r.nextFloat() * 2f * PI.toFloat()
        val d = (r.nextFloat() + flow * (0.6f + r.nextFloat() * 0.8f)) % 1f
        val start = d * d * reach
        val length = (0.04f + 0.22f * d) * reach
        val from = Offset(c.x + cos(angle) * start, c.y + sin(angle) * start)
        val to = Offset(c.x + cos(angle) * (start + length), c.y + sin(angle) * (start + length))
        val color = colors[i % colors.size]
        drawLine(
            Brush.linearGradient(listOf(color.copy(alpha = 0f), color.copy(alpha = 0.9f * d), Color.White.copy(alpha = 0.8f * d)), start = from, end = to),
            from, to, strokeWidth = (2f + 9f * d).dp.toPx(), cap = StrokeCap.Round,
        )
    }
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
