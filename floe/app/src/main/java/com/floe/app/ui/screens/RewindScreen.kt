package com.floe.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * One page of a Rewind: what it shows, in the colour of [cover]. A page that [waits] (the quiz)
 * doesn't move on by itself until it's answered; [confetti] falls behind the last one.
 */
private class Page(
    val key: String,
    val cover: String?,
    val waits: Boolean = false,
    val confetti: Boolean = false,
    val content: @Composable (ink: Color) -> Unit,
)

/** Whether the page is the one on screen, so its parts animate in (and again on coming back). */
private val LocalActive = compositionLocalOf { false }

/** Tells the pager the quiz has been answered. */
private val LocalAnswered = compositionLocalOf<() -> Unit> { {} }

/** How long a page stays before the next one comes, as in a story. */
private const val PAGE_MS = 9000f

/** Floe Rewind: a month or a year of listening, a page at a time, each one shareable as a picture. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RewindScreen(key: String) {
    val nav = LocalNav.current
    val plays = rememberPlays()
    val period = remember(key) { Period.parse(key) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        when {
            period == null -> Empty("No such Rewind", "")
            plays == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            else -> {
                // Worked out away from the screen's thread, so opening a Rewind never stutters.
                val worked = rememberWorked(plays, period) {
                    val stats = Stats.of(plays, period)
                    stats to (if (stats.isEmpty) null else Rewinds.facts(plays, period, stats))
                }
                val stats = worked?.first
                val facts = worked?.second
                when {
                    stats == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    stats.isEmpty || facts == null -> Empty("Nothing to look back on", "Nothing was played in ${period.label}.")
                    else -> Pages(period, stats, facts, plays)
                }
            }
        }
        IconButton(onClick = nav::back, modifier = Modifier.statusBarsPadding().padding(8.dp).align(Alignment.TopEnd)) {
            Icon(Icons.Rounded.Close, contentDescription = "Close Rewind", tint = Color.White)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pages(period: Period, s: StatsResult, f: RewindFacts, plays: List<Play>) {
    val app = LocalFloe.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages = remember(s, f) { pagesFor(period, s, f, plays) }
    val pager = rememberPagerState { pages.size }
    var answered by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    // Each page fills its segment and then turns, like a story; holding a finger down pauses it.
    LaunchedEffect(pager.currentPage) {
        progress = 0f
        var last = 0L
        while (progress < 1f) {
            val now = withFrameMillis { it }
            val step = if (last == 0L) 0L else now - last
            last = now
            val page = pages[pager.currentPage]
            if (!held && !pager.isScrollInProgress && !(page.waits && !answered)) {
                progress = (progress + step / PAGE_MS).coerceAtMost(1f)
            }
        }
        if (pager.currentPage < pages.lastIndex) pager.animateScrollToPage(pager.currentPage + 1)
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
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { pages[it].key }) { i ->
            val page = pages[i]
            val layer = rememberGraphicsLayer()
            val tint = coverTint(page.cover, Color(0xFF14262E), strength = 2.2f)
            val ink = contentOn(tint)
            CompositionLocalProvider(
                LocalActive provides (pager.settledPage == i),
                LocalAnswered provides { answered = true },
            ) {
                Box(Modifier.fillMaxSize()) {
                    // The part that's shared: background and page, without the buttons.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                            .blobs(tint),
                    ) {
                        if (page.confetti) Confetti(tint, Modifier.fillMaxSize())
                        Column(
                            Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(horizontal = 28.dp, vertical = 56.dp),
                        ) {
                            Text(
                                "FLOE REWIND · ${period.label.uppercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                letterSpacing = 2.sp,
                                color = ink.copy(alpha = 0.75f),
                            )
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) { page.content(ink) }
                        }
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val bitmap = layer.toImageBitmap().asAndroidBitmap()
                                    share(context, bitmap, "floe-rewind-${period.key}-${page.key}.png")
                                }.onFailure { app.say("Couldn't make the picture.") }
                            }
                        },
                        modifier = Modifier.navigationBarsPadding().padding(12.dp).align(Alignment.BottomEnd),
                    ) { Icon(Icons.Rounded.Share, contentDescription = "Share this page", tint = ink) }
                }
            }
        }
        // Where you are, as segments across the top; the current one fills as the page plays.
        Row(
            Modifier.statusBarsPadding().padding(start = 16.dp, end = 64.dp, top = 22.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            pages.indices.forEach { i ->
                val fill = when {
                    i < pager.currentPage -> 1f
                    i == pager.currentPage -> progress
                    else -> 0f
                }
                Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                    Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(Color.White.copy(alpha = 0.95f)))
                }
            }
        }
    }
}

private fun darker(c: Color) = Color(c.red * 0.45f, c.green * 0.45f, c.blue * 0.45f, 1f)

/** [c] turned [degrees] round the colour wheel, a little brighter. */
private fun shifted(c: Color, degrees: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees + 360f) % 360f
    hsv[1] = (hsv[1] * 1.2f).coerceIn(0.25f, 0.9f)
    hsv[2] = (hsv[2] * 1.25f).coerceIn(0.3f, 0.95f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** The page's background: its colour, with soft blobs of nearby colours drifting about. */
@Composable
private fun Modifier.blobs(tint: Color): Modifier {
    val t = rememberInfiniteTransition(label = "blobs")
    val a = t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(20000, easing = LinearEasing)), label = "drift")
    val deep = darker(tint)
    val one = shifted(tint, 35f)
    val two = shifted(tint, -40f)
    return drawBehind {
        drawRect(Brush.verticalGradient(listOf(tint, deep)))
        val w = size.width
        val h = size.height
        val angle = a.value
        fun blob(x: Float, y: Float, r: Float, c: Color, alpha: Float) {
            val centre = Offset(x, y)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = alpha), Color.Transparent), center = centre, radius = r), radius = r, center = centre)
        }
        blob(w * (0.15f + 0.2f * cos(angle)), h * (0.2f + 0.08f * sin(angle * 2)), w * 0.8f, one, 0.55f)
        blob(w * (0.9f + 0.12f * sin(angle)), h * (0.75f + 0.1f * cos(angle)), w * 0.9f, two, 0.5f)
        blob(w * (0.5f + 0.3f * sin(angle + 1.5f)), h * (0.5f + 0.15f * cos(angle * 3)), w * 0.5f, Color.White, 0.08f)
        // Two thin rings turning slowly, for a bit of shape.
        rotate(angle * 57.3f / 2f, Offset(w * 0.85f, h * 0.12f)) {
            drawCircle(Color.White.copy(alpha = 0.07f), radius = w * 0.35f, center = Offset(w * 0.85f, h * 0.12f), style = Stroke(1.5.dp.toPx()))
        }
        drawCircle(Color.White.copy(alpha = 0.05f), radius = w * (0.55f + 0.03f * sin(angle * 2)), center = Offset(w * 0.05f, h * 0.95f), style = Stroke(1.dp.toPx()))
    }
}

