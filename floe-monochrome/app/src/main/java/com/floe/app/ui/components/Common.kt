package com.floe.app.ui.components

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.floe.app.ui.theme.LocalFloeStyle
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.floe.app.api.ArtworkSources
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.floe.app.FloeApp
import com.floe.app.ui.theme.TitleFont
import com.floe.app.ui.theme.TitleWeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/** The app, for screens and pieces that need the server, the player or the stars. */
val LocalFloe = staticCompositionLocalOf<FloeApp> { error("No FloeApp") }

/** Where a tap can take you. */
interface Nav {
    fun album(id: String)
    fun artist(id: String)
    /** An artist's releases, sorted into albums, singles and EPs, and compilations. */
    fun releases(artistId: String)
    /** An artist's About page: their biography, details and links. */
    fun aboutArtist(id: String)
    /** A full-screen feed of an artist's songs, one per screen, each playing a short clip. */
    fun preview(artistId: String)
    /** The same feed for an album's songs. */
    fun albumPreview(albumId: String)
    fun playlistPreview(playlistId: String)
    /** The same feed for a genre's songs, starting with one from the album whose cover is [coverArt]. */
    fun genrePreview(genre: String, coverArt: String?)
    /** Design a cover for a playlist. */
    fun coverDesigner(playlistId: String)
    fun playlist(id: String)
    fun albums(type: String)
    fun genre(name: String)
    fun starredSongs()
    /** Pick a cover for an album ([kind] "album") or a photo for an artist ("artist"). */
    fun artwork(kind: String, id: String)
    fun vibe()
    /** What you've listened to. */
    fun stats()
    /** What's on the server: how big it is, how it grew, what it's made of. */
    fun collection()
    /** Floe Rewind for [period]: "2026" or "2026-11". */
    fun rewind(period: String)
    /** Your top songs of a year: "2026", or "2026/discoveries", "2026/timeline", "2026/deep". */
    fun topSongs(key: String)
    /** A free audiobook's page, by its Internet Archive id. */
    fun book(id: String)
    /** A list of free audiobooks: "popular", a subject's name, or "search:<words>". */
    fun books(key: String)
    /** What's New: releases from the artists you follow. */
    fun whatsNew()
    /** Monochrome's new and popular music in a genre: a key from [com.floe.app.ui.screens.exploreKey]. */
    fun explore(key: String) {}
    fun equalizer()
    /** What Floe's space on the phone goes on. */
    fun storageDetails()
    /** The Your Library tab. */
    fun library() {}
    /** A folder of playlists in Your Library, kept on the phone. */
    fun folder(id: String)
    /** A podcast's page, by its id ([com.floe.app.api.Show.id]). */
    fun podcast(id: String)
    /** Podcasts to find: search and the charts. */
    fun podcasts()
    /** The internet radio stations on your server. */
    fun stations()
    fun nowPlaying()
    fun queue()
    fun settings()
    fun back()
}

val LocalNav = staticCompositionLocalOf<Nav> { error("No Nav") }

/** How many times the Home tab has been tapped: Home goes back to All when it changes. */
val LocalHomeTaps = androidx.compose.runtime.compositionLocalOf { 0 }

/** How many times the Search tab has been tapped: Search leaves its typing page when it changes. */
val LocalSearchTaps = androidx.compose.runtime.compositionLocalOf { 0 }

/** Opens the side menu, where the theme has one (the avatar then opens it); null where it doesn't. */
val LocalSideMenu = androidx.compose.runtime.compositionLocalOf<(() -> Unit)?> { null }

/** The app's name in the same bold serif as the other Gildroid apps. */
@Composable
fun AppTitle(text: String = "Floe") {
    Text(text, style = tabTitleStyle(), fontFamily = TitleFont)
}

/**
 * A tab's title: large, and in a theme that leads with the account's initial, larger and
 * tighter still, like a streaming app's.
 */
