@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.FloeApp
import com.floe.app.api.Episode
import com.floe.app.api.Podcasts
import com.floe.app.api.Show
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Problem
import com.floe.app.ui.components.cardLineStyle
import com.floe.app.ui.components.cardTitleStyle
import com.floe.app.ui.components.shelfCardWidth
import com.floe.app.ui.components.shelfTitleStyle
import com.floe.app.ui.theme.LocalFloeStyle
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Plays [episode] of [show] from where you stopped, then the show's older episodes after it. */
fun playEpisode(app: FloeApp, show: Show, episode: Episode, after: List<Episode> = emptyList(), fromMs: Long? = null) {
    app.podcasts.remember(show)
    val songs = (listOf(episode) + after).map { Podcasts.song(show, it) }
    val first = songs.first()
    app.player.play(songs, 0, source = PlaySource("Podcast", show.title), startMs = fromMs ?: app.podcasts.startOf(first))
}

private fun episodeDate(ms: Long): String {
    if (ms <= 0) return ""
    val date = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val now = java.time.LocalDate.now()
    val pattern = if (date.year == now.year) "MMM d" else "MMM d, yyyy"
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

/** "1 hr 5 min", "42 min", as Spotify writes an episode's length; with [leftMs], what's left of it. */
private fun episodeLength(seconds: Int, leftMs: Long? = null): String {
    val s = if (leftMs != null) (leftMs / 1000).toInt() else seconds
    if (s <= 0) return ""
    val h = s / 3600
    val m = ((s % 3600) + 59) / 60
    val text = if (h > 0) "$h hr" + (if (m > 0) " $m min" else "") else "${maxOf(1, m)} min"
    return if (leftMs != null) "$text left" else text
}

/** Podcasts to find, from Search's Podcasts tile: a search, the shows you follow, and the charts. */
@Composable
fun PodcastsScreen() {
    val app = LocalFloe.current
    val nav = LocalNav.current
    var query by rememberSaveable { mutableStateOf("") }
    val followed by app.podcasts.followed.collectAsState()
    var results by remember { mutableStateOf<List<Show>?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        failed = null
        if (query.isBlank()) {
            results = null
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(400)
        results = runCatching { Podcasts.search(query.trim()) }.onFailure { failed = it.message ?: "Couldn't search podcasts." }.getOrNull()
    }
    val top by produceState<List<Show>?>(null) {
        value = runCatching { Podcasts.top(Locale.getDefault().country) }.getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize()) {
        BackBar("Podcasts", centred = true)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(44.dp).clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search podcasts", color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    query, { query = it }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(20.dp).clickable { query = "" })
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
            if (query.isNotBlank()) {
                val r = results
                when {
                    failed != null -> item { Problem(failed!!) }
                    r == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                    r.isEmpty() -> item { Empty("No shows found", "Try other words.") }
                    else -> items(r, key = { "r-" + it.id }) { s -> ShowRow(s) { app.podcasts.remember(s); nav.podcast(s.id) } }
                }
            } else {
                if (followed.isNotEmpty()) {
                    item { Heading("Your shows") }
                    items(followed, key = { "f-" + it.show.id }) { f -> ShowRow(f.show) { nav.podcast(f.show.id) } }
                }
                item { Heading("Top podcasts") }
                val t = top
                if (t == null) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                else if (t.isEmpty()) item { Empty("Couldn't load the charts", "Search for a show instead.") }
                else items(t, key = { "t-" + it.id }) { s -> ShowRow(s) { app.podcasts.remember(s); nav.podcast(s.id) } }
                item {
                    Text(
                        "Shows are found in Apple's podcast directory; episodes come straight from each show's own feed.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = shelfTitleStyle(), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp))
}

/** Shows found, in a list of search results: still coming (null), a problem, none, or the shows. */
fun androidx.compose.foundation.lazy.LazyListScope.podcastResults(shows: Result<List<Show>>?, open: (Show) -> Unit) {
    val found = shows?.getOrNull()
    when {
        shows == null -> item(key = "shows-wait") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        found == null -> item(key = "shows-problem") { Empty("Couldn't search podcasts", shows.exceptionOrNull()?.message ?: "Try again in a moment.") }
        found.isEmpty() -> item(key = "shows-none") { Empty("No shows found", "Try other words.") }
        else -> items(found, key = { "show-" + it.id }) { s -> ShowRow(s) { open(s) } }
    }
}

/** A show in a list: its picture, name and "Podcast • who makes it". */
@Composable
private fun ShowRow(show: Show, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(show.artwork, 56.dp, shape = RoundedCornerShape(6.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(show.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf("Podcast", show.author).filter { it.isNotBlank() }.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A show's page, as Spotify's: its picture and name, who makes it, Follow, what it's about
 * (three lines until tapped), then its episodes, newest first (or oldest), each with its date and
 * length, how far you've got or that you've heard it, and play.
 */
@Composable
fun PodcastScreen(id: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val known = remember(id) { app.podcasts.show(id) }
    LaunchedEffect(known == null) { if (known == null) { app.say("Couldn't find that show"); nav.back() } }
    if (known == null) return
    val followed by app.podcasts.followed.collectAsState()
    val progress by app.podcasts.progress.collectAsState()
    val state by app.player.state.collectAsState()
    var feed by remember(id) { mutableStateOf<com.floe.app.api.ShowFeed?>(null) }
    var failed by remember(id) { mutableStateOf<String?>(null) }
    var tries by remember(id) { mutableStateOf(0) }
    LaunchedEffect(id, tries) {
        feed = app.podcasts.cached(id)
        runCatching { app.podcasts.feed(known, maxAgeMs = if (tries > 0) 0 else 30 * 60 * 1000L) }
            .onSuccess { feed = it; failed = null }
            .onFailure { if (feed == null) failed = it.message ?: "Couldn't read the show's feed." }
    }
    var oldestFirst by rememberSaveable(id) { mutableStateOf(false) }
    var aboutOpen by remember(id) { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Episode?>(null) }
    var notesFor by remember { mutableStateOf<Episode?>(null) }
    val show = feed?.show ?: known
    val following = followed.any { it.show.id == id }
    val episodes = feed?.episodes.orEmpty().let { if (oldestFirst) it.reversed() else it }
    Column(Modifier.fillMaxSize()) {
        BackBar(show.title, centred = true)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
            item(key = "head") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Cover(show.artwork, 128.dp, shape = RoundedCornerShape(8.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(show.title, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (show.author.isNotBlank()) Text(show.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.height(32.dp).clip(CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                                .clickable { if (following) app.podcasts.unfollow(id) else app.podcasts.follow(show) }
                                .padding(horizontal = 15.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (following) "Following" else "Follow", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(4.dp))
                        KeepNewest(show)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { oldestFirst = !oldestFirst }) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = if (oldestFirst) "Oldest first" else "Newest first")
                        }
                    }
                    if (show.description.isNotBlank()) {
                        Text(
                            show.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (aboutOpen) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp).clickable { aboutOpen = !aboutOpen },
                        )
                    }
                    Text(
                        if (oldestFirst) "Oldest episodes first" else "All episodes",
                        style = shelfTitleStyle(), modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
                    )
                }
            }
            when {
                feed == null && failed != null -> item { Problem(failed!!, onRetry = { tries++ }) }
                feed == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                episodes.isEmpty() -> item { Empty("No episodes", "The show's feed lists none.") }
                else -> items(episodes, key = { it.guid }) { e ->
                    val song = Podcasts.song(show, e)
                    val p = progress[song.id]
                    val playingThis = state.current?.id == song.id
                    EpisodeRow(
                        e, p, playingThis && state.playing,
                        onOpen = { notesFor = e },
                        onPlay = {
                            if (playingThis) app.player.toggle()
                            else {
                                val all = feed?.episodes.orEmpty()
                                // Then the episodes after it, oldest to newest as a show is heard.
                                val at = all.indexOf(e)
                                val after = if (at > 0) all.subList(0, at).reversed().take(20) else emptyList()
                                playEpisode(app, show, e, after)
                            }
                        },
                        onMenu = { menuFor = e },
                    )
                }
            }
        }
    }
    menuFor?.let { e -> EpisodeMenu(show, e, onDismiss = { menuFor = null }, onNotes = { menuFor = null; notesFor = e }) }
    notesFor?.let { e -> EpisodeNotes(show, e, onDismiss = { notesFor = null }) }
}

/** Automatic downloads for a show: how many of its newest episodes to keep on the phone. */
@Composable
private fun KeepNewest(show: Show) {
    val app = LocalFloe.current
    val keep by app.autoDownloads.keep.collectAsState()
    val count = keep[show.id] ?: 0
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                Icons.Outlined.Download,
                contentDescription = if (count > 0) "Keeping the newest $count downloaded" else "Automatic downloads",
                tint = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(0, 1, 3, 5, 10).forEach { n ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(if (n == 0) "No automatic downloads" else if (n == 1) "Keep the newest episode" else "Keep the newest $n episodes") },
                    trailingIcon = { if (n == count) Icon(Icons.Rounded.CheckCircle, contentDescription = "Chosen", tint = MaterialTheme.colorScheme.primary) },
                    onClick = {
                        open = false
                        app.podcasts.remember(show)
                        app.autoDownloads.setKeep(show.id, n)
                        // Asked for by hand, so now, whatever it's connected by.
                        if (n > 0) app.scope.launch {
                            runCatching { app.autoDownloads.episodes(show.id, n) }.onFailure { app.say(it.message ?: "Couldn't read the show's feed.") }
                        }
                    },
                )
            }
        }
    }
}

/** An episode in a show's list: name, date and length (or what's left), a little of its notes, and play. */
@Composable
private fun EpisodeRow(
    e: Episode,
    progress: com.floe.app.data.PodcastStore.Progress?,
    playing: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onMenu: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(e.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (e.description.isNotBlank()) Text(
            e.description, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
        )
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val heard = progress?.played == true
            val started = progress != null && !heard && progress.positionMs > 0
            if (heard) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                listOf(
                    episodeDate(e.published),
                    when {
                        heard -> "Played"
                        started -> episodeLength(e.seconds, (progress!!.durationMs - progress.positionMs).coerceAtLeast(0))
                        else -> episodeLength(e.seconds)
                    },
                ).filter { it.isNotBlank() }.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
            if (started) {
                Spacer(Modifier.width(8.dp))
                LinearProgressIndicator(
                    progress = { progress!!.fraction },
                    modifier = Modifier.width(48.dp).height(3.dp).clip(CircleShape),
                    drawStopIndicator = {}, gapSize = 0.dp,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onMenu) { Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = scheme.onSurfaceVariant) }
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color.White).clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (playing) "Pause" else "Play", tint = Color.Black)
            }
        }
    }
}