/** Overshoots a little and settles, for things that pop in. */
private val Overshoot = Easing { t -> val x = t - 1f; x * x * (2.7f * x + 1.7f) + 1f }

/** Fades and lifts in when the page comes on screen, after the parts [order] puts before it. */
@Composable
private fun Modifier.reveal(order: Int): Modifier {
    val active = LocalActive.current
    val p by animateFloatAsState(
        if (active) 1f else 0f,
        if (active) tween<Float>(650, delayMillis = 120 + order * 130, easing = FastOutSlowInEasing) else snap<Float>(),
        label = "reveal",
    )
    return graphicsLayer { alpha = p; translationY = (1f - p) * 36.dp.toPx() }
}

/** Grows in from smaller with a little bounce. */
@Composable
private fun Modifier.pop(order: Int = 1): Modifier {
    val active = LocalActive.current
    val p by animateFloatAsState(
        if (active) 1f else 0f,
        if (active) tween<Float>(700, delayMillis = 120 + order * 130, easing = Overshoot) else snap<Float>(),
        label = "pop",
    )
    return graphicsLayer { alpha = p.coerceIn(0f, 1f); scaleX = 0.55f + 0.45f * p; scaleY = 0.55f + 0.45f * p }
}

/** 0 to 1 once the page comes on screen, for things that grow. */
@Composable
private fun grow(delay: Int = 400, length: Int = 1300): Float {
    val active = LocalActive.current
    val p by animateFloatAsState(
        if (active) 1f else 0f,
        if (active) tween<Float>(length, delayMillis = delay, easing = FastOutSlowInEasing) else snap<Float>(),
        label = "grow",
    )
    return p
}

/** [target], counting up from nothing when the page comes on screen. */
@Composable
private fun countUp(target: Int, delay: Int = 300): Int {
    val active = LocalActive.current
    val v by animateIntAsState(
        if (active) target else 0,
        if (active) tween<Int>(1700, delayMillis = delay, easing = FastOutSlowInEasing) else snap<Int>(),
        label = "count",
    )
    return v
}