@Composable
fun tabTitleStyle(): androidx.compose.ui.text.TextStyle =
    if (LocalFloeStyle.current.layout.initialAvatar) {
        // Encore, measured against Spotify: about 24sp, bold.
        if (LocalFloeStyle.current.layout.listHeader == "find") MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = (-0.4).sp)
        else MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
    } else {
        MaterialTheme.typography.headlineMedium.copy(fontWeight = TitleWeight)
    }

/** A section's heading: bigger and bolder in a theme that leads with the account's initial. */
@Composable
fun shelfTitleStyle(): androidx.compose.ui.text.TextStyle =
    if (LocalFloeStyle.current.layout.initialAvatar) {
        // Measured against Spotify (2026-12-16 recording): 19.5sp, bold; "Your playlists" 115dp across.
        MaterialTheme.typography.headlineSmall.copy(fontSize = 19.5.sp, lineHeight = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = (-0.3).sp)
    } else {
        MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    }

/** A round filter button: solid accent when chosen, a grey pill when not. */
@Composable
fun Pill(label: String, selected: Boolean, compact: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Encore, measured against Spotify: Home's chips are lighter with wider padding; Your
    // Library's ([compact]) keep the tile grey, with smaller type and less padding.
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    Box(
        Modifier
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (selected) scheme.primary else if (encore && !compact) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            // Home's chips are 32dp tall on Spotify.
            .padding(horizontal = if (encore) (if (compact) 10.dp else 16.dp) else 14.dp, vertical = if (encore && !compact) 6.dp else 7.dp),
    ) {
        Text(
            label,
            // Home's on Encore: 13.5sp, measured against Spotify's (2026-12-17; 14sp was 4% big).
            style = if (encore && compact) MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)
            else if (encore) MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp)
            else MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
        )
    }
}

/** Whether [isSource] may say yes here: Home turns it off unless "Highlight what's playing" is on. */
val LocalShowPlaying = androidx.compose.runtime.compositionLocalOf { true }

/** Whether what's playing was started from [kind] [name] (an album, a playlist), playing or paused. */
@Composable
fun isSource(kind: String, name: String): Boolean {
    if (!LocalShowPlaying.current) return false
    val state by LocalFloe.current.player.state.collectAsState()
    val s = state.source
    return s != null && s.kind == kind && s.name == name
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    if (LocalFloeStyle.current.layout.groupedSettings) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(start = 28.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        )
    } else {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        )
    }
}

/**
 * A titled group of settings: a plain list, or a rounded card when the theme groups them
 * (the rows inside take the card's colour).
 */
@Composable
fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionHeader(title)
    val style = LocalFloeStyle.current
    if (!style.layout.groupedSettings) {
        Column(content = content)
        return
    }
    val card = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .clip(style.groupShape)
            .background(card)
            .edges(style.groupShape)
            .padding(vertical = 4.dp),
    ) {
        MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(surface = card)) { Column(content = content) }
    }
}

/** "0:07", "3:25", "1:02:09". */
fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** "42 min", "1 hr 12 min". */
fun formatLength(seconds: Int): String {
    val m = (seconds + 30) / 60
    return if (m >= 60) "${m / 60} hr ${m % 60} min" else "$m min"
}

/** An album's release date for reading: "12 September 2008", "September 2008" or "2008". */
fun releaseText(date: String?, year: Int?): String? {
    val parts = date?.split("-")?.mapNotNull { it.toIntOrNull() }.orEmpty()
    if (parts.isEmpty()) return year?.toString()
    val month = parts.getOrNull(1)?.let { java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) }
    return when {
        month == null -> "${parts[0]}"
        parts.size < 3 -> "$month ${parts[0]}"
        else -> "${parts[2]} $month ${parts[0]}"
    }
}

/**
 * Release dates found for those of [albums] the server gives no full day for (see ReleaseDates), by
 * album id: those found before at once, the rest as they come.
 */
