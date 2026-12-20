package com.floe.app.ui.screens

import com.floe.app.ui.components.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.Song
import com.floe.app.data.Period
import com.floe.app.data.Play
import com.floe.app.data.Ranked
import com.floe.app.data.Stats
import com.floe.app.data.StatsResult
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.FitText
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.SectionHeader
import com.floe.app.ui.components.contentOn
import com.floe.app.ui.components.coverTint
import com.floe.app.ui.components.plural
import com.floe.app.ui.theme.TitleFont
import com.floe.app.ui.theme.TitleWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Every listen in the play log, kept up to date; null while it's first read. Shared by every screen. */
@Composable
fun rememberPlays(): List<Play>? {
    val plays by LocalFloe.current.allPlays.collectAsState()
    return plays
}

/**
 * [work] done on a worker thread, so the screen keeps moving while it's worked out, and again
 * when [keys] change; null until the first answer. Until a new one is ready, the last stays.
 */
@Composable
fun <T> rememberWorked(vararg keys: Any?, work: () -> T): T? {
    var value by remember { mutableStateOf<T?>(null) }
    val latest by androidx.compose.runtime.rememberUpdatedState(work)
    LaunchedEffect(*keys) { value = withContext(Dispatchers.Default) { latest() } }
    return value
}

/** Songs to play from the play log's entries. */
fun songsOf(ranked: List<Ranked>, plays: List<Play>): List<Song> {
    val latest = plays.associateBy { it.songId }
    return ranked.mapNotNull { r ->
        latest[r.key]?.let { p -> Song(p.songId, p.title, p.artist, p.artistId, p.album, p.albumId, p.coverArt, p.durationSec, genre = p.genre, tagGenre = p.tagGenre) }
    }
}

fun hours(minutes: Int): String = when {
    minutes < 60 -> plural(minutes, "minute")
    else -> "${"%,d".format(minutes / 60)} hr ${minutes % 60} min"
}

/** What you've listened to: totals, tops and when, for the last week, this month, this year or all time, and Floe Rewind. */
@Composable
fun StatsScreen() {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val plays = rememberPlays()
    val keep by app.settings.keepStats.collectAsState()
    val today = LocalDate.now()
    val periods = remember(today) {
        listOf(Period.week(today), Period.month(YearMonth.from(today)), Period.year(today.year), Period.ALL)
    }
    var chosen by rememberSaveable { mutableStateOf("month") }
    var allArtists by rememberSaveable { mutableStateOf(false) }
    var allSongs by rememberSaveable { mutableStateOf(false) }
    var allAlbums by rememberSaveable { mutableStateOf(false) }
    var allGenres by rememberSaveable { mutableStateOf(false) }
    val period = periods.firstOrNull { it.kind.name.lowercase() == chosen } ?: periods[1]

    Column(Modifier.fillMaxSize()) {
        BackBar("Your stats")
        if (plays == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val worked = rememberWorked(plays, period) { Stats.of(plays, period, top = 100) to Stats.rewinds(plays) }
        if (worked == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val (stats, rewinds) = worked
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp + LocalBottomInset.current)) {
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    periods.forEach { p ->
                        val label = when (p.kind) {
                            Period.Kind.WEEK -> "Last 7 days"
                            Period.Kind.MONTH -> "This month"
                            Period.Kind.YEAR -> "This year"
                            Period.Kind.ALL -> "All time"
                        }
                        FilterChip(selected = p == period, onClick = { chosen = p.kind.name.lowercase() }, label = { Text(label) })
                    }
                }
            }
            if (rewinds.isNotEmpty()) {
                item { SectionHeader("Floe Rewind") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(rewinds, key = { it.key }) { r -> RewindCard(r, plays) { nav.rewind(r.key) } }
                    }
                }
            }
            if (stats.isEmpty) {
                item {
                    Empty(
                        "Nothing here yet",
                        if (keep) "Play some music and it shows up here. Floe keeps track from the day it was updated to 1.1."
                        else "Keep listening stats is off in Settings.",
                        Modifier.height(320.dp),
                    )
                }
                return@LazyColumn
            }
            item { Totals(stats) }
            item { SectionHeader("Top artists") }
            item {
                RankedList(stats.topArtists.take(if (allArtists) stats.topArtists.size else TOP), round = true) { r -> r.id?.let(nav::artist) }
                ShowAll(allArtists, stats.topArtists.size, "artists") { allArtists = !allArtists }
            }
            item { SectionHeader("Top songs") }
            item {
                val songs = remember(stats, plays) { songsOf(stats.topSongs, plays) }
                RankedList(stats.topSongs.take(if (allSongs) stats.topSongs.size else TOP)) { r ->
                    val i = songs.indexOfFirst { it.id == r.key }
                    if (i >= 0) app.player.play(songs, i, source = PlaySource("Your stats", "Top songs · ${period.label}"))
                }
                ShowAll(allSongs, stats.topSongs.size, "songs") { allSongs = !allSongs }
            }
            item { SectionHeader("Top albums") }
            item {
                RankedList(stats.topAlbums.take(if (allAlbums) stats.topAlbums.size else TOP)) { r -> r.id?.let(nav::album) }
                ShowAll(allAlbums, stats.topAlbums.size, "albums") { allAlbums = !allAlbums }
            }
            if (stats.topGenres.isNotEmpty()) {
                item { SectionHeader("Top genres") }
                item {
                    GenreBars(stats.topGenres.take(if (allGenres) stats.topGenres.size else TOP))
                    ShowAll(allGenres, stats.topGenres.size, "genres") { allGenres = !allGenres }
                }
            }
            item { SectionHeader("When you listen") }
            item { WhenYouListen(stats) }
        }
    }
}