private suspend fun share(context: Context, bitmap: Bitmap, name: String) {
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

private fun dayLabel(d: LocalDate) =
    "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}"

private fun clockLabel(at: Long): String {
    val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    val h = t.hour % 12
    return "%d:%02d %s".format(if (h == 0) 12 else h, t.minute, if (t.hour < 12) "am" else "pm")
}

private fun pagesFor(period: Period, s: StatsResult, f: RewindFacts, plays: List<Play>): List<Page> = buildList {
    val year = period.kind == Period.Kind.YEAR
    val running = System.currentTimeMillis() < period.end
    val topArtist = s.topArtists.firstOrNull()
    val topSong = s.topSongs.firstOrNull()
    val topAlbum = s.topAlbums.firstOrNull()
    val span = if (year) "year" else "month"

    add(Page("intro", topAlbum?.coverArt) { ink ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Vinyl(topAlbum?.coverArt, Modifier.fillMaxWidth(0.72f).widthIn(max = 300.dp).pop(0))
            Spacer(Modifier.height(32.dp))
            Big(period.label, ink, size = 52, center = true, modifier = Modifier.reveal(2))
            Spacer(Modifier.height(12.dp))
            Line(
                if (running) "Your $span in music so far." else "Your $span in music.",
                ink, center = true, modifier = Modifier.reveal(3),
            )
            Spacer(Modifier.height(6.dp))
            Small("Swipe, or just watch. Hold to pause.", ink, center = true, modifier = Modifier.reveal(4))
        }
    })

    add(Page("time", s.topGenres.firstOrNull()?.coverArt ?: topAlbum?.coverArt) { ink ->
        Column {
            Line("You listened for", ink, modifier = Modifier.reveal(0))
            Big("%,d".format(countUp(s.minutes)), ink, size = 72, modifier = Modifier.reveal(1))
            Line("minutes", ink, modifier = Modifier.reveal(2))
            Spacer(Modifier.height(20.dp))
            val days = s.minutes / (60 * 24)
            Small(
                buildString {
                    append("${plural(s.plays, "play")} of ${plural(s.songCount, "song")} by ${plural(s.artistCount, "artist")}.")
                    if (days >= 1) append(" That's ${plural(days, "whole day")} of music.")
                    else if (s.minutes >= 60) append(" That's ${plural(s.minutes / 60, "hour")}.")
                },
                ink, modifier = Modifier.reveal(3),
            )
            if (f.activeDays > 1) {
                Spacer(Modifier.height(8.dp))
                Small("About ${plural(f.minutesPerActiveDay, "minute")} a day, on ${plural(f.activeDays, "day")} with music.", ink, modifier = Modifier.reveal(4))
            }
            f.previousMinutes?.let { before ->
                val change = ((s.minutes - before) * 100f / before).roundToInt()
                val last = if (year) "last year" else "last month"
                val soFar = if (running) " so far" else ""
                Spacer(Modifier.height(20.dp))
                Chip(
                    when {
                        change > 0 -> "▲ $change% more than $last$soFar"
                        change < 0 -> "▼ ${-change}% less than $last$soFar"
                        else -> "Just like $last"
                    },
                    ink, Modifier.pop(5),
                )
            }
        }
    })

    s.first?.let { first ->
        add(Page("first", first.coverArt) { ink ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Line("It all started with", ink, center = true, modifier = Modifier.reveal(0))
                Spacer(Modifier.height(24.dp))
                Cover(first.coverArt, null, Modifier.fillMaxWidth(0.62f).widthIn(max = 260.dp).aspectRatio(1f).pop(1), shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.height(24.dp))
                Big(first.title, ink, size = 34, center = true, modifier = Modifier.reveal(2))
                Small(first.artist, ink, center = true, modifier = Modifier.reveal(3))
                Spacer(Modifier.height(10.dp))
                val day = Instant.ofEpochMilli(first.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
                Chip("${dayLabel(day)}, ${clockLabel(first.startedAt)}", ink, Modifier.reveal(4))
            }
        })
    }

    if (topArtist != null && s.topArtists.size >= 3) {
        val options = s.topArtists.take(3).shuffled(Random(period.key.hashCode()))
        add(Page("quiz", s.topArtists[1].coverArt, waits = true) { ink -> Quiz(options, topArtist, ink) })
    }

    if (topArtist != null) {
        add(Page("artist", topArtist.coverArt) { ink ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Line("Your top artist", ink, modifier = Modifier.reveal(0))
                Spacer(Modifier.height(36.dp))
                Rings(ink, Modifier.fillMaxWidth(0.62f).widthIn(max = 260.dp).aspectRatio(1f)) {
                    Cover(topArtist.coverArt, null, Modifier.fillMaxSize().pop(1), shape = CircleShape)
                }
                Spacer(Modifier.height(36.dp))
                Big(topArtist.title, ink, center = true, modifier = Modifier.reveal(2))
                Small("${plural(countUp(topArtist.plays, 700), "play")} · ${hours(topArtist.minutes)}", ink, center = true, modifier = Modifier.reveal(3))
                if (topArtist.minutes > 0 && s.minutes > 0) {
                    Spacer(Modifier.height(10.dp))
                    Chip("${(topArtist.minutes * 100f / s.minutes).roundToInt()}% of everything you played", ink, Modifier.pop(4))
                }
            }
        })
        if (s.topArtists.size > 1) add(Page("artists", s.topArtists.getOrNull(1)?.coverArt) { ink -> TopFive("Your top artists", s.topArtists.take(5), ink, round = true) })
    }

    if (topSong != null) {
        add(Page("song", topSong.coverArt) { ink ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Line("Your top song", ink, modifier = Modifier.reveal(0))
                Spacer(Modifier.height(24.dp))
                Record(topSong.coverArt, Modifier.fillMaxWidth(0.6f).widthIn(max = 250.dp))
                Spacer(Modifier.height(24.dp))
                Big(topSong.title, ink, center = true, modifier = Modifier.reveal(2))
                Small("${topSong.subtitle} · played ${plural(countUp(topSong.plays, 700), "time")}", ink, center = true, modifier = Modifier.reveal(3))
            }
        })
    }

    f.onRepeat?.let { r ->
        add(Page("repeat", r.song.coverArt) { ink ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Line("On repeat", ink, modifier = Modifier.reveal(0))
                Spacer(Modifier.height(28.dp))
                Fanned(r.song.coverArt, Modifier.fillMaxWidth(0.5f).widthIn(max = 210.dp))
                Spacer(Modifier.height(36.dp))
                Big("${countUp(r.times, 500)} times", ink, size = 56, center = true, modifier = Modifier.reveal(2))
                Spacer(Modifier.height(8.dp))
                Small("You played ${r.song.title} by ${r.song.artist} ${r.times} times on ${dayLabel(r.date)}. Something about it, clearly.", ink, center = true, modifier = Modifier.reveal(3))
            }
        })
    }

    if (topSong != null && s.topSongs.size > 1) add(Page("songs", s.topSongs.getOrNull(1)?.coverArt) { ink -> TopFive("Your top songs", s.topSongs.take(5), ink) })

    if (topAlbum != null && topAlbum.plays >= 2) {
        add(Page("album", topAlbum.coverArt) { ink ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Line("The album you kept coming back to", ink, center = true, modifier = Modifier.reveal(0))
                Spacer(Modifier.height(24.dp))
                val tilt = grow(300, 900)
                Cover(
                    topAlbum.coverArt, null,
                    Modifier.fillMaxWidth(0.66f).widthIn(max = 270.dp).aspectRatio(1f).pop(1).graphicsLayer { rotationZ = -6f * (1f - tilt) + 2f * tilt },
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(24.dp))
                Big(topAlbum.title, ink, center = true, modifier = Modifier.reveal(2))
                Small("${topAlbum.subtitle} · ${plural(topAlbum.plays, "play")}", ink, center = true, modifier = Modifier.reveal(3))
            }
        })
    }

    f.deepDive?.let { (artist, songs) ->
        add(Page("deep", artist.coverArt) { ink ->
            Column {
                Line("Deep dive", ink, modifier = Modifier.reveal(0))
                Big("${countUp(songs, 400)} songs", ink, size = 64, modifier = Modifier.reveal(1))
                Small("by ${artist.title}. You didn't stop at the hits.", ink, modifier = Modifier.reveal(2))
                Spacer(Modifier.height(28.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // A little stack of record sleeves, one per ten songs, up to six.
                    repeat((songs / 10 + 1).coerceIn(1, 6)) { k ->
                        Cover(artist.coverArt, 64.dp, Modifier.padding(end = 0.dp).graphicsLayer { translationX = -k * 28.dp.toPx() }.pop(3 + k), shape = RoundedCornerShape(8.dp))
                    }
                }
            }
        })
    }

    if (s.topGenres.isNotEmpty()) {
        add(Page("genres", s.topGenres.first().coverArt) { ink ->
            Column {
                Line("Your sound", ink, modifier = Modifier.reveal(0))
                Big(s.topGenres.first().title, ink, modifier = Modifier.reveal(1))
                Spacer(Modifier.height(24.dp))
                GrowGenres(s.topGenres.take(5), ink)
            }
        })
    }

    add(Page("clock", s.topSongs.getOrNull(2)?.coverArt ?: topSong?.coverArt) { ink ->
        val (kind, about) = Stats.listenerKind(s.peakHour)
        Column {
            Line("You're a", ink, modifier = Modifier.reveal(0))
            Big(kind, ink, modifier = Modifier.reveal(1))
            Small("$about Most around ${hourLabel(s.peakHour)}.", ink, modifier = Modifier.reveal(2))
            Spacer(Modifier.height(24.dp))
            GrowBars(s.byHour, mapOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p"), ink, highlight = s.peakHour)
            Spacer(Modifier.height(20.dp))
            val busiest = s.byPart.indices.maxByOrNull { s.byPart[it] }
            if (busiest != null && s.byPart[busiest] > 0) {
                Small(
                    if (year) "Your biggest month was ${Month.of(busiest + 1).getDisplayName(TextStyle.FULL, Locale.getDefault())}, with ${hours(s.byPart[busiest])}."
                    else {
                        val day = Instant.ofEpochMilli(period.start).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(busiest.toLong())
                        "Your biggest day was ${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} the ${ordinal(day.dayOfMonth)}, with ${hours(s.byPart[busiest])}."
                    },
                    ink, modifier = Modifier.reveal(4),
                )
            }
        }
    })

    if (s.byWeekday.sum() > 0) {
        add(Page("week", topAlbum?.coverArt) { ink ->
            val busiest = s.byWeekday.indices.maxByOrNull { s.byWeekday[it] } ?: 0
            Column {
                Line("Your day for music", ink, modifier = Modifier.reveal(0))
                Big(weekdayName(busiest, TextStyle.FULL) + "s", ink, modifier = Modifier.reveal(1))
                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Donut(f.weekendShare, ink, Modifier.size(132.dp).pop(2))
                    Spacer(Modifier.width(20.dp))
                    Small(
                        when {
                            f.weekendShare >= 0.45f -> "Weekends are when the music really comes on."
                            f.weekendShare <= 0.2f -> "Mostly a weekday thing: music for getting through it."
                            else -> "Weekdays and weekends, much the same."
                        },
                        ink, modifier = Modifier.weight(1f).reveal(3),
                    )
                }
                Spacer(Modifier.height(24.dp))
                GrowBars(s.byWeekday, s.byWeekday.indices.associateWith { weekdayName(it).take(2) }, ink, highlight = busiest, height = 72)
            }
        })
    }

    f.session?.let { session ->
        add(Page("session", s.topSongs.getOrNull(3)?.coverArt ?: topArtist?.coverArt) { ink ->
            Column {
                Line("Your longest session", ink, modifier = Modifier.reveal(0))
                val m = countUp(session.minutes)
                Big(if (session.minutes >= 60) "${m / 60} hr ${m % 60} min" else "$m min", ink, size = 52, modifier = Modifier.reveal(1))
                Spacer(Modifier.height(12.dp))
                Small(
                    "On ${dayLabel(session.date)}, from around ${hourLabel(session.startHour)}: ${plural(session.songs, "song")} without a break.",
                    ink, modifier = Modifier.reveal(2),
                )
                Spacer(Modifier.height(28.dp))
                Wave(ink, Modifier.fillMaxWidth().height(56.dp).reveal(3))
            }
        })
    }

    f.lateNight?.let { late ->
        add(Page("late", late.coverArt) { ink ->
            Column {
                Line("Your latest night", ink, modifier = Modifier.reveal(0))
                Big(clockLabel(late.startedAt), ink, size = 64, modifier = Modifier.reveal(1))
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.reveal(2)) {
                    Cover(late.coverArt, 56.dp, shape = RoundedCornerShape(8.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(late.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(late.artist, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(16.dp))
                val day = Instant.ofEpochMilli(late.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
                Small("On ${dayLabel(day)}. Couldn't sleep, or didn't want to?", ink, modifier = Modifier.reveal(3))
                Spacer(Modifier.height(28.dp))
                Stars(ink, Modifier.fillMaxWidth().height(90.dp).reveal(4))
            }
        })
    }

    add(Page("style", s.topArtists.getOrNull(2)?.coverArt ?: topArtist?.coverArt) { ink ->
        val (name, about) = f.listenerStyle
        Column {
            Line("Your listening style", ink, modifier = Modifier.reveal(0))
            Big(name, ink, modifier = Modifier.reveal(1))
            Small(about, ink, modifier = Modifier.reveal(2))
            Spacer(Modifier.height(24.dp))
            Gauge(f.variety, "Loyalist", "Explorer", ink, Modifier.reveal(3))
            Spacer(Modifier.height(28.dp))
            val skipPct = (f.skipRate * 100).roundToInt()
            Small(
                when {
                    skipPct <= 5 -> "You skipped just $skipPct% of songs. Patient ears."
                    skipPct >= 40 -> "You skipped $skipPct% of songs. You know what you want."
                    else -> "You skipped $skipPct% of the songs that came on."
                },
                ink, modifier = Modifier.reveal(4),
            )
            f.mostSkipped?.let { (song, times) ->
                Spacer(Modifier.height(10.dp))
                Small("The one you couldn't sit through: ${song.title}, skipped ${plural(times, "time")}.", ink, modifier = Modifier.reveal(5))
            }
        }
    })

    if (s.newArtists.isNotEmpty() || s.longestStreak >= 2) {
        add(Page("new", s.newArtists.firstOrNull()?.coverArt ?: topArtist?.coverArt) { ink ->
            Column {
                if (s.newArtists.isNotEmpty()) {
                    Line("You found", ink, modifier = Modifier.reveal(0))
                    Big(plural(countUp(s.newArtists.size, 300), "new artist"), ink, modifier = Modifier.reveal(1))
                    Spacer(Modifier.height(12.dp))
                    s.newArtists.take(3).forEachIndexed { i, a ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp).reveal(2 + i)) {
                            Cover(a.coverArt, 44.dp, shape = CircleShape)
                            Spacer(Modifier.width(12.dp))
                            Text(a.title, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
                if (s.longestStreak >= 2) {
                    Line("Your longest streak", ink, modifier = Modifier.reveal(5))
                    Big(plural(s.longestStreak, "day") + " in a row", ink, modifier = Modifier.reveal(6))
                    Spacer(Modifier.height(14.dp))
                    StreakDots(s.longestStreak, ink)
                }
            }
        })
    }

    add(Page("summary", topArtist?.coverArt, confetti = true) { ink -> Summary(period, s, plays, ink) })
}

@Composable
private fun Summary(period: Period, s: StatsResult, plays: List<Play>, ink: Color) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val songs = remember(s, plays) { songsOf(s.topSongs.take(if (period.kind == Period.Kind.YEAR) 50 else 25), plays) }
    Column {
        Big("That was ${period.label}", ink, modifier = Modifier.reveal(0))
        Spacer(Modifier.height(20.dp))
        Row(Modifier.reveal(1)) {
            Column(Modifier.weight(1f)) {
                Label("Top artists", ink)
                s.topArtists.take(5).forEachIndexed { i, a -> Entry(i, a.title, ink) }
            }
            Column(Modifier.weight(1f)) {
                Label("Top songs", ink)
                s.topSongs.take(5).forEachIndexed { i, a -> Entry(i, a.title, ink) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.reveal(2)) {
            Column(Modifier.weight(1f)) { Label("Minutes", ink); Text("%,d".format(countUp(s.minutes, 500)), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink) }
            Column(Modifier.weight(1f)) { Label("Top genre", ink); Text(s.topGenres.firstOrNull()?.title ?: "—", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.reveal(3)) {
            Button(
                onClick = { app.player.play(songs, source = PlaySource("Floe Rewind", period.label)) },
                colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = contentOn(ink)),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Play top songs")
            }
            OutlinedButton(
                enabled = !saving,
                onClick = {
                    val api = app.api ?: return@OutlinedButton
                    saving = true
                    scope.launch {
                        runCatching { api.createPlaylist("Floe Rewind · ${period.label}", songs.map { it.id }) }
                            .onSuccess { id -> app.say("Saved as a playlist"); id?.let(nav::playlist) }
                            .onFailure { app.say(it.message ?: "Couldn't save it.") }
                        saving = false
                    }
                },
            ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp), tint = ink)
                Spacer(Modifier.width(6.dp))
                Text("Save", color = ink)
            }
        }
    }
}

/** Guess your top artist from three; the page waits for an answer. */
@Composable
private fun Quiz(options: List<Ranked>, answer: Ranked, ink: Color) {
    val answered = LocalAnswered.current
    var picked by remember { mutableStateOf<String?>(null) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Line("Quick quiz", ink, center = true, modifier = Modifier.reveal(0))
        Spacer(Modifier.height(6.dp))
        Big("Who was your top artist?", ink, size = 34, center = true, modifier = Modifier.reveal(1))
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            options.forEachIndexed { i, o ->
                val shown = picked != null
                val right = o.key == answer.key
                val scale by animateFloatAsState(if (!shown) 1f else if (right) 1.12f else 0.86f, tween<Float>(450, easing = Overshoot), label = "scale")
                val fade by animateFloatAsState(if (shown && !right) 0.4f else 1f, label = "fade")
                Column(
                    Modifier
                        .weight(1f)
                        .pop(2 + i)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = picked == null) { picked = o.key; answered() }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = fade }
                            .then(if (shown && right) Modifier.border(3.dp, ink, CircleShape).padding(6.dp) else Modifier),
                    ) { Cover(o.coverArt, null, Modifier.fillMaxSize(), shape = CircleShape) }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        o.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        color = ink.copy(alpha = fade), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(
            when (picked) {
                null -> "Tap one to guess"
                answer.key -> "Spot on. You know yourself."
                else -> "Not quite! Swipe to see."
            },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ink,
            textAlign = TextAlign.Center, modifier = Modifier.reveal(5),
        )
    }
}

@Composable
private fun TopFive(title: String, items: List<Ranked>, ink: Color, round: Boolean = false) {
    Column {
        Line(title, ink, modifier = Modifier.reveal(0))
        Spacer(Modifier.height(16.dp))
        val most = items.maxOfOrNull { it.plays }?.coerceAtLeast(1) ?: 1
        val g = grow(600, 1200)
        items.forEachIndexed { i, r ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 7.dp).reveal(1 + i)) {
                Text("${i + 1}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.width(32.dp))
                Cover(r.coverArt, 56.dp, shape = if (round) CircleShape else RoundedCornerShape(8.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(r.subtitle, plural(r.plays, "play")).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(5.dp))
                    // How it measures up to number one.
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(ink.copy(alpha = 0.15f))) {
                        Box(Modifier.fillMaxWidth((r.plays.toFloat() / most * g).coerceIn(0f, 1f)).fillMaxHeight().background(ink.copy(alpha = 0.85f)))
                    }
                }
            }
        }
    }
}

/** A record with [cover] as its label, turning. */
@Composable
private fun Vinyl(cover: String?, modifier: Modifier = Modifier, spinning: Boolean = true) {
    val t = rememberInfiniteTransition(label = "vinyl")
    val angle = t.animateFloat(0f, 360f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "turn")
    Box(
        modifier
            .aspectRatio(1f)
            .drawBehind {
                val r = size.minDimension / 2
                drawCircle(Color(0xFF101010), r)
                for (k in 0..7) drawCircle(Color.White.copy(alpha = 0.05f + (k % 2) * 0.03f), r * (0.5f + k * 0.065f), style = Stroke(1.dp.toPx()))
                // A sheen that stays put while the record turns under it.
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent), center = center),
                    startAngle = -70f, sweepAngle = 50f, useCenter = true,
                )
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.1f), Color.Transparent), center = center),
                    startAngle = 110f, sweepAngle = 50f, useCenter = true,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize(0.42f).graphicsLayer { if (spinning) rotationZ = angle.value },
            contentAlignment = Alignment.Center,
        ) {
            Cover(cover, null, Modifier.fillMaxSize(), shape = CircleShape)
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF101010)))
        }
    }
}

