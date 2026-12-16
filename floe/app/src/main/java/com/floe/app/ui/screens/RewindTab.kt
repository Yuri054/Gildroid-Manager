package com.floe.app.ui.screens

import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.material.icons.outlined.MusicNote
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Rect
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

/**
 * The glows' colours, read off Spotify's Wrapped card: a violet halo, a blue ring, an olive core,
 * and at the heart of the biggest a pale cyan or gold.
 */
private val GlowViolet = Color(0xFF5B45D6)
private val GlowBlue = Color(0xFF6E8EF0)
private val GlowGreen = Color(0xFF7C9A30)
private val GlowCyan = Color(0xFFB8E6F0)
private val GlowGold = Color(0xFFF4D98A)

/** The big card's words: a soft lavender, the subtitle a shade warmer. */
private val CardInk = Color(0xFF9C9CF0)
private val CardSubInk = Color(0xFFA49CEC)
private val CardBase = Color(0xFF1F1E22)

/** The shortcuts' dark square, and the three inks Spotify's icons come in. */
private val TileBase = Color(0xFF141414)
private val InkLavender = Color(0xFFA69CF5)
private val InkSalmon = Color(0xFFF4908A)
private val InkLime = Color(0xFFC8EE78)

/** "4 listens" on the top songs page. */
private val ListensInk = Color(0xFFF8988F)

/** The chip's ring and, chosen, its fill. */
private val ChipColors = listOf(Color(0xFF8A7CF0), Color(0xFF9CC85A), Color(0xFFF2C14E), Color(0xFF86B4F5), Color(0xFF8A7CF0))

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
            .padding(horizontal = 16.dp, vertical = 7.dp),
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
                    add(Shortcut("${monthOf(m)} Rewind", { IconTileArt(Icons.Outlined.CalendarMonth, InkLime, side, seed = 1) }) { nav.rewind(m.key) })
                }
                add(Shortcut("Your Top Songs $year", { TopSongsArt(year, Modifier.size(side)) }) { nav.topSongs("$year") })
                add(Shortcut("Your Discoveries", { IconTileArt(Icons.Outlined.Explore, InkLavender, side, seed = 2) }) { nav.topSongs("$year/discoveries") })
                add(Shortcut("$year in Music", { IconTileArt(Icons.Outlined.MusicNote, InkLavender, side, seed = 3) }) { nav.stats() })
                add(Shortcut("Your Timeline", { IconTileArt(Icons.Outlined.Timeline, InkSalmon, side, seed = 4) }) { nav.topSongs("$year/timeline") })
                if (data.lastYear) add(Shortcut("${year - 1} Rewind", { IconTileArt(Icons.Outlined.History, InkLime, side, seed = 5) }) { nav.rewind((year - 1).toString()) })
                add(Shortcut("Your Deep Cuts", { IconTileArt(Icons.Outlined.MicExternalOn, InkSalmon, side, seed = 6) }) { nav.topSongs("$year/deep") })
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
 * The big card, as Spotify's Wrapped card: "Your 2026 Rewind" between two stacks of soft glowing
 * crescents, small ones falling from the top and wider ones rising from the foot, on a dark
 * card washed violet at the edges, with a fine grain over it. Measured from Spotify's: 204dp
 * tall, the title's middle 63dp down, the subtitle's 95dp, a white "Let's go" 23dp off the foot.
 */
