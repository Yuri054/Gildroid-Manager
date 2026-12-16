package com.floe.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MicExternalOn
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.api.AlbumList
import com.floe.app.api.Artist
import com.floe.app.api.Song
import com.floe.app.data.Period
import com.floe.app.data.Play
import com.floe.app.data.Stats
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.ArtistCard
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.FloeIcons
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.QuickTile
import com.floe.app.ui.components.quickTileHeight
import com.floe.app.ui.components.shelf
import com.floe.app.ui.components.shelfCardWidth
import com.floe.app.ui.components.shelfTitleStyle
import com.floe.app.ui.components.plural
import com.floe.app.ui.components.fadingEdges
import com.floe.app.ui.theme.TitleFont
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

// Home's Rewind tab, after Spotify's Wrapped tab, measured from it: a grid of shortcuts, the big
// card that opens the year, then shelves made from your listening. Every colour below was read
// off Spotify's tab; the art is Floe's own.

/** The ripples, from their sides in to their middles: violet, blue, cyan, then green and a pale cream. */
private val RippleViolet = Color(0xFF5B42D0)
private val RippleBlue = Color(0xFF6B7FE0)
private val RippleCyan = Color(0xFF8FD3E8)
private val RippleGreen = Color(0xFF8DB52A)
private val RippleCream = Color(0xFFF2E8A8)

/** The big card's words, and its base under a fine grain: a neutral dark, not a purple. */
private val CardInk = Color(0xFFA0A0F8)
private val CardSubInk = Color(0xFFA0A0E8)
private val CardBase = Color(0xFF1E1E1E)

/** The tiles' art: a near-black square, and the icons' three inks. */
private val TileBase = Color(0xFF141414)
private val Lavender = Color(0xFFA0A0F0)
private val Coral = Color(0xFFF09088)
private val Lime = Color(0xFFC8E870)

/** The card's rim, going round from its right side: it glows in these and turns. */
private val RimColors = listOf(
    Color(0xFF3E3778), Color(0xFF88C8EC), Color(0xFF2A3036), Color(0xFF5A8A88), Color(0xFFE6B75D),
    Color(0xFFA2DFE2), Color(0xFF577011), Color(0xFF3A4A12), Color(0xFF3E3778),
)
private val RimArgb = RimColors.map { it.toArgb() }.toIntArray()

/** "4 listens" on the top songs page. */
private val ListensInk = Color(0xFFF8988F)

/** The chip's ring and, chosen, its fill. */
private val ChipColors = listOf(Color(0xFF8A7CF0), Color(0xFF9CC85A), Color(0xFFF2C14E), Color(0xFF86B4F5), Color(0xFF8A7CF0))

/** A fine film grain, as over Spotify's Wrapped art: random light and dark specks, faint, tiled. */
private val grain: ImageBitmap by lazy {
    val n = 128
    val rnd = java.util.Random(7)
    val px = IntArray(n * n) {
        val a = rnd.nextInt(30)
        val v = if (rnd.nextBoolean()) 255 else 0
        (a shl 24) or (v shl 16) or (v shl 8) or v
    }
    android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun DrawScope.drawGrain() = drawRect(ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated)))

/** Softens what's drawn in a layer, on Android 12 and up (older phones draw it as it is). */
private fun Modifier.soften(radius: androidx.compose.ui.unit.Dp) = graphicsLayer {
    val r = radius.toPx()
    renderEffect = BlurEffect(r, r, TileMode.Clamp)
}

/** Which year Home's Rewind tab is about: this year once it has a Rewind, else the latest that does; null before any. */
@Composable
fun rememberRewindYear(): Int? {
    val plays = rememberPlays() ?: return null
    val now = LocalDate.now().year
    return rememberWorked(plays, now) {
        val years = Stats.rewinds(plays).filter { it.kind == Period.Kind.YEAR }.map { it.key.toInt() }
        if (now in years) now else years.maxOrNull()
    }
}

/**
 * The Rewind chip on Home, as Spotify's Wrapped chip: unchosen, a grey pill ringed in the
 * Rewind colours, the ring slowly turning; chosen, filled with them, drifting, the word dark.
 */