/** How many of each top list show before Show all. */
private const val TOP = 5

/** Opens a top list past its first [TOP], up to the [total] kept, or closes it again. */
@Composable
private fun ShowAll(open: Boolean, total: Int, what: String, onClick: () -> Unit) {
    if (total <= TOP) return
    TextButton(onClick = onClick, modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(if (open) "Show less" else "Show all $total $what")
    }
}

@Composable
private fun Totals(s: StatsResult) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(hours(s.minutes), style = MaterialTheme.typography.displaySmall, fontFamily = TitleFont, fontWeight = TitleWeight)
        Text("listened", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Number(s.plays, "plays", Modifier.weight(1f))
            Number(s.songCount, "songs", Modifier.weight(1f))
            Number(s.artistCount, "artists", Modifier.weight(1f))
            Number(s.longestStreak, "days in a row", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Number(n: Int, label: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(12.dp)) {
            FitText("%,d".format(n), MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
fun RankedList(items: List<Ranked>, round: Boolean = false, onClick: (Ranked) -> Unit) {
    Column {
        items.forEachIndexed { i, r ->
            Row(
                Modifier.fillMaxWidth().clickable { onClick(r) }.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                Cover(r.coverArt, 48.dp, shape = if (round) CircleShape else RoundedCornerShape(6.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(r.subtitle, hours(r.minutes), plural(r.plays, "play")).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun GenreBars(genres: List<Ranked>, color: Color = MaterialTheme.colorScheme.primary, text: Color = MaterialTheme.colorScheme.onSurface) {
    val most = genres.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        genres.forEach { g ->
            Column {
                Row {
                    Text(g.title, style = MaterialTheme.typography.bodyMedium, color = text, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(hours(g.minutes), style = MaterialTheme.typography.bodySmall, color = text.copy(alpha = 0.7f))
                }
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(text.copy(alpha = 0.12f))) {
                    Box(Modifier.fillMaxWidth(g.minutes.toFloat() / most).fillMaxHeight().clip(CircleShape).background(color))
                }
            }
        }
    }
}

/** Bars for [values], tallest at full height; [labels] under some of them. */
@Composable
fun Bars(values: List<Int>, labels: Map<Int, String>, color: Color, text: Color, height: Int = 96, highlight: Int? = null) {
    val most = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Column {
        Row(Modifier.fillMaxWidth().height(height.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            values.forEachIndexed { i, v ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight((v.toFloat() / most).coerceAtLeast(0.02f))
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (highlight == null || highlight == i) color else color.copy(alpha = 0.45f)),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            values.indices.forEach { i ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    labels[i]?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = text.copy(alpha = 0.7f), maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

fun hourLabel(h: Int): String = when (h) { 0 -> "12a"; 12 -> "12p"; in 1..11 -> "${h}a"; else -> "${h - 12}p" }

fun weekdayName(i: Int, style: TextStyle = TextStyle.SHORT): String = DayOfWeek.of(i + 1).getDisplayName(style, Locale.getDefault())

@Composable
private fun WhenYouListen(s: StatsResult) {
    val (kind, about) = Stats.listenerKind(s.peakHour)
    val color = MaterialTheme.colorScheme.primary
    val text = MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text(kind, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("$about Most around ${hourLabel(s.peakHour)}.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Bars(s.byHour, mapOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p"), color, text, highlight = s.peakHour)
        val busiest = s.byWeekday.indices.maxByOrNull { s.byWeekday[it] } ?: 0
        Bars(s.byWeekday, s.byWeekday.indices.associateWith { weekdayName(it).take(2) }, color, text, height = 64, highlight = busiest)
        if (s.skips > 0) {
            Text(
                "Skipped ${plural(s.skips, "time")}; skips don't count as plays.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RewindCard(period: Period, plays: List<Play>, onClick: () -> Unit) {
    val stats = remember(plays, period) { Stats.of(plays, period, top = 1) }
    val cover = stats.topArtists.firstOrNull()?.coverArt
    val tint = coverTint(cover, MaterialTheme.colorScheme.primaryContainer, strength = 1.6f)
    val ink = contentOn(tint)
    val running = System.currentTimeMillis() < period.end
    Column(
        Modifier
            .width(150.dp)
            .height(190.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.7f))))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Icon(Icons.Rounded.Replay, contentDescription = null, tint = ink)
        Spacer(Modifier.weight(1f))
        Text("Floe Rewind", style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.8f))
        Text(period.label, style = MaterialTheme.typography.titleLarge, fontFamily = TitleFont, fontWeight = TitleWeight, color = ink, maxLines = 2)
        Text(if (running) "So far" else hours(stats.minutes), style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.8f))
    }
}