@Composable
fun RewindHero(year: Int, modifier: Modifier = Modifier, onGo: () -> Unit) {
    val t = rememberInfiniteTransition(label = "rewind-hero")
    // The crescents breathe, each a little after the one before.
    val breathe by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(4800, easing = LinearEasing)), label = "breathe")
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(204.dp)
            .clip(shape)
            .drawBehind {
                drawRect(CardBase)
                val w = size.width
                val h = size.height
                val cx = w / 2
                fun b(i: Int) = 1f + 0.04f * sin(breathe - i * 0.7f)
                // The violet wash, strongest in the foot's corners and along the top.
                softOval(Offset(cx, h * 1.25f), w * 0.85f, h * 0.65f, 1f, GlowViolet.copy(alpha = 0.6f))
                softOval(Offset(cx, -h * 0.12f), w * 0.45f, h * 0.22f, 1f, GlowViolet.copy(alpha = 0.5f))
                // The foot's crescents, widening downwards, the last with a gold heart.
                crescent(cx, h * 0.66f, w * 0.12f * b(0), h * 0.08f, h * 0.05f, listOf(GlowViolet, GlowBlue, GlowGreen))
                crescent(cx, h * 0.77f, w * 0.2f * b(1), h * 0.12f, h * 0.07f, listOf(GlowViolet, GlowBlue, GlowGreen))
                crescent(cx, h * 0.88f, w * 0.3f * b(2), h * 0.16f, h * 0.08f, listOf(GlowViolet, GlowBlue, GlowGreen, GlowCyan))
                crescent(cx, h * 1.0f, w * 0.44f * b(3), h * 0.2f, h * 0.1f, listOf(GlowViolet, GlowBlue, GlowGreen, GlowGold))
                // The top's, narrowing towards the title.
                crescent(cx, h * 0.04f, w * 0.26f * b(3), h * 0.08f, h * 0.06f, listOf(GlowViolet, GlowBlue))
                crescent(cx, h * 0.14f, w * 0.14f * b(2), h * 0.08f, h * 0.06f, listOf(GlowViolet, GlowBlue, GlowGreen, GlowCyan))
                crescent(cx, h * 0.23f, w * 0.07f * b(1), h * 0.05f, h * 0.035f, listOf(GlowViolet, GlowBlue))
                grain()
            }
            .border(1.dp, Color(0xFF2A2A2A), shape)
            .clickable(onClick = onGo),
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 48.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Your $year Rewind",
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontFamily = TitleFont,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp,
                // Spotify's is a wide face; Figtree, stretched, comes close.
                style = MaterialTheme.typography.titleLarge.copy(textGeometricTransform = TextGeometricTransform(scaleX = 1.2f)),
                color = CardInk,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text("Dive into your year in listening.", fontSize = 15.sp, color = CardSubInk, textAlign = TextAlign.Center)
        }
        Text(
            "Let's go",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 23.dp)
                .clip(CircleShape)
                .background(Color.White)
                .clickable(onClick = onGo)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

/**
 * An oval [rx] by [ry] round [centre], solid in the middle and fading to nothing over its outer
 * [soft] part (0 to 1), so it looks blurred.
 */
private fun DrawScope.softOval(centre: Offset, rx: Float, ry: Float, soft: Float, color: Color, blend: BlendMode = BlendMode.SrcOver) {
    if (rx <= 0f || ry <= 0f) return
    scale(rx / ry, 1f, pivot = centre) {
        drawCircle(
            Brush.radialGradient(0f to color, (1f - soft).coerceIn(0f, 0.999f) to color, 1f to color.copy(alpha = 0f), center = centre, radius = ry),
            radius = ry,
            center = centre,
            blendMode = blend,
        )
    }
}

/**
 * A soft glowing crescent, like Spotify's: the [edge] of an oval [rx] by [ry] centred on [cx],
 * [thick] deep at its middle and tapering to its tips. It bows downwards, its lowest point at
 * [edge], or upwards when [up]. Each of [colors], outermost first, is a smaller, thinner crescent
 * along the middle of the one before, so it glows from a violet halo to a bright core.
 */
private fun DrawScope.crescent(cx: Float, edge: Float, rx: Float, ry: Float, thick: Float, colors: List<Color>, up: Boolean = false, soft: Float = 0.38f) {
    val sg = if (up) -1f else 1f
    colors.forEachIndexed { k, c ->
        val f = 1f - 0.12f * k
        val rxk = rx * f
        val ryk = ry * f
        val tk = thick * (1f - 0.2f * k)
        val lowest = edge - sg * (thick - tk) / 2f
        val centre = Offset(cx, lowest - sg * ryk)
        val cut = Offset(cx, centre.y - sg * tk)
        // Each in its own layer, so the oval that cuts it doesn't cut what's under it.
        val bounds = Rect(cx - rxk, minOf(centre.y, cut.y) - ryk, cx + rxk, maxOf(centre.y, cut.y) + ryk)
        drawContext.canvas.saveLayer(bounds, Paint())
        softOval(centre, rxk, ryk, soft, c)
        softOval(cut, rxk, ryk, soft, Color.Black, BlendMode.DstOut)
        drawContext.canvas.restore()
    }
}