@Composable
fun RewindChip(selected: Boolean, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "rewind-chip")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "turn")
    val drift by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "drift")
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(CircleShape)
            .drawBehind {
                if (selected) {
                    drawRect(Color(0xFFA79CF5))
                    fun blob(x: Float, y: Float, c: Color) {
                        val at = Offset(size.width * x, size.height * y)
                        val r = size.height * 1.1f
                        drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), at, r), r, at)
                    }
                    blob(0.15f + 0.08f * sin(drift), 0.2f, Color(0xFFF5C04A))
                    blob(0.5f + 0.1f * sin(drift + 2f), 0.9f, Color(0xFF8A6CF0))
                    blob(0.62f + 0.08f * sin(drift + 4f), 0.1f, Color(0xFFF2C66A))
                    blob(0.92f - 0.06f * sin(drift + 1f), 0.4f, Color(0xFF86B4F5))
                } else {
                    drawRect(scheme.surfaceContainerHighest)
                    val stroke = 1.dp.toPx()
                    // A ring in the Rewind colours, turning round the pill.
                    val brush = Brush.sweepGradient(ChipColors.rotated(turn), center)
                    drawRoundRect(
                        brush,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                        style = Stroke(stroke),
                    )
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Text(
            "Rewind",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color(0xFF121212) else scheme.onSurface,
        )
    }
}

/** The colours shifted round by [degrees], so a sweep through them seems to turn. */
private fun List<Color>.rotated(degrees: Float): List<Color> {
    val shift = ((degrees / 360f) * (size - 1)).toInt().mod(size - 1)
    val ring = dropLast(1)
    val turned = ring.drop(shift) + ring.take(shift)
    return turned + turned.first()
}

/** A shortcut on the tab: its name, its art, where it goes. */
private class Shortcut(val title: String, val art: @Composable () -> Unit, val onClick: () -> Unit)

/** What the tab shows, worked out from the play log. */
private class TabData(
    val year: Int,
    val months: List<Period>,
    val lastYear: Boolean,
    val topArtists: List<Artist>,
    val topCover: String?,
)

/** Home's Rewind tab. */
@Composable
fun RewindTab(year: Int, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val plays = rememberPlays()
    val data = if (plays != null) rememberWorked(plays, year) {
        val periods = Stats.rewinds(plays)
        val stats = Stats.of(plays, Period.year(year), top = 12)
        TabData(
            year = year,
            months = periods.filter { it.kind == Period.Kind.MONTH && it.key.startsWith("$year-") },
            lastYear = periods.any { it.kind == Period.Kind.YEAR && it.key == (year - 1).toString() },
            topArtists = stats.topArtists.mapNotNull { r -> r.id?.let { Artist(it, r.title, coverArt = r.coverArt) } },
            topCover = stats.topSongs.firstOrNull()?.coverArt,
        )
    } else null
    val side = quickTileHeight()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
        if (data == null) return@LazyColumn
        item(key = "rw-grid") {
            val tiles = buildList {
                add(Shortcut("Your Rewind", { YearTileArt(year, side) }) { nav.rewind(year.toString()) })
                data.months.firstOrNull()?.let { m ->
                    add(Shortcut("${monthOf(m)} Rewind", { IconTileArt(Icons.Outlined.CalendarMonth, Lavender, side, 1) }) { nav.rewind(m.key) })
                }
                add(Shortcut("Your Top Songs $year", { TopSongsArt(year, Modifier.size(side)) }) { nav.topSongs("$year") })
                add(Shortcut("Your Discoveries", { IconTileArt(Icons.Outlined.Explore, Lime, side, 2) }) { nav.topSongs("$year/discoveries") })
                add(Shortcut("$year in Music", { IconTileArt(FloeIcons.TwoNotes, Lavender, side, 3) }) { nav.stats() })
                add(Shortcut("Your Timeline", { IconTileArt(Icons.Outlined.Timeline, Coral, side, 4) }) { nav.topSongs("$year/timeline") })
                if (data.lastYear) add(Shortcut("${year - 1} Rewind", { IconTileArt(Icons.Outlined.History, Lime, side, 5) }) { nav.rewind((year - 1).toString()) })
                add(Shortcut("Your Deep Cuts", { IconTileArt(Icons.Outlined.MicExternalOn, Coral, side, 6) }) { nav.topSongs("$year/deep") })
            }.let { if (it.size % 2 == 1) it.dropLast(1) else it }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { t -> QuickTile(t.title, t.onClick, Modifier.weight(1f)) { t.art() } }
                    }
                }
            }
        }
        // 24dp under the grid, as on Spotify.
        item(key = "rw-hero") { RewindHero(year, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) { nav.rewind(year.toString()) } }
        shelf("rw-made", "Made for you") {
            item(key = "rw-top") {
                MadeCard("The songs you played most this year.", { nav.topSongs("$year") }) { TopSongsArt(year, Modifier.fillMaxSize()) }
            }
            item(key = "rw-found") {
                MadeCard("The new songs you found this year.", { nav.topSongs("$year/discoveries") }) { WordArt("Your Discoveries", "$year", Modifier.fillMaxSize(), Color(0xFF1F3A2A)) }
            }
            if (data.lastYear) item(key = "rw-last") {
                MadeCard("Your favourites from last year.", { nav.topSongs("${year - 1}") }) { TopSongsArt(year - 1, Modifier.fillMaxSize()) }
            }
        }
        if (data.months.isNotEmpty()) shelf("rw-months", "Your $year, month by month") {
            items(data.months, key = { "rw-m-" + it.key }) { m ->
                StoryCard(monthOf(m), "Your ${monthOf(m)} Rewind", m.key.hashCode()) { nav.rewind(m.key) }
            }
        }
        if (data.topArtists.size >= 2) shelf("rw-artists", "Your top artists of $year") {
            items(data.topArtists, key = { "rw-a-" + it.id }) { ArtistCard(it, width = shelfCardWidth()) }
        }
        shelf("rw-more", "More from your $year", { nav.albums(AlbumList.FREQUENT.type) }) {
            item(key = "rw-stats") { StoryCard("Stats", "Minutes, hours and days of $year", 7) { nav.stats() } }
            item(key = "rw-rewind") { StoryCard("Rewind", "Your $year, a page at a time", 3) { nav.rewind(year.toString()) } }
            item(key = "rw-most") { StoryCard("Most played", "The albums you came back to", 11) { nav.albums(AlbumList.FREQUENT.type) } }
        }
    }
}