/** The song's sleeve, with its record sliding out to the side. */
@Composable
private fun Record(cover: String?, modifier: Modifier) {
    val slide = grow(500, 1100)
    Box(modifier.aspectRatio(1f).graphicsLayer { translationX = -size.width * 0.18f * slide }) {
        Vinyl(cover, Modifier.fillMaxSize().graphicsLayer { translationX = size.width * 0.36f * slide })
        Cover(cover, null, Modifier.fillMaxSize().pop(1), shape = RoundedCornerShape(6.dp))
    }
}

/** Three copies of a cover fanning out, for a song played over and over. */
@Composable
private fun Fanned(cover: String?, modifier: Modifier) {
    val spread = grow(450, 900)
    Box(modifier.aspectRatio(1f)) {
        listOf(-1, 1, 0).forEach { k ->
            Cover(
                cover, null,
                Modifier.fillMaxSize().pop(1).graphicsLayer {
                    rotationZ = k * 12f * spread
                    translationX = k * size.width * 0.22f * spread
                    alpha = if (k == 0) 1f else 0.75f
                },
                shape = RoundedCornerShape(10.dp),
            )
        }
    }
}

/** Rings spreading out from behind [content], like sound. */
@Composable
private fun Rings(ink: Color, modifier: Modifier, content: @Composable () -> Unit) {
    val t = rememberInfiniteTransition(label = "rings")
    val p = t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "spread")
    Box(
        modifier.drawBehind {
            val r = size.minDimension / 2
            for (k in 0..2) {
                val f = (p.value + k / 3f) % 1f
                drawCircle(ink.copy(alpha = 0.4f * (1f - f)), radius = r * (1f + 0.5f * f), style = Stroke(2.dp.toPx()))
            }
        },
    ) { content() }
}