@Composable
fun rememberFoundDates(albums: List<com.floe.app.api.Album>): Map<String, String> {
    val app = LocalFloe.current
    val lacking = androidx.compose.runtime.remember(albums) { albums.filter(app.releaseDates::lacks) }
    val start = androidx.compose.runtime.remember(lacking) { lacking.mapNotNull { a -> app.releaseDates.cached(a)?.let { a.id to it } }.toMap() }
    val found = androidx.compose.runtime.produceState(start, lacking) {
        val m = start.toMutableMap()
        for (a in lacking) {
            if (a.id in m) continue
            app.releaseDates.of(a)?.let { m[a.id] = it; value = m.toMap() }
        }
    }
    return found.value
}

/** This album with the date [found] for it, when its server gave no full day. */
fun com.floe.app.api.Album.datedWith(found: Map<String, String>): com.floe.app.api.Album =
    if ((releaseDate?.length ?: 0) < 10) found[id]?.let { copy(releaseDate = it, year = it.take(4).toIntOrNull()) } ?: this else this

/**
 * The release date for an album's header, short as Spotify writes it ("Oct 4, 1990" in English,
 * in the phone's own way elsewhere); the month and year, or the year, when that's all there is.
 */
fun releaseShort(date: String?, year: Int?): String? {
    val parts = date?.split("-")?.mapNotNull { it.toIntOrNull() }.orEmpty()
    val locale = java.util.Locale.getDefault()
    return runCatching {
        when (parts.size) {
            0 -> year?.toString()
            1 -> "${parts[0]}"
            2 -> java.time.YearMonth.of(parts[0], parts[1]).format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", locale))
            // As Spotify: this year's releases by the day alone ("Jan 19").
            else -> java.time.LocalDate.of(parts[0], parts[1], parts[2]).let { day ->
                if (day.year == java.time.Year.now().value) day.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", locale))
                else day.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(locale))
            }
        }
    }.getOrElse { parts.firstOrNull()?.toString() ?: year?.toString() }
}

fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