private fun monthOf(p: Period): String = runCatching {
    YearMonth.parse(p.key).month.getDisplayName(TextStyle.FULL, Locale.getDefault())
}.getOrDefault(p.label)

/**
 * The big card, measured from Spotify's Wrapped card: 204dp tall, 12dp corners, a neutral dark
 * base under a fine grain. Soft ripples rise and spread from the middle, top and foot, fading out
 * to the sides; the words sit between them (the title's middle 66dp down, the subtitle's 95dp),
 * a white "Let's go" (78x32dp) 24dp off the foot; the rim glows in turning colours.
 */
@Composable
fun RewindHero(year: Int, modifier: Modifier = Modifier, onGo: () -> Unit) {
    val t = rememberInfiniteTransition(label = "rewind-hero")
    val flow by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "flow")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "turn")
    val density = LocalDensity.current
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.fillMaxWidth().height(204.dp).clip(shape).clickable(onClick = onGo)) {
        Box(
            Modifier.matchParentSize().soften(5.dp).drawBehind {
                drawRect(CardBase)
                val gap = 17.dp.toPx()
                val x = size.width / 2
                ripples(Offset(x, 52.dp.toPx()), down = false, from = 20.dp.toPx(), to = 82.dp.toPx(), gap = gap, flow = flow)
                ripples(Offset(x, 108.dp.toPx()), down = true, from = 12.dp.toPx(), to = 114.dp.toPx(), gap = gap, flow = flow)
            },
        )
        Box(
            Modifier.matchParentSize().drawBehind {
                drawGrain()
                // The rim: a 2dp line in the turning colours, with a faint glow inside it.
                val cx = size.width / 2
                val cy = size.height / 2
                val sweep = android.graphics.SweepGradient(cx, cy, RimArgb, null)
                sweep.setLocalMatrix(android.graphics.Matrix().apply { setRotate(turn, cx, cy) })
                val rim = ShaderBrush(sweep)
                val corner = 12.dp.toPx()
                for ((w, a) in listOf(6.dp.toPx() to 0.22f, 2.dp.toPx() to 1f)) {
                    drawRoundRect(
                        rim,
                        topLeft = Offset(w / 2, w / 2),
                        size = Size(size.width - w, size.height - w),
                        cornerRadius = CornerRadius(corner - w / 2),
                        alpha = a,
                        style = Stroke(w),
                    )
                }
            },
        )
        Column(Modifier.fillMaxWidth().padding(top = 54.dp, start = 8.dp, end = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Spotify's is an ultra-wide, heavy face, low and long; Floe's title face, stretched,
            // comes close. Sized in dp so a large font setting can't push it off the card.
            Text(
                "Your $year Rewind",
                fontSize = with(density) { 19.dp.toSp() },
                lineHeight = with(density) { 24.dp.toSp() },
                fontFamily = TitleFont,
                fontWeight = FontWeight.Black,
                letterSpacing = with(density) { (-0.2).dp.toSp() },
                style = MaterialTheme.typography.titleLarge.copy(textGeometricTransform = TextGeometricTransform(scaleX = 1.9f)),
                color = CardInk,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(7.dp))
            Text("Dive into your year in listening.", fontSize = 14.sp, lineHeight = 20.sp, color = CardSubInk, textAlign = TextAlign.Center, maxLines = 1)
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .size(78.dp, 32.dp)
                .clip(CircleShape)
                .background(Color.White)
                .clickable(onClick = onGo),
            contentAlignment = Alignment.Center,
        ) { Text("Let's go", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.Black, maxLines = 1) }
    }
}

