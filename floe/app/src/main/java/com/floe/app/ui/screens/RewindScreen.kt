package com.floe.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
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
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** One page of a Rewind: what it shows, in the colour of [cover]. */
private class Page(val key: String, val cover: String?, val content: @Composable (ink: Color) -> Unit)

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
                val stats = remember(plays, period) { Stats.of(plays, period) }
                if (stats.isEmpty) {
                    Empty("Nothing to look back on", "Nothing was played in ${period.label}.")
                } else {
                    Pages(period, stats, plays)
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
private fun Pages(period: Period, s: StatsResult, plays: List<Play>) {
    val app = LocalFloe.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages = remember(s) { pagesFor(period, s, plays) }
    val pager = rememberPagerState { pages.size }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { pages[it].key }) { i ->
            val page = pages[i]
            val layer = rememberGraphicsLayer()
            val tint = coverTint(page.cover, Color(0xFF14262E), strength = 2.2f)
            val ink = contentOn(tint)
            Box(Modifier.fillMaxSize()) {
                // The part that's shared: background and page, without the buttons.
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                        .background(Brush.verticalGradient(listOf(tint, darker(tint))))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 28.dp, vertical = 56.dp),
                ) {
                    Column(Modifier.fillMaxSize()) {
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
        // Where you are, as segments across the top.
        Row(
            Modifier.statusBarsPadding().padding(start = 16.dp, end = 64.dp, top = 22.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            pages.indices.forEach { i ->
                Box(
                    Modifier.weight(1f).height(3.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = if (i <= pager.currentPage) 0.95f else 0.3f)),
                )
            }
        }
    }
}

private fun darker(c: Color) = Color(c.red * 0.45f, c.green * 0.45f, c.blue * 0.45f, 1f)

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

private fun pagesFor(period: Period, s: StatsResult, plays: List<Play>): List<Page> = buildList {
    val year = period.kind == Period.Kind.YEAR
    val running = System.currentTimeMillis() < period.end
    val topArtist = s.topArtists.firstOrNull()
    val topSong = s.topSongs.firstOrNull()
    val topAlbum = s.topAlbums.firstOrNull()

    add(Page("intro", topAlbum?.coverArt) { ink ->
        Column {
            Big(period.label, ink)
            Spacer(Modifier.height(16.dp))
            Line(
                if (running) "Your ${if (year) "year" else "month"} in music so far. Swipe to look back."
                else "Your ${if (year) "year" else "month"} in music. Swipe to look back.",
                ink,
            )
        }
    })

    add(Page("time", s.topGenres.firstOrNull()?.coverArt ?: topAlbum?.coverArt) { ink ->
        Column {
            Line("You listened for", ink)
            Big("%,d".format(s.minutes), ink, size = 72)
            Line("minutes", ink)
            Spacer(Modifier.height(24.dp))
            val days = s.minutes / (60 * 24)
            Small(
                buildString {
                    append("${plural(s.plays, "play")} of ${plural(s.songCount, "song")} by ${plural(s.artistCount, "artist")}.")
                    if (days >= 1) append(" That's ${plural(days, "whole day")} of music.")
                    else if (s.minutes >= 60) append(" That's ${plural(s.minutes / 60, "hour")}.")
                },
                ink,
            )
        }
    })

    if (topArtist != null) {
        add(Page("artist", topArtist.coverArt) { ink ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Line("Your top artist", ink)
                Spacer(Modifier.height(20.dp))
                Cover(topArtist.coverArt, null, Modifier.fillMaxWidth(0.7f).widthIn(max = 280.dp).aspectRatio(1f), shape = CircleShape)
                Spacer(Modifier.height(20.dp))
                Big(topArtist.title, ink, center = true)
                Small("${plural(topArtist.plays, "play")} · ${hours(topArtist.minutes)}", ink, center = true)
            }
        })
        if (s.topArtists.size > 1) add(Page("artists", s.topArtists.getOrNull(1)?.coverArt) { ink -> TopFive("Your top artists", s.topArtists.take(5), ink, round = true) })
    }

    if (topSong != null) {
        add(Page("song", topSong.coverArt) { ink ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Line("Your top song", ink)
                Spacer(Modifier.height(20.dp))
                Cover(topSong.coverArt, null, Modifier.fillMaxWidth(0.7f).widthIn(max = 280.dp).aspectRatio(1f), shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.height(20.dp))
                Big(topSong.title, ink, center = true)
                Small("${topSong.subtitle} · played ${plural(topSong.plays, "time")}", ink, center = true)
            }
        })
        if (s.topSongs.size > 1) add(Page("songs", s.topSongs.getOrNull(1)?.coverArt) { ink -> TopFive("Your top songs", s.topSongs.take(5), ink) })
    }

    if (topAlbum != null && topAlbum.plays >= 2) {
        add(Page("album", topAlbum.coverArt) { ink ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Line("The album you kept coming back to", ink, center = true)
                Spacer(Modifier.height(20.dp))
                Cover(topAlbum.coverArt, null, Modifier.fillMaxWidth(0.7f).widthIn(max = 280.dp).aspectRatio(1f), shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.height(20.dp))
                Big(topAlbum.title, ink, center = true)
                Small("${topAlbum.subtitle} · ${plural(topAlbum.plays, "play")}", ink, center = true)
            }
        })
    }

    if (s.topGenres.isNotEmpty()) {
        add(Page("genres", s.topGenres.first().coverArt) { ink ->
            Column {
                Line("Your sound", ink)
                Big(s.topGenres.first().title, ink)
                Spacer(Modifier.height(24.dp))
                GenreBars(s.topGenres.take(5), color = ink, text = ink)
            }
        })
    }

    add(Page("clock", s.topSongs.getOrNull(2)?.coverArt ?: topSong?.coverArt) { ink ->
        val (kind, about) = Stats.listenerKind(s.peakHour)
        Column {
            Line("You're a", ink)
            Big(kind, ink)
            Small("$about Most around ${hourLabel(s.peakHour)}.", ink)
            Spacer(Modifier.height(24.dp))
            Bars(s.byHour, mapOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p"), ink, ink, highlight = s.peakHour)
            Spacer(Modifier.height(20.dp))
            val busiest = s.byPart.indices.maxByOrNull { s.byPart[it] }
            if (busiest != null && s.byPart[busiest] > 0) {
                Small(
                    if (year) "Your biggest month was ${Month.of(busiest + 1).getDisplayName(TextStyle.FULL, Locale.getDefault())}, with ${hours(s.byPart[busiest])}."
                    else {
                        val day = Instant.ofEpochMilli(period.start).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(busiest.toLong())
                        "Your biggest day was ${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} the ${ordinal(day.dayOfMonth)}, with ${hours(s.byPart[busiest])}."
                    },
                    ink,
                )
            }
        }
    })

    if (s.newArtists.isNotEmpty() || s.longestStreak >= 2) {
        add(Page("new", s.newArtists.firstOrNull()?.coverArt ?: topArtist?.coverArt) { ink ->
            Column {
                if (s.newArtists.isNotEmpty()) {
                    Line("You found", ink)
                    Big(plural(s.newArtists.size, "new artist"), ink)
                    Spacer(Modifier.height(12.dp))
                    s.newArtists.take(3).forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                            Cover(a.coverArt, 44.dp, shape = CircleShape)
                            Spacer(Modifier.width(12.dp))
                            Text(a.title, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
                if (s.longestStreak >= 2) {
                    Line("Your longest streak", ink)
                    Big(plural(s.longestStreak, "day") + " in a row", ink)
                }
            }
        })
    }

    add(Page("summary", topArtist?.coverArt) { ink -> Summary(period, s, plays, ink) })
}

@Composable
private fun Summary(period: Period, s: StatsResult, plays: List<Play>, ink: Color) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val songs = remember(s, plays) { songsOf(s.topSongs.take(if (period.kind == Period.Kind.YEAR) 50 else 25), plays) }
    Column {
        Big("That was ${period.label}", ink)
        Spacer(Modifier.height(20.dp))
        Row {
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
        Row {
            Column(Modifier.weight(1f)) { Label("Minutes", ink); Text("%,d".format(s.minutes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink) }
            Column(Modifier.weight(1f)) { Label("Top genre", ink); Text(s.topGenres.firstOrNull()?.title ?: "—", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

@Composable
private fun TopFive(title: String, items: List<Ranked>, ink: Color, round: Boolean = false) {
    Column {
        Line(title, ink)
        Spacer(Modifier.height(16.dp))
        items.forEachIndexed { i, r ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 7.dp)) {
                Text("${i + 1}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.width(32.dp))
                Cover(r.coverArt, 56.dp, shape = if (round) CircleShape else RoundedCornerShape(8.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(r.subtitle, plural(r.plays, "play")).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun Big(text: String, ink: Color, size: Int = 40, center: Boolean = false) = Text(
    text,
    fontSize = size.sp,
    lineHeight = (size * 1.1).sp,
    fontFamily = TitleFont,
    fontWeight = TitleWeight,
    color = ink,
    maxLines = 3,
    overflow = TextOverflow.Ellipsis,
    textAlign = if (center) TextAlign.Center else TextAlign.Start,
)

@Composable
private fun Line(text: String, ink: Color, center: Boolean = false) =
    Text(text, style = MaterialTheme.typography.titleLarge, color = ink.copy(alpha = 0.85f), textAlign = if (center) TextAlign.Center else TextAlign.Start)

@Composable
private fun Small(text: String, ink: Color, center: Boolean = false) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = ink.copy(alpha = 0.8f), textAlign = if (center) TextAlign.Center else TextAlign.Start)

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
    return remember(plays, today) {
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
    val period = remember(plays, today) {
        val ready = Stats.rewinds(plays).associateBy { it.key }
        listOfNotNull(
            if (today.monthValue == 12) Period.year(today.year) else null,
            if (today.monthValue == 1) Period.year(today.year - 1) else null,
            if (today.dayOfMonth <= 10) Period.month(java.time.YearMonth.from(today).minusMonths(1)) else null,
        ).firstOrNull { it.key in ready }
    } ?: return
    val stats = remember(plays, period) { Stats.of(plays, period, top = 1) }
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