/** An episode's menu: queue it, mark it heard or not, download it, its notes. */
@Composable
private fun EpisodeMenu(show: Show, e: Episode, onDismiss: () -> Unit, onNotes: () -> Unit) {
    val app = LocalFloe.current
    val song = remember(show, e) { Podcasts.song(show, e) }
    val progress by app.podcasts.progress.collectAsState()
    val downloaded by app.downloads.songs.collectAsState()
    val heard = progress[song.id]?.played == true
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(e.artwork ?: show.artwork, 52.dp, shape = MaterialTheme.shapes.small)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(show.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            MenuRow(Icons.Outlined.Description, "Episode notes") { close(onNotes) }
            MenuRow(Icons.AutoMirrored.Outlined.PlaylistPlay, "Play next") { close { app.player.playNext(listOf(song)); app.say("Plays next") } }
            MenuRow(Icons.AutoMirrored.Outlined.QueueMusic, "Add to queue") { close { app.player.addToQueue(listOf(song)); app.say("Added to the queue") } }
            MenuRow(if (heard) Icons.Outlined.RadioButtonUnchecked else Icons.Outlined.CheckCircle, if (heard) "Mark as unplayed" else "Mark as played") {
                close { app.podcasts.setPlayed(song, !heard) }
            }
            val have = song.id in downloaded
            MenuRow(Icons.Outlined.Download, if (have) "Remove download" else "Download") {
                close {
                    if (have) app.downloads.removeSongs(listOf(song.id))
                    else { app.downloads.downloadSongs(listOf(song)); app.say("Downloading the episode") }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(18.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private val TIME = Regex("""\b(?:(\d{1,2}):)?(\d{1,2}):(\d{2})\b""")

/** An episode's notes in full; a time in them ("12:30") plays the episode from there. */
@Composable
private fun EpisodeNotes(show: Show, e: Episode, onDismiss: () -> Unit) {
    val app = LocalFloe.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primary = MaterialTheme.colorScheme.primary
    val text = remember(e.description, primary) {
        buildAnnotatedString {
            var at = 0
            for (m in TIME.findAll(e.description)) {
                append(e.description.substring(at, m.range.first))
                val (h, mm, ss) = m.destructured
                val ms = ((h.toIntOrNull() ?: 0) * 3600 + mm.toInt() * 60 + ss.toInt()) * 1000L
                pushStringAnnotation("time", ms.toString())
                withStyle(SpanStyle(color = primary, fontWeight = FontWeight.Bold)) { append(m.value) }
                pop()
                at = m.range.last + 1
            }
            append(e.description.substring(at))
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(e.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                listOf(show.title, episodeDate(e.published), episodeLength(e.seconds)).filter { it.isNotBlank() }.joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            val chapters by produceState<List<com.floe.app.api.EpisodeChapter>>(emptyList(), e) { value = com.floe.app.api.Chapters.of(e) }
            fun playFrom(ms: Long) {
                val song = Podcasts.song(show, e)
                if (app.player.state.value.current?.id == song.id) app.player.seekTo(ms) else playEpisode(app, show, e, fromMs = ms)
                onDismiss()
            }
            if (chapters.isNotEmpty()) {
                Text("Chapters", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Box(Modifier.padding(bottom = 16.dp)) { com.floe.app.ui.components.ChapterList(chapters) { playFrom(it.startMs) } }
            }
            @Suppress("DEPRECATION")
            ClickableText(
                text,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            ) { offset ->
                text.getStringAnnotations("time", offset, offset).firstOrNull()?.let { a ->
                    playFrom(a.item.toLong())
                }
            }
        }
    }
}

/**
 * Home's Podcasts chip: episodes you're part way through, new ones from the shows you follow,
 * then your shows; and a way to find more.
 */
@Composable
fun PodcastsHome(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val followed by app.podcasts.followed.collectAsState()
    val progress by app.podcasts.progress.collectAsState()
    val version by app.podcasts.version.collectAsState()
    LaunchedEffect(Unit) { app.podcasts.refreshAll() }
    val fresh by produceState<List<Pair<Show, Episode>>>(emptyList(), version, progress.size, followed.size) { value = app.podcasts.newEpisodes() }
    val going = progress.values.filter { !it.played && it.positionMs > 0 }.take(12)
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    val width = shelfCardWidth()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
        if (going.isNotEmpty()) {
            item(key = "going-h") { Text("Continue listening", style = shelfTitleStyle(), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (encore) 25.dp else 20.dp)) }
            item(key = "going") {
                LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                    items(going, key = { it.song.id }) { p ->
                        EpisodeCard(p.song.title, p.song.album, p.song.coverArt, width, p.fraction) {
                            app.player.play(listOf(p.song), 0, source = PlaySource("Podcast", p.song.album), startMs = p.positionMs)
                        }
                    }
                }
            }
        }
        if (fresh.isNotEmpty()) {
            item(key = "new-h") { Text("New episodes", style = shelfTitleStyle(), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (encore) 25.dp else 20.dp)) }
            item(key = "new") {
                LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                    items(fresh.take(12), key = { it.first.id + it.second.guid }) { (s, e) ->
                        EpisodeCard(e.title, s.title, e.artwork ?: s.artwork, width, null) { playEpisode(app, s, e) }
                    }
                }
            }
        }
        if (followed.isNotEmpty()) {
            item(key = "shows-h") { Text("Your shows", style = shelfTitleStyle(), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (encore) 25.dp else 20.dp)) }
            item(key = "shows") {
                LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                    items(followed, key = { it.show.id }) { f -> EpisodeCard(f.show.title, f.show.author, f.show.artwork, width, null) { nav.podcast(f.show.id) } }
                }
            }
        }
        item(key = "find") {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (followed.isEmpty() && going.isEmpty()) Text(
                    "Follow shows and their new episodes gather here.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                Box(
                    Modifier.height(40.dp).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                        .clickable { nav.podcasts() }.padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Find podcasts", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** An episode or a show on a shelf: its picture, name and a grey line, with how far you've got. */
@Composable
private fun EpisodeCard(title: String, line: String, artwork: String?, width: androidx.compose.ui.unit.Dp, progress: Float?, onClick: () -> Unit) {
    Column(Modifier.width(width).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(8.dp)) {
        Cover(artwork, null, Modifier.fillMaxWidth().aspectRatio(1f), shape = MaterialTheme.shapes.medium)
        if (progress != null) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape), drawStopIndicator = {}, gapSize = 0.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = cardTitleStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (line.isNotBlank()) Text(line, style = cardLineStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