/**
 * One group of the Wrapped ripples: rings round [centre], [flat] times wider than tall, [gap]
 * apart, flowing out from [from] to [to] as [flow] goes 0 to 1. Only their lower halves ([down])
 * or upper ones are drawn, and only near the middle: each ring runs violet at its ends, through
 * blue and cyan, to green (or, the outermost, a pale cream) where it crosses the middle.
 */
private fun DrawScope.ripples(centre: Offset, down: Boolean, from: Float, to: Float, gap: Float, flow: Float, flat: Float = 2f, alpha: Float = 1f) {
    val mid = if (down) 0.25f else 0.75f
    fun at(deg: Float) = mid + deg / 360f
    var k = 0
    while (true) {
        val r = from + gap * (k + flow)
        if (r > to) break
        k++
        // Rings fade in as they leave the middle and out as they reach the end.
        val fade = minOf((r - from) / gap, (to - r) / gap, 1f).coerceIn(0f, 1f) * alpha
        if (fade <= 0f) continue
        val out = ((r - from) / (to - from)).coerceIn(0f, 1f)
        val core = if (out < 0.5f) lerp(RippleCyan, RippleGreen, out * 2) else lerp(RippleGreen, RippleCream, (out - 0.5f) * 2)
        val brush = Brush.sweepGradient(
            0f to Color.Transparent,
            at(-75f) to Color.Transparent,
            at(-60f) to RippleViolet,
            at(-42f) to RippleBlue,
            at(-22f) to RippleCyan,
            at(0f) to core,
            at(22f) to RippleCyan,
            at(42f) to RippleBlue,
            at(60f) to RippleViolet,
            at(75f) to Color.Transparent,
            1f to Color.Transparent,
            center = centre,
        )
        val topLeft = Offset(centre.x - r * flat, centre.y - r)
        val oval = Size(2 * r * flat, 2 * r)
        // A wide faint stroke under narrower bright ones, so each band is soft at its edges.
        for ((w, a) in listOf(1f to 0.2f, 0.62f to 0.45f, 0.3f to 0.9f)) {
            drawArc(brush, if (down) 0f else 180f, 180f, false, topLeft, oval, alpha = a * fade, style = Stroke(gap * w))
        }
    }
}

/** A tongue of colour lapping in from one edge of a tile: [edge] 0 top, 1 right, 2 foot, 3 left. */
private class Tongue(val edge: Int, val at: Float, val reach: Float, val spread: Float, val colors: List<Color>)

private val CoolTongue = listOf(RippleViolet, RippleBlue, RippleCyan, RippleGreen)
private val WarmTongue = listOf(Color(0xFFD0403C), Color(0xFFF2C14E), RippleGreen, RippleCyan)
private val SeaTongue = listOf(Color(0xFF52A8FF), Color(0xFF0CC48E), Color(0xFF77DFFC), Color(0xFFC8F4FF))