/** A fine grain, as over Spotify's Wrapped art: specks, some light, some dark, so it lightens nothing overall. */
private val Grain: ImageBitmap by lazy {
    val n = 128
    val r = java.util.Random(26)
    val px = IntArray(n * n) {
        val v = if (r.nextBoolean()) 255 else 0
        android.graphics.Color.argb(r.nextInt(256), v, v, v)
    }
    android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun DrawScope.grain(alpha: Float = 0.09f) {
    drawRect(ShaderBrush(ImageShader(Grain, TileMode.Repeated, TileMode.Repeated)), alpha = alpha)
}

/**
 * A shortcut's art, as Spotify's Wrapped shortcuts: a dark square, glows washing in from its top
 * and foot, and an outlined [icon] in one of the three inks. [seed] turns the glows so no two
 * tiles match.
 */
@Composable
private fun IconTileArt(icon: ImageVector, tint: Color, side: Dp, seed: Int) {
    Box(
        Modifier
            .size(side)
            .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
            .drawBehind { tileGlows(seed) },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(side * 0.44f)) }
}

/** The shortcuts' background: dark, a crescent falling from the top and one rising from the foot, tilted by [seed]. */
private fun DrawScope.tileGlows(seed: Int) {
    drawRect(TileBase)
    val w = size.width
    val h = size.height
    val tilt = listOf(-14f, 10f, -6f, 16f, -18f, 6f, 12f)[Math.floorMod(seed, 7)]
    val shift = listOf(0.5f, 0.36f, 0.62f, 0.44f, 0.58f, 0.4f, 0.52f)[Math.floorMod(seed * 3, 7)]
    rotate(tilt, Offset(w / 2, h / 2)) {
        softOval(Offset(w * shift, -h * 0.05f), w * 0.7f, h * 0.18f, 1f, GlowViolet.copy(alpha = 0.55f))
        crescent(w * shift, h * 0.1f, w * 0.55f, h * 0.14f, h * 0.1f, listOf(GlowViolet, GlowBlue, GlowGreen, GlowGold))
        softOval(Offset(w * (1f - shift), h * 1.05f), w * 0.7f, h * 0.18f, 1f, GlowViolet.copy(alpha = 0.55f))
        crescent(w * (1f - shift), h * 0.92f, w * 0.5f, h * 0.12f, h * 0.08f, listOf(GlowViolet, GlowBlue, GlowCyan), up = true)
    }
    grain()
}