/** An album cover from the server, with a note in its place until it loads (or if there's none). */
@Composable
fun Cover(
    coverArt: String?,
    size: Dp?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    fallback: String? = null,
) {
    val app = LocalFloe.current
    val server = app.settings.server.value
    val px = with(LocalDensity.current) { (size ?: 320.dp).roundToPx() }.coerceIn(64, 1200)
    // Ask for a few standard sizes only, so the server and the cache keep fewer copies
    // (and Save all covers has fetched the ones that show).
    val ask = coverSize(px)
    val overrides by app.artwork.overrides.collectAsState()
    val picked = com.floe.app.data.ArtworkStore.pick(overrides, coverArt)
    Box(
        (if (size != null) modifier.size(size) else modifier)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        // On Encore, as on Spotify, a cover on its way shows an outline of a picture; the note
        // is for one that has no picture.
        var gaveUp by remember(coverArt, picked) { mutableStateOf(false) }
        // An audiobook's cover, or a Monochrome one, is an address of its own.
        val direct = coverArt?.startsWith("https://") == true
        // A Monochrome id with no cover picture yet is only a key for a chosen one, not a
        // server cover id to ask the server for.
        val monoKey = coverArt?.let { com.floe.app.api.Monochrome.isId(it) } == true
        val coming = LocalFloeStyle.current.layout.listHeader == "find" &&
            (direct || picked != null || (server != null && coverArt != null && !monoKey)) && coverArt != null && !gaveUp
        Icon(
            if (coming) Icons.Outlined.Image else Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxSize(if (coming) 0.36f else 0.4f),
        )
        if (direct && picked == null) {
            AsyncImage(
                model = coverArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { gaveUp = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (coverArt != null && (picked != null || (server != null && !monoKey))) {
            // A picked picture first (a smaller copy, then as picked). Then a direct cover, if
            // it has one, and the server's: any size already on the phone, so a saved cover shows
            // at once even if it's not the size asked for, and only then the network (the size
            // asked for, then the ones Save all covers keeps). A picture that won't load never
            // leaves the cover empty.
            val tries = remember(picked, coverArt, ask, server, direct, monoKey, fallback) {
                val sizes = if (server != null && !monoKey) listOf(ask, COVER_LARGE, COVER_SMALL).distinct().map { server.coverUrl(coverArt, it) } else emptyList()
                // Then [fallback], the same way, if the server has no picture for [coverArt].
                val backup = fallback?.takeIf { it != coverArt && server != null && !com.floe.app.api.Monochrome.isId(it) }
                    ?.let { f -> listOf(ask, COVER_LARGE, COVER_SMALL).distinct().mapNotNull { server?.coverUrl(f, it) } }.orEmpty()
                listOfNotNull(picked?.let(ArtworkSources::wikimediaSized), picked).distinct().map { it to false } +
                    (if (direct) listOf(coverArt to false) else emptyList()) +
                    sizes.map { it to true } + sizes.map { it to false } + backup.map { it to true } + backup.map { it to false }
            }
            if (tries.isNotEmpty()) {
                var at by remember(tries) { mutableIntStateOf(0) }
                val (url, phoneOnly) = tries[at.coerceIn(0, tries.lastIndex)]
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(url)
                        .apply { if (phoneOnly) networkCachePolicy(CachePolicy.DISABLED) }
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { if (at < tries.lastIndex) at++ else gaveUp = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** The cover sizes Floe asks for, in pixels: [COVER_SMALL] and [COVER_LARGE] cover almost everything. */
const val COVER_SMALL = 300
const val COVER_LARGE = 600

fun coverSize(px: Int): Int = when {
    px <= COVER_SMALL -> COVER_SMALL
    // Up to half again as big, the saved 600 still looks sharp; only the biggest covers need more.
    px <= COVER_LARGE * 3 / 2 -> COVER_LARGE
    else -> 1200
}

/** What screens in the back stack last loaded, by their saved token; the least recently used go. */
private object LoaderMemory {
    private val kept = object : LinkedHashMap<String, Load.Ready<*>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Load.Ready<*>>?) = size > 60
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> get(token: String): Load<T>? = synchronized(kept) { kept[token] as Load.Ready<T>? }

    fun put(token: String, value: Load.Ready<*>) = synchronized(kept) { kept[token] = value }
}

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Failed(val message: String) : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

class Loader<T>(val state: Load<T>, val refreshing: Boolean, val reload: () -> Unit) {
    val value: T? get() = (state as? Load.Ready<T>)?.value
}

/**
 * Loads something from the server for a screen, again when [keys] change or on
 * [Loader.reload]. A reload keeps what's showing until the new data comes.
 */
@Composable
fun <T> rememberLoader(vararg keys: Any?, load: suspend () -> T): Loader<T> {
    // A screen you go back to shows what it had at once, so its lists keep their scroll position;
    // it's then asked for again quietly.
    val token = rememberSaveable(*keys) { java.util.UUID.randomUUID().toString() }
    var attempt by remember(*keys) { mutableIntStateOf(0) }
    var state by remember(*keys) { mutableStateOf<Load<T>>(LoaderMemory.get(token) ?: Load.Loading) }
    var refreshing by remember(*keys) { mutableStateOf(false) }
    val latest by rememberUpdatedState(load)
    val app = LocalFloe.current
    LaunchedEffect(state) { (state as? Load.Ready<T>)?.let { LoaderMemory.put(token, it) } }
    LaunchedEffect(attempt, *keys) {
        val had = state is Load.Ready
        // Coming back to a screen: no pull-to-refresh spinner, only when you asked.
        val quiet = attempt == 0
        // First visit: show what the server said last time at once, then ask it again quietly.
        val fromPhone = !had && try {
            state = Load.Ready(withContext(com.floe.app.api.FromPhoneOnly) { latest() })
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (had) refreshing = !quiet else if (!fromPhone) state = Load.Loading
        try {
            state = Load.Ready(latest())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = e.message ?: "Something went wrong."
            // Offline with something kept: keep showing it without complaint.
            if (had) { if (!quiet) app.say(message) } else if (!fromPhone) state = Load.Failed(message)
        } finally {
            refreshing = false
        }
    }
    return Loader(state, refreshing) { attempt++ }
}

/**
 * Shows [loader]'s data, or what went wrong with a way to try again; while it loads, [loading]
 * (grey stand-ins of what's coming) or else a spinner.
 */
@Composable
fun <T> Loaded(loader: Loader<T>, modifier: Modifier = Modifier, loading: (@Composable () -> Unit)? = null, content: @Composable (T) -> Unit) {
    when (val s = loader.state) {
        is Load.Loading -> if (loading != null) Box(modifier.fillMaxSize()) { loading() }
        else Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is Load.Failed -> Problem(s.message, modifier, onRetry = loader.reload)
        is Load.Ready -> content(s.value)
    }
}

@Composable
fun Problem(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onRetry) { Text("Try again") }
        }
    }
}

/** A friendly empty state. */
@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** The account's initial in a circle; tap it for Settings. */
@Composable
fun Avatar(size: androidx.compose.ui.unit.Dp = 34.dp, onClick: (() -> Unit)? = null) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val chosen by app.settings.displayName.collectAsState()
    val user = chosen.ifEmpty { app.settings.server.value?.user.orEmpty() }
    val stamp by app.settings.profileStamp.collectAsState()
    val tap = onClick ?: LocalSideMenu.current ?: nav::settings
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = tap),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        if (stamp > 0L) {
            // Your picture, keyed by when it was set so a new one replaces the old at once.
            val context = androidx.compose.ui.platform.LocalContext.current
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(com.floe.app.data.ProfilePicture.file(context))
                    .memoryCacheKey("profile-$stamp")
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .build(),
                contentDescription = "Your profile picture",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                user.firstOrNull()?.uppercase() ?: "F",
                style = if (size > 40.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
        }
    }
}

/**
 * How much of the bottom the mini player and tab bar cover when a screen runs underneath them
 * ([ThemeSpec.Layout.navBar] "fade"); zero otherwise. Scrolling content adds it to its bottom
 * padding so its last items can still be scrolled clear.
 */
val LocalBottomInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

/**
 * Fades a horizontally scrolling row out at its edges rather than cutting it off sharply: the
 * start over [start] and the end over [end] (0 for none), each only once there's more of the
 * row that way, growing in over the first stretch of scrolling so nothing jumps.
 */
fun Modifier.fadingEdges(scroll: androidx.compose.foundation.ScrollState, start: Dp = 24.dp, end: Dp = 24.dp): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fs = start.toPx()
        val fe = end.toPx()
        val a = if (fs > 0f) (scroll.value / fs).coerceIn(0f, 1f) else 0f
        val b = if (fe > 0f) ((scroll.maxValue - scroll.value) / fe).coerceIn(0f, 1f) else 0f
        if (a > 0f) drawRect(
            Brush.horizontalGradient(0f to Color.Black.copy(alpha = 1f - a), 1f to Color.Black, startX = 0f, endX = fs),
            size = androidx.compose.ui.geometry.Size(fs, size.height),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
        if (b > 0f) drawRect(
            Brush.horizontalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - b), startX = size.width - fe, endX = size.width),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - fe, 0f),
            size = androidx.compose.ui.geometry.Size(fe, size.height),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }

/** One line of [text] that shrinks until it fits its width, rather than being cut off; it's drawn once it fits. */
@Composable
fun FitText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
) {
    var scale by remember(text, style) { mutableStateOf(1f) }
    var fits by remember(text, style) { mutableStateOf(false) }
    Text(
        text,
        style = style.copy(fontSize = style.fontSize * scale),
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.drawWithContent { if (fits) drawContent() },
        onTextLayout = { r -> if (r.didOverflowWidth && scale > 0.4f) scale *= 0.9f else fits = true },
    )
}