/**
 * Draws [t]: wavy bands, the first colour reaching furthest in, each next one a little less
 * far, bulging in round [Tongue.at] along the edge and thinning out either side.
 */
private fun DrawScope.tongue(t: Tongue) {
    val w = size.width
    val h = size.height
    rotate(t.edge * 90f, pivot = center) {
        t.colors.forEachIndexed { i, c ->
            val depth = t.reach * h * (1f - i.toFloat() / t.colors.size)
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(-w * 0.2f, -h * 0.2f)
                var x = -w * 0.2f
                while (x <= w * 1.2f) {
                    val d = (x / w - t.at) / t.spread
                    val wobble = 1f + 0.2f * sin(x / w * 9f + i * 1.3f + t.at * 7f)
                    lineTo(x, depth * kotlin.math.exp(-d * d) * wobble)
                    x += w / 24f
                }
                lineTo(w * 1.2f, -h * 0.2f)
                close()
            }
            drawPath(path, c)
        }
    }
}

/** Two tongues for a tile, picked by [seed]: one from the top, one from another edge. */
private fun tonguesFor(seed: Int): List<Tongue> {
    val sets = listOf(CoolTongue, WarmTongue, CoolTongue.reversed(), SeaTongue)
    return listOf(
        Tongue(0, 0.3f + 0.13f * (seed % 4), 0.26f, 0.38f, sets[seed % sets.size]),
        Tongue(1 + seed % 3, 0.2f + 0.15f * (seed % 3), 0.22f, 0.3f, sets[(seed + 1) % sets.size]),
    )
}

/** A tile's art, as Spotify's Wrapped tiles: near-black, colour lapping in from the edges, grain over it. */
@Composable
private fun LiquidArt(modifier: Modifier, tongues: List<Tongue>, under: DrawScope.() -> Unit = {}, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Box(modifier.clipToBounds()) {
        Box(
            Modifier.matchParentSize().soften(1.5.dp).drawBehind {
                drawRect(TileBase)
                under()
                tongues.forEach { tongue(it) }
            },
        )
        Box(Modifier.matchParentSize().drawBehind { drawGrain() }, contentAlignment = Alignment.Center, content = content)
    }
}

/** A shortcut's art: Spotify's Wrapped tiles, an outlined [icon] in the middle, [tint]ed. */
@Composable
private fun IconTileArt(icon: ImageVector, tint: Color, side: androidx.compose.ui.unit.Dp, seed: Int) {
    LiquidArt(Modifier.size(side).clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp)), tonguesFor(seed)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(side * 0.46f))
    }
}

/** "Your Rewind"'s art: small ripples above and below, the year between, slanted, in bands of the ripples' colours. */
@Composable
private fun YearTileArt(year: Int, side: androidx.compose.ui.unit.Dp) {
    val density = LocalDensity.current
    LiquidArt(
        Modifier.size(side).clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp)),
        emptyList(),
        under = {
            val h = size.height
            ripples(Offset(size.width / 2, h * 0.4f), down = false, from = h * 0.2f, to = h * 0.62f, gap = h * 0.12f, flow = 0.4f, flat = 1.6f)
            ripples(Offset(size.width / 2, h * 0.6f), down = true, from = h * 0.2f, to = h * 0.62f, gap = h * 0.12f, flow = 0.4f, flat = 1.6f)
        },
    ) {
        Text(
            "$year",
            fontSize = with(density) { (side * 0.3f).toSp() },
            fontFamily = TitleFont,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.titleLarge.copy(
                brush = Brush.verticalGradient(
                    0f to Color(0xFFF8C060), 0.38f to Color(0xFFF8C060), 0.5f to Color(0xFF7A9A1E),
                    0.6f to Color(0xFFDDEFF0), 0.75f to Color(0xFF7A8CF0), 1f to Color(0xFF6A5AE0),
                ),
                textGeometricTransform = TextGeometricTransform(scaleX = 0.95f, skewX = -0.22f),
            ),
        )
    }
}