/** A sound wave rolling along, for a long session. */
@Composable
private fun Wave(ink: Color, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "wave")
    val phase = t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "phase")
    Canvas(modifier) {
        val bars = 36
        val gap = size.width / bars
        for (i in 0 until bars) {
            val h = (0.25f + 0.75f * ((sin(i * 0.55f + phase.value) + 1f) / 2f) * ((sin(i * 0.21f - phase.value * 0.5f) + 1.4f) / 2.4f)) * size.height
            val x = i * gap + gap / 2
            drawLine(ink.copy(alpha = 0.85f), Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), strokeWidth = gap * 0.45f, cap = StrokeCap.Round)
        }
    }
}

/** A few stars twinkling, for the late nights. */
@Composable
private fun Stars(ink: Color, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "stars")
    val p = t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "twinkle")
    val stars = remember { List(22) { Triple(Random(it * 7 + 1).nextFloat(), Random(it * 13 + 5).nextFloat(), Random(it * 29 + 3).nextFloat()) } }
    Canvas(modifier) {
        stars.forEachIndexed { i, (x, y, z) ->
            val a = 0.25f + 0.75f * ((sin(p.value + z * 6.28f) + 1f) / 2f)
            drawCircle(ink.copy(alpha = a), radius = (1.2f + z * 2.4f).dp.toPx(), center = Offset(x * size.width, y * size.height))
            if (i % 5 == 0) {
                val c = Offset(x * size.width, y * size.height)
                val l = (4f + z * 4f).dp.toPx() * a
                drawLine(ink.copy(alpha = a * 0.7f), c.copy(x = c.x - l), c.copy(x = c.x + l), 1.dp.toPx())
                drawLine(ink.copy(alpha = a * 0.7f), c.copy(y = c.y - l), c.copy(y = c.y + l), 1.dp.toPx())
            }
        }
    }
}

