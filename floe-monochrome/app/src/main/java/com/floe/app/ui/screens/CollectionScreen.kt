package com.floe.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.AlbumList
import com.floe.app.api.Song
import com.floe.app.data.CollectionStats
import com.floe.app.data.Counted
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.FitText
import com.floe.app.ui.components.SectionHeader
import com.floe.app.ui.components.plural
import com.floe.app.ui.theme.TitleFont
import com.floe.app.ui.theme.TitleWeight
import kotlinx.coroutines.CancellationException
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Every song on the server, counted once a session (Count again counts afresh). */
private object CollectionCache {
    private class Kept(val api: Any, val songs: List<Song>, val at: Long)
    @Volatile private var kept: Kept? = null

    /** The songs counted lately on [api], if it was within the last few minutes. */
    fun get(api: Any?): List<Song>? = kept?.takeIf { it.api === api && System.currentTimeMillis() - it.at < 10 * 60 * 1000L }?.songs

    fun put(api: Any, songs: List<Song>) { kept = Kept(api, songs, System.currentTimeMillis()) }

    fun clear() { kept = null }
}

/**
 * Your collection: what's on the server rather than what you've played. How big it is, how it
 * grew, when it's from, what it's made of, and its record holders.
 */
@Composable
fun CollectionScreen() {
    val app = LocalFloe.current
    var songs by remember { mutableStateOf(CollectionCache.get(app.api)) }
    var counted by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(round) {
        if (songs != null) return@LaunchedEffect
        val api = app.api ?: run { problem = "Sign in to a server first."; return@LaunchedEffect }
        problem = null
        counted = 0
        val all = ArrayList<Song>()
        try {
            var offset = 0
            while (true) {
                val page = api.searchSongs("", 500, offset)
                all += page
                counted = all.size
                if (page.size < 500) break
                offset += page.size
            }
            // Some servers leave out when a song was added; its album's date stands in for it.
            val dated = if (all.none { it.created.isEmpty() }) all else {
                val albumAdded = HashMap<String, String>()
                runCatching {
                    var at = 0
                    while (true) {
                        val page = api.albumList(AlbumList.NEWEST, 500, at)
                        page.forEach { a -> if (a.created.isNotEmpty()) albumAdded.putIfAbsent(a.id, a.created) }
                        if (page.size < 500) break
                        at += page.size
                    }
                }
                CollectionStats.withAlbumDates(all, albumAdded)
            }
            CollectionCache.put(api, dated)
            songs = dated
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = e.message ?: "Couldn't count your music."
        }
    }
    Column(Modifier.fillMaxSize()) {
        BackBar("Your collection", actions = {
            if (songs != null) IconButton(onClick = { CollectionCache.clear(); songs = null; round++ }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Count again")
            }
        })
        val list = songs
        val stats = if (list != null) rememberWorked(list) { CollectionStats.of(list) } else null
        when {
            problem != null && list == null -> Empty("Couldn't count your music", problem!!)
            list == null || stats == null -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(
                    if (counted == 0) "Counting your music…" else "Counting your music… ${"%,d".format(counted)} songs",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            stats.songs == 0 -> Empty("No music yet", "Add music to your server and it'll be counted here.")
            else -> CollectionContent(stats)
        }
    }
}

@Composable
private fun CollectionContent(s: CollectionStats) {
    val nav = LocalNav.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp + LocalBottomInset.current)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(bigTime(s.seconds), style = MaterialTheme.typography.displaySmall, fontFamily = TitleFont, fontWeight = TitleWeight)
                Text("of music, to play it all end to end", style = MaterialTheme.typography.bodyMedium, color = muted)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("%,d".format(s.songs), "songs", Modifier.weight(1f))
                    Tile("%,d".format(s.albums), "albums", Modifier.weight(1f))
                    Tile("%,d".format(s.artists), "artists", Modifier.weight(1f))
                    if (s.bytes > 0) sizeText(s.bytes).split(" ").let { (n, unit) -> Tile(n, "$unit on disk", Modifier.weight(1f)) }
                }
            }
        }
        if (s.months.size >= 2) {
            item { SectionHeader("How it grew") }
            item { GrowthChart(s.months, s.cumulative, s.addedPerMonth) }
            item {
                val since = s.firstAdded?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
                Note(listOfNotNull(
                    since?.let { "Collecting since $it." },
                    "${plural(s.addedThisYear, "song")} added this year, ${s.addedThisMonth} this month.",
                ).joinToString(" "))
            }
            item { SectionHeader("Added each month") }
            item {
                val last = s.months.takeLast(12)
                val values = s.addedPerMonth.takeLast(12)
                ColumnChart(
                    values,
                    last.map { it.month.getDisplayName(TextStyle.NARROW, Locale.getDefault()) },
                    describe = { i -> "${monthName(last[i])}: ${plural(values[i], "song")} added" },
                    resting = "The last 12 months. Tap a bar for its count.",
                )
            }
        }
        s.biggestDay?.let { (day, n) ->
            item {
                FactCard(
                    "Your biggest day",
                    "${plural(n, "song")} added on ${day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))}",
                )
            }
        }
        if (s.decades.isNotEmpty()) {
            item { SectionHeader("When it's from") }
            item {
                ColumnChart(
                    s.decades.map { it.songs },
                    s.decades.map { "'" + it.name.takeLast(3) },
                    describe = { i -> "The ${s.decades[i].name}: ${plural(s.decades[i].songs, "song")}" },
                    resting = s.decades.maxBy { it.songs }.let { "Mostly the ${it.name}. Tap a bar for its count." },
                    labelEvery = if (s.decades.size > 9) 2 else 1,
                )
            }
            item {
                Note(listOfNotNull(
                    s.medianYear?.let { "Half your songs are from before $it." },
                    s.oldest?.let { "The oldest: ${it.title} by ${it.artist} (${it.year})." },
                    s.newestYear?.let { "The newest are from $it." },
                ).joinToString(" "))
            }
        }
        if (s.genres.isNotEmpty()) {
            item { SectionHeader("Genres") }
            item { HorizontalBars(s.genres, s.songs) }
            if (s.genreCount > s.genres.size) item { Note("${plural(s.genreCount, "genre")} in all.") }
        }
        if (s.topArtists.isNotEmpty()) {
            item { SectionHeader("Most songs by") }
            items(s.topArtists.size) { i ->
                val a = s.topArtists[i]
                CountedRow(i + 1, a, round = true, subtitle = "${plural(a.songs, "song")} · ${plural(a.extra, "album")}") { a.id?.let(nav::artist) }
            }
        }
        item { SectionHeader("Formats") }
        item { HorizontalBars(s.formats.take(6), s.songs) }
        item {
            Note(listOfNotNull(
                "${(s.losslessShare * 100).roundToInt()}% lossless.",
                s.averageKbps.takeIf { it > 0 }?.let { "$it kbps on average." },
            ).joinToString(" "))
        }
        item { SectionHeader("Song lengths") }
        item {
            ColumnChart(
                s.lengths.map { it.songs },
                listOf("<2", "2–3", "3–4", "4–5", "5–7", "7–10", "10+"),
                describe = { i -> "${s.lengths[i].name}${if (i in 1..5) " min" else ""}: ${plural(s.lengths[i].songs, "song")}" },
                resting = "Minutes per song. Tap a bar for its count.",
            )
        }
        item {
            Note(listOfNotNull(
                "${lengthText(s.averageSeconds)} on average.",
                s.longest?.let { "The longest: ${it.title} by ${it.artist} (${lengthText(it.duration)})." },
                s.shortest?.let { "The shortest: ${it.title} (${lengthText(it.duration)})." },
            ).joinToString(" "))
        }
        if (s.biggestAlbum != null || s.longestAlbum != null) {
            item { SectionHeader("Record holders") }
            s.biggestAlbum?.let { a -> item { CountedRow(null, a, round = false, subtitle = "Most songs on one album: ${a.songs}") { a.id?.let(nav::album) } } }
            s.longestAlbum?.let { a -> item { CountedRow(null, a, round = false, subtitle = "Longest album: ${lengthText(a.extra)}") { a.id?.let(nav::album) } } }
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
            FitText(value, MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Note(text: String) {
    if (text.isBlank()) return
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
}

@Composable
private fun FactCard(title: String, text: String) {
    Card(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun CountedRow(rank: Int?, c: Counted, round: Boolean, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rank != null) Text("$rank", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
        Cover(c.coverArt, 48.dp, shape = if (round) CircleShape else RoundedCornerShape(6.dp), fallback = c.fallback)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * How many songs there were, month by month: a line over a faint fill. Touch or drag along it
 * to read a month; it starts on this month.
 */
@Composable
private fun GrowthChart(months: List<YearMonth>, cumulative: List<Int>, added: List<Int>) {
    var picked by remember(months) { mutableStateOf<Int?>(null) }
    val i = picked ?: months.lastIndex
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(monthName(months[i]), style = MaterialTheme.typography.labelMedium, color = muted)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("%,d songs".format(cumulative[i]), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (added[i] > 0) Text("  +%,d that month".format(added[i]), style = MaterialTheme.typography.bodyMedium, color = muted, modifier = Modifier.padding(bottom = 2.dp))
        }
        Spacer(Modifier.height(8.dp))
        fun at(x: Float, width: Int) = ((x / width) * (months.size - 1)).roundToInt().coerceIn(0, months.lastIndex)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .semantics { contentDescription = "Songs on your server over time, ${"%,d".format(cumulative.last())} now" }
                .pointerInput(months) { detectTapGestures { o -> picked = at(o.x, size.width) } }
                .pointerInput(months) { detectHorizontalDragGestures { change, _ -> picked = at(change.position.x, size.width) } },
        ) {
            val max = cumulative.max().coerceAtLeast(1)
            val top = 8.dp.toPx()
            fun x(k: Int) = size.width * k / (months.size - 1)
            fun y(v: Int) = size.height - (size.height - top) * v / max
            // A recessive grid: thirds of the way up, and the baseline.
            for (g in 0..3) {
                val gy = size.height - (size.height - top) * g / 3f
                drawLine(ink.copy(alpha = if (g == 0) 0.25f else 0.08f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx())
            }
            val line = Path().apply {
                moveTo(x(0), y(cumulative[0]))
                for (k in 1 until months.size) lineTo(x(k), y(cumulative[k]))
            }
            val area = Path().apply {
                addPath(line)
                lineTo(x(months.lastIndex), size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, accent.copy(alpha = 0.16f))
            drawPath(line, accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val px = x(i)
            val py = y(cumulative[i])
            if (picked != null) drawLine(ink.copy(alpha = 0.35f), Offset(px, top), Offset(px, size.height), strokeWidth = 1.dp.toPx())
            drawCircle(surface, 6.dp.toPx(), Offset(px, py))
            drawCircle(accent, 4.dp.toPx(), Offset(px, py))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("${months.first().year}", style = MaterialTheme.typography.labelSmall, color = muted, modifier = Modifier.weight(1f))
            Text("${months.last().year}", style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}

/**
 * Upright bars, 2dp apart, rounded at the top. Tap one to read it above the chart (the others
 * fade back); with none picked, [resting] says what the chart is.
 */
@Composable
private fun ColumnChart(values: List<Int>, labels: List<String>, describe: (Int) -> String, resting: String, labelEvery: Int = 1) {
    var picked by remember(values) { mutableStateOf<Int?>(null) }
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(picked?.let(describe) ?: resting, style = MaterialTheme.typography.bodyMedium, color = if (picked != null) ink else muted, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .semantics { contentDescription = values.indices.joinToString(". ") { describe(it) } }
                .pointerInput(values) {
                    detectTapGestures { o ->
                        val k = (o.x / size.width * values.size).toInt().coerceIn(0, values.lastIndex)
                        picked = if (picked == k) null else k
                    }
                },
        ) {
            val max = values.maxOrNull()?.coerceAtLeast(1) ?: 1
            val gap = 2.dp.toPx()
            val w = (size.width - gap * (values.size - 1)) / values.size
            val r = 4.dp.toPx().coerceAtMost(w / 2)
            drawLine(ink.copy(alpha = 0.25f), Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
            values.forEachIndexed { k, v ->
                if (v <= 0) return@forEachIndexed
                val h = (size.height * v / max).coerceAtLeast(2.dp.toPx())
                val left = k * (w + gap)
                val bar = Path().apply {
                    addRoundRect(RoundRect(left, size.height - h, left + w, size.height, topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r)))
                }
                drawPath(bar, if (picked == null || picked == k) accent else accent.copy(alpha = 0.4f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            labels.forEachIndexed { k, l ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (k % labelEvery == 0) Text(l, style = MaterialTheme.typography.labelSmall, color = if (picked == k) ink else muted, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** A row per item: its name and count, and a bar as long as its share of the biggest. */
@Composable
private fun HorizontalBars(items: List<Counted>, total: Int) {
    val most = items.maxOfOrNull { it.songs }?.coerceAtLeast(1) ?: 1
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { c ->
            Column {
                Row {
                    Text(c.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val share = if (total > 0) c.songs * 100f / total else 0f
                    Text(
                        "%,d · %s".format(c.songs, if (share < 1f && c.songs > 0) "<1%" else "${share.roundToInt()}%"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(ink.copy(alpha = 0.08f))) {
                    Box(Modifier.fillMaxWidth(c.songs.toFloat() / most).fillMaxHeight().clip(CircleShape).background(accent))
                }
            }
        }
    }
}

private fun monthName(m: YearMonth) = "${m.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${m.year}"

private fun lengthText(seconds: Int): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)

private fun sizeText(bytes: Long): String = when {
    bytes >= 1L shl 40 -> "%.1f TB".format(bytes / (1L shl 40).toDouble())
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    else -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
}

/** "12 days, 4 hours", or hours and minutes for less than a day. */
private fun bigTime(seconds: Long): String {
    val hours = seconds / 3600
    return when {
        hours >= 24 -> "${plural((hours / 24).toInt(), "day")}, ${plural((hours % 24).toInt(), "hour")}"
        hours >= 1 -> "${plural(hours.toInt(), "hour")}, ${plural((seconds / 60 % 60).toInt(), "minute")}"
        else -> plural((seconds / 60).toInt(), "minute")
    }
}