/**
 * The Top Songs cover, as Spotify's: "Your Top Songs" in coral on a dark top glowing red at its
 * corners; colour washing up from the foot behind a tall, slanted, dark year. Sized from the
 * cover's width (not fixed sp), so the year's four digits fit at any size and font setting.
 */
@Composable
fun TopSongsArt(year: Int, modifier: Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val w = maxWidth
        val density = LocalDensity.current
        fun wide(of: Float) = with(density) { (w * of).toSp() }
        LiquidArt(
            Modifier.fillMaxSize(),
            listOf(Tongue(2, 0.5f, 0.55f, 0.9f, SeaTongue), Tongue(2, 0.15f, 0.42f, 0.3f, listOf(Color(0xFF0CC48E), Color(0xFF52A8FF)))),
            under = {
                drawRect(Color(0xFF212121))
                for (x in listOf(0f, size.width)) {
                    val at = Offset(x, 0f)
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFA05F5D), Color(0x00A05F5D)), at, size.width * 0.4f), size.width * 0.4f, at)
                }
            },
        ) {
            Text(
                "Your Top\nSongs",
                fontSize = wide(0.15f),
                lineHeight = wide(0.135f),
                fontFamily = TitleFont,
                fontWeight = FontWeight.Black,
                color = Color(0xFFF4A097),
                textAlign = TextAlign.Center,
                maxLines = 2,
                softWrap = false,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = w * 0.16f),
            )
            Text(
                "$year",
                fontSize = wide(0.42f),
                lineHeight = wide(0.42f),
                fontFamily = TitleFont,
                fontWeight = FontWeight.Black,
                letterSpacing = wide(-0.01f),
                color = Color(0xFF262626),
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.titleLarge.copy(textGeometricTransform = TextGeometricTransform(scaleX = 0.8f, skewX = -0.2f)),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = w * 0.02f),
            )
        }
    }
}

/** A cover of words: [title] over a big [big], on [base] with the Wrapped ripples rising from the foot. */
@Composable
private fun WordArt(title: String, big: String, modifier: Modifier, base: Color) {
    Box(modifier.clipToBounds()) {
        Box(
            Modifier.matchParentSize().soften(3.dp).drawBehind {
                drawRect(base)
                val h = size.height
                ripples(Offset(size.width / 2, h * 0.55f), down = true, from = h * 0.08f, to = h * 0.5f, gap = h * 0.09f, flow = 0.3f, flat = 1.6f)
            },
        )
        Box(Modifier.matchParentSize().drawBehind { drawGrain() })
        Text(
            title,
            fontSize = 22.sp,
            lineHeight = 22.sp,
            fontFamily = TitleFont,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFD7F25B),
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp, start = 8.dp, end = 8.dp),
        )
        Text(
            big,
            fontSize = 44.sp,
            fontFamily = TitleFont,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(Alignment.Center).padding(top = 24.dp),
        )
    }
}