/** How much of a ring [share] fills, with the share in its middle. */
@Composable
private fun Donut(share: Float, ink: Color, modifier: Modifier) {
    val g = grow(500, 1300)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 14.dp.toPx()
            val inset = w / 2
            val arc = Size(size.width - w, size.height - w)
            drawArc(ink.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            drawArc(ink, -90f, 360f * share * g, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(share * 100 * g).roundToInt()}%", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = ink)
            Text("weekends", style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.75f))
        }
    }
}

/** A line from [left] to [right] with a marker sliding to [value]. */
@Composable
private fun Gauge(value: Float, left: String, right: String, ink: Color, modifier: Modifier) {
    val g = grow(700, 1400)
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .drawBehind {
                    val y = size.height / 2
                    drawLine(ink.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), 6.dp.toPx(), StrokeCap.Round)
                    val x = (0.5f + (value.coerceIn(0f, 1f) - 0.5f) * g) * size.width
                    drawLine(ink, Offset(size.width / 2, y), Offset(x, y), 6.dp.toPx(), StrokeCap.Round)
                    drawCircle(ink, 12.dp.toPx(), Offset(x.coerceIn(12.dp.toPx(), size.width - 12.dp.toPx()), y))
                },
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(left, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
            Text(right, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.75f))
        }
    }
}