/** "Your Rewind"'s art: the year, wide and slanting, striped gold to violet, between the glows. */
@Composable
private fun YearTileArt(year: Int, side: Dp) {
    Box(
        Modifier.size(side).drawBehind {
            drawRect(TileBase)
            val w = size.width
            val h = size.height
            crescent(w / 2, h * 0.08f, w * 0.42f, h * 0.12f, h * 0.08f, listOf(GlowViolet, GlowBlue, GlowGreen))
            crescent(w / 2, h * 0.24f, w * 0.24f, h * 0.06f, h * 0.05f, listOf(GlowViolet, GlowBlue, GlowGreen))
            crescent(w / 2, h * 0.76f, w * 0.24f, h * 0.06f, h * 0.05f, listOf(GlowViolet, GlowBlue, GlowGreen), up = true)
            crescent(w / 2, h * 0.92f, w * 0.42f, h * 0.12f, h * 0.08f, listOf(GlowViolet, GlowBlue, GlowGreen, GlowCyan), up = true)
            grain()
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$year",
            fontSize = with(LocalDensity.current) { (side * 0.27f).toSp() },
            fontFamily = TitleFont,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp,
            style = MaterialTheme.typography.titleLarge.copy(
                brush = Brush.verticalGradient(YearStripes),
                textGeometricTransform = TextGeometricTransform(scaleX = 1.1f, skewX = -0.22f),
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The year's stripes on "Your Rewind", top to bottom, as on Spotify's. */
private val YearStripes = listOf(Color(0xFFF6C25A), Color(0xFFF4E6B0), Color(0xFF8FAE3A), Color(0xFF9CC8F0), Color(0xFF7FA8F0), Color(0xFF7B6CF0))

/**
 * The Top Songs cover, as Spotify's: "Your Top Songs" in salmon on a dark square, glows of
 * colour across its lower half, and the year over them, huge, near black and slanting. Sized
 * from the cover's width, so the year fits at any size and any font scale.
 */
@Composable
fun TopSongsArt(year: Int, modifier: Modifier) {
    BoxWithConstraints(
        modifier
            .clipToBounds()
            .drawBehind {
                drawRect(Color(0xFF1A1718))
                val w = size.width
                val h = size.height
                // A red glow round the rim, warmest at the top corners.
                softOval(Offset(0f, 0f), w * 0.5f, h * 0.35f, 1f, Color(0xFFE8445A).copy(alpha = 0.35f))
                softOval(Offset(w, 0f), w * 0.5f, h * 0.35f, 1f, Color(0xFFE8445A).copy(alpha = 0.35f))
                // The bands of colour behind the year.
                softOval(Offset(w / 2, h * 1.1f), w * 0.9f, h * 0.55f, 0.9f, GlowViolet.copy(alpha = 0.7f))
                crescent(w * 0.3f, h * 0.7f, w * 0.6f, h * 0.2f, h * 0.12f, listOf(Color(0xFFE8445A), GlowGreen, GlowCyan), up = true)
                crescent(w * 0.7f, h * 0.86f, w * 0.6f, h * 0.18f, h * 0.12f, listOf(GlowBlue, GlowCyan, Color(0xFFDDF4F8)), up = true)
                grain()
            },
    ) {
        val unit = with(LocalDensity.current) { maxWidth.toSp() }
        Text(
            "Your Top\nSongs",
            fontSize = unit * 0.13f,
            lineHeight = unit * 0.13f,
            fontFamily = TitleFont,
            fontWeight = FontWeight.ExtraBold,
            color = InkSalmon,
            style = MaterialTheme.typography.titleLarge.copy(textGeometricTransform = TextGeometricTransform(scaleX = 1.12f)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = maxWidth * 0.16f),
            textAlign = TextAlign.Center,
        )
        Text(
            "$year",
            fontSize = unit * 0.3f,
            lineHeight = unit * 0.3f,
            fontFamily = TitleFont,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = unit * -0.006f,
            color = Color(0xFF1C181C),
            style = MaterialTheme.typography.titleLarge.copy(textGeometricTransform = TextGeometricTransform(skewX = -0.2f)),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = maxWidth * 0.04f),
        )
    }
}

/** A cover of words: [title] over a big [big], on [base] with the Rewind ripples. */
@Composable
private fun WordArt(title: String, big: String, modifier: Modifier, base: Color) {
    Box(
        modifier.clipToBounds().drawBehind {
            drawRect(base)
            val w = size.width
            val h = size.height
            softOval(Offset(w / 2, h * 1.2f), w * 0.8f, h * 0.5f, 1f, GlowViolet.copy(alpha = 0.5f))
            crescent(w / 2, h * 0.86f, w * 0.3f, h * 0.14f, h * 0.08f, listOf(GlowViolet, GlowBlue, GlowGreen))
            crescent(w / 2, h * 1.02f, w * 0.5f, h * 0.18f, h * 0.1f, listOf(GlowViolet, GlowBlue, GlowGreen, GlowGold))
            grain()
        },
    ) {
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

/** A tall card, as Spotify's editors' stories: ripples of colour behind a [label], a line under it. */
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
                .clip(RoundedCornerShape(6.dp))
                .drawBehind {
                    drawRect(base)
                    val w = size.width
                    val h = size.height
                    softOval(Offset(w / 2, -h * 0.1f), w * 0.8f, h * 0.25f, 1f, GlowViolet.copy(alpha = 0.5f))
                    crescent(w / 2, h * 0.05f, w * 0.45f, h * 0.08f, h * 0.06f, listOf(GlowViolet, GlowBlue, GlowGreen, GlowCyan))
                    crescent(w / 2, h * 0.15f, w * 0.25f, h * 0.06f, h * 0.04f, listOf(GlowViolet, GlowBlue))
                    grain()
                },
            contentAlignment = Alignment.Center,
        ) {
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
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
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