/** A "Made for you" card: 143dp square art, then a grey line about it, as on Spotify's tab. */
@Composable
private fun MadeCard(caption: String, onClick: () -> Unit, art: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 8.dp)
            .width(143.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(6.dp))) { art() }
        Text(
            caption,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** A tall card, as Spotify's editors' stories: Wrapped ripples falling from the top behind a [label], a line under it. */
@Composable
private fun StoryCard(label: String, caption: String, seed: Int, onClick: () -> Unit) {
    val bases = listOf(Color(0xFF2A1F5C), Color(0xFF173B33), Color(0xFF4A1C2C), Color(0xFF1B2D52), Color(0xFF3B3216))
    val base = bases[Math.floorMod(seed, bases.size)]
    Column(
        Modifier
            .padding(horizontal = 8.dp)
            .width(118.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(118f / 177f)
                .clip(RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.matchParentSize().soften(3.dp).drawBehind {
                    drawRect(base)
                    val h = size.height
                    ripples(Offset(size.width / 2, h * 0.42f), down = false, from = h * 0.06f, to = h * 0.5f, gap = h * 0.07f, flow = 0.5f, flat = 1.3f)
                },
            )
            Box(Modifier.matchParentSize().drawBehind { drawGrain() })
            Text(
                label,
                fontSize = 18.sp,
                lineHeight = 19.sp,
                fontFamily = TitleFont,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        Text(
            caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

// ---- Your Top Songs ----

/** The top songs page's views, as Spotify's chips: notes on each, songs found that year, month by month, and deep cuts. */
private enum class SongsView(val key: String, val label: String) {
    NOTES("", "Notes"), DISCOVERIES("discoveries", "Discoveries"), TIMELINE("timeline", "Timeline"), DEEP("deep", "Deep cuts")
}

/** A song on the page: how often it played, a note about it, and the month it starts, on the timeline. */
private class Noted(val song: Song, val listens: Int, val note: String?, val header: String? = null)

private fun Play.toSong() = Song(songId, title, artist, artistId, album, albumId, coverArt, durationSec, genre = genre, tagGenre = tagGenre)

private fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

private fun monthDay(d: LocalDate) = d.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + d.dayOfMonth

private fun songsFor(all: List<Play>, year: Int, view: SongsView, zone: ZoneId = ZoneId.systemDefault()): List<Noted> {
    val period = Period.year(year, zone)
    val inYear = all.filter { it.counted && it.startedAt >= period.start && it.startedAt < period.end }
    if (inYear.isEmpty()) return emptyList()
    val bySong = inYear.groupBy { it.songId }
    val total = inYear.size
    val byArtist = inYear.groupingBy { it.artist }.eachCount()
    val heardBefore = all.asSequence().filter { it.counted && it.startedAt < period.start }.map { it.songId }.toHashSet()
    fun pct(artist: String) = (byArtist[artist] ?: 0) * 100 / total
    fun peakDay(ps: List<Play>) = ps.groupingBy { dayOf(it.startedAt, zone) }.eachCount().maxByOrNull { it.value }!!
    fun peakMonth(ps: List<Play>) = ps.groupingBy { dayOf(it.startedAt, zone).month }.eachCount().maxByOrNull { it.value }!!.key
    val ranked = bySong.values.sortedWith(compareByDescending<List<Play>> { it.size }.thenBy { it.minOf { p -> p.startedAt } })
    fun latest(ps: List<Play>) = ps.maxBy { it.startedAt }
    return when (view) {
        SongsView.NOTES -> ranked.take(100).mapIndexed { i, ps ->
            val p = latest(ps)
            val first = dayOf(ps.minOf { it.startedAt }, zone)
            val (day, onDay) = peakDay(ps)
            val note = when (i % 4) {
                0 -> "In $year, you first listened to this song on ${monthDay(first)}."
                1 -> if (pct(p.artist) >= 1) "This artist made up ${pct(p.artist)}% of your listening in $year." else "In $year, you first listened to this song on ${monthDay(first)}."
                2 -> if (onDay > 1) "You listened to this song the most on ${monthDay(day)}." else "You played this ${ps.size} times in $year."
                else -> peakMonth(ps).getDisplayName(TextStyle.FULL, Locale.getDefault()) + " was when you played this the most."
            }
            Noted(p.toSong(), ps.size, note)
        }
        SongsView.DISCOVERIES -> ranked.filter { it.first().songId !in heardBefore }.take(100).map { ps ->
            Noted(latest(ps).toSong(), ps.size, "You found this song on ${monthDay(dayOf(ps.minOf { it.startedAt }, zone))}.")
        }
        SongsView.TIMELINE -> {
            // Each month's three most played songs, each song once, in the month it peaked.
            val taken = HashSet<String>()
            inYear.groupBy { dayOf(it.startedAt, zone).month }.toSortedMap().flatMap { (month, ps) ->
                val name = month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                ps.groupBy { it.songId }.values.sortedByDescending { it.size }
                    .filter { taken.add(it.first().songId) }.take(3)
                    .mapIndexed { i, s -> Noted(latest(s).toSong(), bySong[s.first().songId]?.size ?: s.size, "You played this ${plural(s.size, "time")} in $name.", if (i == 0) name else null) }
            }
        }
        SongsView.DEEP -> {
            val topArtists = byArtist.entries.sortedByDescending { it.value }.take(10).map { it.key }.toSet()
            ranked.filter { it.size >= 2 && latest(it).artist !in topArtists }.take(50).map { ps ->
                val p = latest(ps)
                val share = pct(p.artist)
                Noted(p.toSong(), ps.size, (if (share < 1) "Less than 1%" else "Only $share%") + " of your listening was this artist, but you came back to this song ${plural(ps.size, "time")}.")
            }
        }
    }
}

/** "3h 20min", as Spotify writes a playlist's length. */
private fun lengthOf(songs: List<Song>): String {
    val min = songs.sumOf { it.duration } / 60
    return if (min >= 60) "${min / 60}h ${min % 60}min" else "${min}min"
}

/** Your Top Songs of a year, as Spotify's playlist of them: [key] is "2026" or "2026/discoveries". */
@Composable
fun TopSongsScreen(key: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val year = key.substringBefore('/').toIntOrNull() ?: LocalDate.now().year
    var view by rememberSaveable(key) { mutableStateOf(SongsView.entries.firstOrNull { it.key == key.substringAfter('/', "") } ?: SongsView.NOTES) }
    val plays = rememberPlays()
    val songs = if (plays != null) rememberWorked(plays, year, view) { songsFor(plays, year, view) } else null
    val chosen by app.settings.displayName.collectAsState()
    val user = chosen.ifEmpty { app.settings.server.value?.user.orEmpty() }
    val list = rememberLazyListState()
    val pastHeader by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 600 } }
    val title = "Your Top Songs $year"
    val source = PlaySource("Playlist", title)
    fun playFrom(i: Int, shuffle: Boolean = false) {
        val s = songs ?: return
        app.player.play(s.map { it.song }, start = i, shuffle = shuffle, source = source)
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
            item(key = "head") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xFF4A2A5C), MaterialTheme.colorScheme.surface)))
                        .statusBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 120.dp),
                ) {
                    TopSongsArt(year, Modifier.size(64.dp).clip(RoundedCornerShape(2.dp)))
                    Spacer(Modifier.height(16.dp))
                    Text(title, fontSize = 40.sp, lineHeight = 42.sp, fontFamily = TitleFont, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp, color = Color.White)
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(com.floe.app.R.drawable.ic_floe_mark),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            buildAnnotatedString {
                                append("Made for ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) { append(user.ifEmpty { "you" }) }
                                songs?.let { append(" • " + lengthOf(it.map { n -> n.song })) }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { playFrom(0, shuffle = true) }) {
                            Icon(FloeIcons.Shuffle, contentDescription = "Shuffle", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { playFrom(0) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(32.dp)) }
                    }
                }
            }
            item(key = "chips") {
                val chipScroll = rememberScrollState()
                Row(
                    Modifier.fillMaxWidth().fadingEdges(chipScroll, start = 13.dp, end = 13.dp).horizontalScroll(chipScroll).padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SongsView.entries.forEach { v ->
                        val on = v == view
                        Row(
                            Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(if (on) Color.White else MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable { view = v }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (v == SongsView.NOTES) {
                                Icon(Icons.Outlined.StickyNote2, contentDescription = null, tint = if (on) Color.Black else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(v.label, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) Color.Black else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            when {
                songs == null -> {}
                songs.isEmpty() -> item(key = "none") {
                    com.floe.app.ui.components.Empty(
                        "Nothing here yet",
                        if (view == SongsView.DISCOVERIES) "Songs you hear for the first time in $year show up here." else "Play some music in $year and it'll show up here.",
                    )
                }
                else -> notedRows(songs) { playFrom(it) }
            }
        }
        // The bar: a back arrow, and the title once the big one has scrolled away.
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (pastHeader) Color(0xFF3A2348) else Color.Transparent)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White) }
            if (pastHeader) Text("Your Top Songs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            if (pastHeader) Spacer(Modifier.width(48.dp))
        }
    }
}

private fun LazyListScope.notedRows(songs: List<Noted>, play: (Int) -> Unit) {
    itemsIndexed(songs, key = { i, n -> "s$i-" + n.song.id }) { i, n ->
        Column {
            n.header?.let { Text(it, style = shelfTitleStyle(), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) }
            Row(
                Modifier.fillMaxWidth().clickable { play(i) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(n.song.coverArt, 48.dp, shape = RoundedCornerShape(2.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(n.song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = ListensInk, fontWeight = FontWeight.Bold)) { append(plural(n.listens, "listen")) }
                            append(" • " + n.song.artist)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            n.note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB4B4B4),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 6.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF282828))
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                )
            }
        }
    }
}