/** A dot per day of the streak, lighting up one after another. */
@Composable
private fun StreakDots(days: Int, ink: Color) {
    val n = days.coerceAtMost(31)
    val g = grow(900, 1500)
    Canvas(Modifier.fillMaxWidth().height((((n - 1) / 10 + 1) * 22).dp)) {
        val step = 22.dp.toPx()
        for (i in 0 until n) {
            val lit = g * n > i
            drawCircle(
                if (lit) ink else ink.copy(alpha = 0.2f),
                radius = if (lit) 7.dp.toPx() else 5.dp.toPx(),
                center = Offset(i % 10 * step + step / 2, i / 10 * step + step / 2),
            )
        }
    }
}

/** Bars that rise in a wave from left to right. */
@Composable
private fun GrowBars(values: List<Int>, labels: Map<Int, String>, ink: Color, highlight: Int? = null, height: Int = 96) {
    val g = grow(450, 1400)
    val most = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    val n = values.size.coerceAtLeast(1)
    Column {
        Row(Modifier.fillMaxWidth().height(height.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            values.forEachIndexed { i, v ->
                val local = ((g * 1.6f) - i.toFloat() / n * 0.6f).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(((v.toFloat() / most) * local).coerceAtLeast(0.02f))
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (highlight == null || highlight == i) ink else ink.copy(alpha = 0.4f)),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            values.indices.forEach { i ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    labels[i]?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.7f), maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

/** Genre bars that fill one after another. */
@Composable
private fun GrowGenres(genres: List<Ranked>, ink: Color) {
    val g = grow(500, 1500)
    val most = genres.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        genres.forEachIndexed { i, genre ->
            val local = ((g * 1.5f) - i * 0.12f).coerceIn(0f, 1f)
            Column(Modifier.reveal(2 + i)) {
                Row {
                    Text(genre.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(hours(genre.minutes), style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.7f))
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(ink.copy(alpha = 0.15f))) {
                    Box(Modifier.fillMaxWidth(genre.minutes.toFloat() / most * local).fillMaxHeight().clip(CircleShape).background(ink))
                }
            }
        }
    }
}

/** Paper bits falling, for the end. */
@Composable
private fun Confetti(tint: Color, modifier: Modifier) {
    if (!LocalActive.current) return
    val t = rememberInfiniteTransition(label = "confetti")
    val time = t.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "fall")
    val colors = remember(tint) { listOf(Color.White, shifted(tint, 60f), shifted(tint, 180f), shifted(tint, -60f), Color(0xFFFFD54F)) }
    val bits = remember { List(70) { i -> Random(i * 31 + 7).let { r -> FloatArray(6) { r.nextFloat() } } } }
    Canvas(modifier) {
        bits.forEachIndexed { i, b ->
            val fall = (b[0] + time.value * (0.8f + b[1] * 0.9f)) % 1f
            val x = b[2] * size.width + sin((time.value * 6f + b[3]) * 6.28f) * 18.dp.toPx()
            val y = fall * (size.height + 40.dp.toPx()) - 20.dp.toPx()
            val w = (5f + b[4] * 6f).dp.toPx()
            rotate(time.value * 720f * (b[5] - 0.5f) + b[3] * 360f, Offset(x, y)) {
                drawRect(colors[i % colors.size].copy(alpha = 0.85f), topLeft = Offset(x - w / 2, y - w / 4), size = Size(w, w / 2))
            }
        }
    }
}

@Composable
private fun Chip(text: String, ink: Color, modifier: Modifier = Modifier) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.SemiBold,
    color = ink,
    modifier = modifier.clip(CircleShape).background(ink.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 8.dp),
)

@Composable
private fun Big(text: String, ink: Color, size: Int = 40, center: Boolean = false, modifier: Modifier = Modifier) = Text(
    text,
    fontSize = size.sp,
    lineHeight = (size * 1.1).sp,
    fontFamily = TitleFont,
    fontWeight = TitleWeight,
    color = ink,
    maxLines = 3,
    overflow = TextOverflow.Ellipsis,
    textAlign = if (center) TextAlign.Center else TextAlign.Start,
    modifier = modifier,
)

@Composable
private fun Line(text: String, ink: Color, center: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.titleLarge, color = ink.copy(alpha = 0.85f), textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = modifier)

@Composable
private fun Small(text: String, ink: Color, center: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = ink.copy(alpha = 0.8f), textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = modifier)

@Composable
private fun Label(text: String, ink: Color) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, letterSpacing = 1.5.sp, color = ink.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 4.dp))

@Composable
private fun Entry(i: Int, text: String, ink: Color) =
    Text("${i + 1}  $text", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp))

private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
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
