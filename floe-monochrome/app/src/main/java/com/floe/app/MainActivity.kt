package com.floe.app

import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import com.floe.app.ui.components.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.NavigationBarItemDefaults
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.DrawerValue
import com.floe.app.ui.components.FloeIcons
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.floe.app.data.ThemeMode
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.MiniPlayer
import com.floe.app.ui.components.Nav
import com.floe.app.ui.screens.AlbumScreen
import com.floe.app.ui.screens.RewindScreen
import com.floe.app.ui.screens.StatsScreen
import com.floe.app.ui.screens.CollectionScreen
import com.floe.app.ui.screens.AlbumsScreen
import com.floe.app.ui.screens.ArtistScreen
import com.floe.app.ui.screens.HomeScreen
import com.floe.app.ui.screens.LibraryScreen
import com.floe.app.ui.screens.LoginScreen
import com.floe.app.ui.screens.NowPlayingScreen
import com.floe.app.ui.screens.PlaylistScreen
import com.floe.app.ui.screens.QueueScreen
import com.floe.app.ui.screens.SearchScreen
import com.floe.app.ui.screens.SettingsScreen
import com.floe.app.ui.screens.GenreScreen
import com.floe.app.ui.screens.StarredSongsScreen
import com.floe.app.ui.screens.VibeScreen
import com.floe.app.ui.screens.ArtworkScreen
import com.floe.app.ui.theme.FloeTheme
import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.ui.components.themeGlow

class MainActivity : ComponentActivity() {
    /** Set when the notification asks for the full player. */
    private var openPlayer by mutableStateOf(false)
    private var openWhatsNew by mutableStateOf(false)
    private var openPodcast by mutableStateOf<String?>(null)
    // Something from Monochrome that Floe (which can't play it) handed over: "album:<id>", "artist:<id>" or "song:<JSON>".
    private var openItem by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // See-through system bars, with no scrim behind the phone's buttons: the tab bar's fade
        // carries on under them, as on Spotify.
        enableEdgeToEdge(
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        val app = application as FloeApp
        val settings = app.settings
        if (savedInstanceState == null) {
            openPlayer = intent.getBooleanExtra(EXTRA_NOW_PLAYING, false)
            openWhatsNew = intent.getBooleanExtra(com.floe.app.data.ReleaseWorker.OPEN, false)
            openPodcast = intent.getStringExtra(com.floe.app.data.ReleaseWorker.OPEN_PODCAST)
            openItem = intent.getStringExtra(EXTRA_OPEN_ITEM)
        }

        // After a crash, show only the report, without starting anything that might
        // crash again, so it can always be copied. "Continue" starts the app normally.
        val lastCrash = CrashLog.take(this)
        if (lastCrash != null) {
            setContent {
                FloeTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = settings.dynamicColor.value) {
                    Surface { CrashScreen(lastCrash, onContinue = ::recreate) }
                }
            }
            return
        }

        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            val accent by settings.accent.collectAsStateWithLifecycle()
            val server by settings.server.collectAsStateWithLifecycle()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val theme by app.themes.current.collectAsStateWithLifecycle()
            FloeTheme(theme, wantDark = dark, dynamicColor = dynamicColor, floeBlue = com.floe.app.ui.theme.accentBlue(accent)) {
                CompositionLocalProvider(LocalFloe provides app) {
                    Surface {
                        if (server == null) LoginScreen(app) else FloeUi(app, openPlayer, onPlayerOpened = { openPlayer = false }, openWhatsNew, onWhatsNewOpened = { openWhatsNew = false }, openPodcast, onPodcastOpened = { openPodcast = null }, openItem, onItemOpened = { openItem = null })
                        // Christmas, when it's on: snow and lights over everything, taking no touches.
                        if (app.settings.christmas.collectAsStateWithLifecycle().value) com.floe.app.ui.components.ChristmasOverlay()
                        com.floe.app.ui.components.CanvasPicker()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val app = application as FloeApp
        app.player.connect()
        // What another device was playing, and what changed there.
        app.handOver.look()
        app.sync.start(maxAgeMs = 10 * 60_000L)
    }

    override fun onStop() {
        super.onStop()
        // What changed here goes to your other devices as you leave.
        (application as FloeApp).sync.start(maxAgeMs = 60_000L)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_NOW_PLAYING, false)) openPlayer = true
        if (intent.getBooleanExtra(com.floe.app.data.ReleaseWorker.OPEN, false)) openWhatsNew = true
        intent.getStringExtra(com.floe.app.data.ReleaseWorker.OPEN_PODCAST)?.let { openPodcast = it }
        intent.getStringExtra(EXTRA_OPEN_ITEM)?.let { openItem = it }
    }

    /** Ask for the fastest refresh rate at the current resolution, so 90/120 Hz screens stay smooth. */
    @Suppress("DEPRECATION")
    private fun requestHighestRefreshRate() {
        val screen: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display ?: return
        } else {
            windowManager.defaultDisplay ?: return
        }
        val current = screen.mode
        val best = screen.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        if (window.attributes.preferredDisplayModeId == best.modeId) return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    companion object {
        const val EXTRA_NOW_PLAYING = "com.floe.app.NOW_PLAYING"
        /** What Floe hands over to open here (its data/OnlyOnMonochrome.kt). */
        const val EXTRA_OPEN_ITEM = "com.floe.app.OPEN_ITEM"
    }
}

private const val ROUTE_HOME = "home"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_NOW = "now"
private const val ROUTE_QUEUE = "queue"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ALBUM = "album/"
private const val ROUTE_ARTIST = "artist/"
private const val ROUTE_RELEASES = "releases/"
private const val ROUTE_ABOUT = "about/"
private const val ROUTE_PREVIEW = "preview/"
private const val ROUTE_DESIGN = "design/"
private const val ROUTE_PLAYLIST = "playlist/"
private const val ROUTE_ALBUMS = "albums/"
private const val ROUTE_GENRE = "genre/"
private const val ROUTE_STARRED = "starred"
private const val ROUTE_VIBE = "vibe"
private const val ROUTE_ARTWORK = "artwork/"
private const val ROUTE_STATS = "stats"
private const val ROUTE_COLLECTION = "collection"
private const val ROUTE_REWIND = "rewind/"
private const val ROUTE_TOP_SONGS = "topsongs/"
private const val ROUTE_PREMIUM = "premium"
private const val ROUTE_BOOK = "book/"
private const val ROUTE_BOOKS = "books/"
private const val ROUTE_WHATS_NEW = "whats-new"
private const val ROUTE_STORAGE = "storage-details"
private const val ROUTE_EQUALIZER = "equalizer"
private const val ROUTE_FOLDER = "folder/"
private const val ROUTE_PODCAST = "podcast/"
private const val ROUTE_PODCASTS = "podcasts"
private const val ROUTE_STATIONS = "stations"
private const val ROUTE_EXPLORE = "explore/"

/** The tabs, with Material's icons and, for the fading tab bar, Floe's own line drawings. */
private enum class Tab(
    val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector,
    val lineIcon: ImageVector, val lineSelectedIcon: ImageVector,
) {
    HOME(ROUTE_HOME, "Home", Icons.Outlined.Home, Icons.Filled.Home, FloeIcons.Home, FloeIcons.HomeFilled),
    SEARCH(ROUTE_SEARCH, "Search", Icons.Outlined.Search, Icons.Filled.Search, FloeIcons.Search, FloeIcons.SearchBold),
    LIBRARY(ROUTE_LIBRARY, "Your Library", Icons.Outlined.LibraryMusic, Icons.Filled.LibraryMusic, FloeIcons.Library, FloeIcons.LibraryFilled),
}

@Composable
private fun FloeUi(app: FloeApp, openPlayer: Boolean, onPlayerOpened: () -> Unit, openWhatsNew: Boolean = false, onWhatsNewOpened: () -> Unit = {}, openPodcast: String? = null, onPodcastOpened: () -> Unit = {}, openItem: String? = null, onItemOpened: () -> Unit = {}) {
    val stack = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(ROUTE_HOME) }
    val stateHolder = rememberSaveableStateHolder()
    // Leaving a tab forgets where you were in it: coming back to Home, Search or Your Library
    // starts at the top, with no search typed in.
    val tabRoot = stack.firstOrNull()
    LaunchedEffect(tabRoot) { Tab.entries.forEach { if (it.route != tabRoot) stateHolder.removeState(it.route) } }
    // And leaving a page any other way (Back, or a tab tapped) forgets it too: open that album or
    // playlist again later and it starts at the top. Only what's still behind you on the way back
    // keeps its place.
    val visited = remember { mutableSetOf<String>() }
    val onStack = stack.toList()
    LaunchedEffect(onStack) {
        visited.filter { it !in onStack }.forEach { stateHolder.removeState(it); visited.remove(it) }
    }
    val snackbar = remember { SnackbarHostState() }
    val playerState by app.player.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { app.messages.collect { snackbar.showSnackbar(it) } }

    fun goTo(route: String) {
        if (stack.last() != route) stack.add(route)
    }
    // The tabs you've been to, latest last, as Spotify keeps them: Back goes to the tab before,
    // not straight Home (Library, then Search, then Back is Library again). Run out, Back goes Home.
    val tabTrail = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(ROUTE_HOME) }
    // Each tap on the Home tab, so Home can go back to its All chip as Spotify's does.
    val homeTaps = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // And on the Search tab, so Search can leave its typing page.
    val searchTaps = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    fun selectTab(route: String) {
        if (route == ROUTE_HOME) homeTaps.intValue++
        if (route == ROUTE_SEARCH) searchTaps.intValue++
        stack.clear(); stack.add(route)
        tabTrail.remove(route)
        tabTrail.add(route)
    }
    fun goBack() {
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            tabTrail.size > 1 -> { tabTrail.removeAt(tabTrail.lastIndex); stack[0] = tabTrail.last() }
            else -> { stack[0] = ROUTE_HOME; tabTrail.clear(); tabTrail.add(ROUTE_HOME) }
        }
    }
    // Turning the joke Premium tab off while on it goes Home.
    val premiumOn by app.settings.premiumTab.collectAsStateWithLifecycle()
    LaunchedEffect(premiumOn) {
        if (!premiumOn && ROUTE_PREMIUM in stack) {
            stack.clear(); stack.add(ROUTE_HOME)
            tabTrail.remove(ROUTE_PREMIUM)
        }
    }
    val nav = remember {
        object : Nav {
            // An audiobook's chapters name the book as their album: that opens the book.
            override fun album(id: String) =
                if (com.floe.app.api.Audiobooks.isBook(id)) goTo(ROUTE_BOOK + com.floe.app.api.Audiobooks.bookOf(id))
                else if (com.floe.app.api.Podcasts.isEpisode(id)) goTo(ROUTE_PODCAST + com.floe.app.api.Podcasts.showOf(id))
                else goTo(ROUTE_ALBUM + id)
            override fun book(id: String) = goTo(ROUTE_BOOK + id)
            override fun books(key: String) = goTo(ROUTE_BOOKS + key)
            override fun whatsNew() = goTo(ROUTE_WHATS_NEW)
            override fun explore(key: String) = goTo(ROUTE_EXPLORE + key)
            override fun equalizer() = goTo(ROUTE_EQUALIZER)
            override fun storageDetails() = goTo(ROUTE_STORAGE)
            override fun folder(id: String) = goTo(ROUTE_FOLDER + id)
            override fun podcast(id: String) = goTo(ROUTE_PODCAST + id)
            override fun podcasts() = goTo(ROUTE_PODCASTS)
            override fun stations() = goTo(ROUTE_STATIONS)
            override fun library() = selectTab(ROUTE_LIBRARY)
            override fun artist(id: String) = goTo(ROUTE_ARTIST + id)
            override fun releases(artistId: String) = goTo(ROUTE_RELEASES + artistId)
            override fun aboutArtist(id: String) = goTo(ROUTE_ABOUT + id)
            override fun preview(artistId: String) = goTo(ROUTE_PREVIEW + artistId)
            override fun albumPreview(albumId: String) = goTo(ROUTE_PREVIEW + "album:" + albumId)
            override fun playlistPreview(playlistId: String) = goTo(ROUTE_PREVIEW + "playlist:" + playlistId)
            override fun genrePreview(genre: String, coverArt: String?) = goTo(ROUTE_PREVIEW + "genre:" + (coverArt ?: "") + "|" + genre)
            override fun coverDesigner(playlistId: String) = goTo(ROUTE_DESIGN + playlistId)
            override fun playlist(id: String) = goTo(ROUTE_PLAYLIST + id)
            override fun albums(type: String) = goTo(ROUTE_ALBUMS + type)
            override fun genre(name: String) = goTo(ROUTE_GENRE + name)
            override fun starredSongs() = goTo(ROUTE_STARRED)
            override fun vibe() = goTo(ROUTE_VIBE)
            override fun stats() = goTo(ROUTE_STATS)
            override fun collection() = goTo(ROUTE_COLLECTION)
            override fun rewind(period: String) = goTo(ROUTE_REWIND + period)
            override fun topSongs(key: String) = goTo(ROUTE_TOP_SONGS + key)
            override fun artwork(kind: String, id: String) = goTo("$ROUTE_ARTWORK$kind/$id")
            override fun nowPlaying() = goTo(ROUTE_NOW)
            override fun queue() = goTo(ROUTE_QUEUE)
            override fun settings() = goTo(ROUTE_SETTINGS)
            override fun back() = goBack()
        }
    }
    LaunchedEffect(openWhatsNew) {
        if (openWhatsNew) { goTo(ROUTE_WHATS_NEW); onWhatsNewOpened() }
    }
    LaunchedEffect(openItem) {
        val item = openItem ?: return@LaunchedEffect
        val kind = item.substringBefore(':')
        val rest = item.substringAfter(':', "")
        when (kind) {
            "album" -> goTo(ROUTE_ALBUM + rest)
            "artist" -> goTo(ROUTE_ARTIST + rest)
            "song" -> runCatching { com.floe.app.api.Song.from(org.json.JSONObject(rest)) }.getOrNull()?.let { song ->
                com.floe.app.api.Monochrome.rememberSongs(listOf(song))
                app.player.play(listOf(song), source = com.floe.app.player.PlaySource("Radio", "${song.title} Radio"))
            }
        }
        onItemOpened()
    }
    LaunchedEffect(openPodcast) {
        openPodcast?.let { goTo(ROUTE_PODCAST + it); onPodcastOpened() }
    }
    LaunchedEffect(openPlayer, playerState.current != null) {
        if (openPlayer && playerState.current != null) {
            goTo(ROUTE_NOW)
            onPlayerOpened()
        }
    }

    BackHandler(enabled = stack.size > 1 || tabTrail.size > 1 || stack[0] != ROUTE_HOME, onBack = ::goBack)

    val top = stack.last()
    // The player is a sheet over the screens, the queue (opened from it) with it; the route
    // under them is what the screens show.
    val queueOverPlayer = top == ROUTE_QUEUE && stack.getOrNull(stack.lastIndex - 1) == ROUTE_NOW
    val sheetOpen = top == ROUTE_NOW || queueOverPlayer
    val route = stack.subList(0, stack.size - (if (queueOverPlayer) 2 else if (top == ROUTE_NOW) 1 else 0)).lastOrNull { it != ROUTE_NOW } ?: ROUTE_HOME
    val sheetScope = rememberCoroutineScope()
    val sheet = remember { com.floe.app.ui.components.PlayerSheet(sheetScope) }
    val encoreSheet = LocalFloeStyle.current.layout.listHeader == "find"
    sheet.quickOpen = encoreSheet
    sheet.onOpen = { goTo(ROUTE_NOW) }
    sheet.onClose = { if (stack.last() == ROUTE_NOW) goBack() }
    LaunchedEffect(sheetOpen) { if (sheet.aimedOpen != sheetOpen) sheet.animateTo(sheetOpen) }
    val sheetShown by remember { derivedStateOf { sheet.hidden.value < 1f } }
    val full = route == ROUTE_NOW || route.startsWith(ROUTE_REWIND) || route.startsWith(ROUTE_PREVIEW) || route.startsWith(ROUTE_DESIGN)
    // A theme that leads with the avatar has a side menu: tap the avatar or swipe right on a tab.
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val hasMenu = LocalFloeStyle.current.layout.initialAvatar
    BackHandler(enabled = drawer.isOpen) { drawerScope.launch { drawer.close() } }
    // The Create tab's menu, and naming a playlist made from it.
    val creating = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    // The Create tab's plus turning into the menu's close button, as Spotify's: about 400ms open,
    // a quicker 260ms closed; where the plus is, in the window, so the button starts just there.
    val createTurn by androidx.compose.animation.core.animateFloatAsState(
        if (creating.targetState) 1f else 0f,
        androidx.compose.animation.core.tween(
            if (creating.targetState) 400 else 260,
            easing = if (creating.targetState) androidx.compose.animation.core.FastOutSlowInEasing else androidx.compose.animation.core.LinearOutSlowInEasing,
        ),
        label = "create-turn",
    )
    var createAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    val trackCreate = Modifier.onGloballyPositioned { c ->
        val p = c.positionInWindow()
        createAt = androidx.compose.ui.geometry.Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)
    }
    var naming by remember { mutableStateOf(false) }
    CompositionLocalProvider(
        LocalNav provides nav,
        com.floe.app.ui.components.LocalHomeTaps provides homeTaps.intValue,
        com.floe.app.ui.components.LocalSearchTaps provides searchTaps.intValue,
        com.floe.app.ui.components.LocalPlayerSheet provides sheet,
        com.floe.app.ui.components.LocalSideMenu provides if (hasMenu) ({ drawerScope.launch { drawer.open() }; Unit }) else null,
    ) {
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = hasMenu && !sheetOpen && (drawer.isOpen || depth(route) == 0),
        drawerContent = {
            if (hasMenu) {
                ModalDrawerSheet(
                    drawerContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    drawerShape = androidx.compose.ui.graphics.RectangleShape,
                    windowInsets = WindowInsets(0),
                    modifier = Modifier.fillMaxWidth(0.86f),
                ) {
                    com.floe.app.ui.screens.SideMenu(close = { drawerScope.launch { drawer.close() } })
                }
            }
        },
    ) {
        val layout = LocalFloeStyle.current.layout
        val glow = layout.glow
        Box(Modifier.fillMaxSize().onSizeChanged { sheet.height = it.height.toFloat().coerceAtLeast(1f) }) {
        Scaffold(
            // With a glow, the screens sit on it rather than on a plain background.
            modifier = if (glow == "none") Modifier else Modifier.themeGlow(glow, playerState.current?.coverArt, layout.glowStrength, layout.glowMotion == "drift", playerState.playing),
            containerColor = if (glow == "none") MaterialTheme.colorScheme.background else Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!full) {
                    val fade = LocalFloeStyle.current.layout.navBar == "fade"
                    // "fade": the bar has no panel of its own, just a darkening toward the bottom.
                    // Spotify's fade, measured on a blank screen of its (2026-12-16): it hangs from the
                    // tabs, not the mini player. Clear 32dp above the tabs' top, half dark at that top,
                    // 0.72 16dp into the tabs, 0.83 by 31dp, then 0.94 at the very bottom.
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val navInset = WindowInsets.navigationBars.getBottom(density).toFloat()
                    Column(
                        if (fade) {
                            Modifier.drawBehind {
                                val bar = 52.dp.toPx() + navInset
                                val length = bar + 32.dp.toPx()
                                val top = size.height - length
                                fun at(fromTop: Float) = (fromTop / length).coerceIn(0f, 1f)
                                val stops = listOf(
                                    0f to 0f,
                                    at(16.dp.toPx()) to 0.17f,
                                    at(32.dp.toPx()) to 0.5f,
                                    at(48.dp.toPx()) to 0.72f,
                                    at(63.dp.toPx()) to 0.83f,
                                    maxOf(at(63.dp.toPx()), 1f - 27.dp.toPx() / length) to 0.89f,
                                    1f to 0.94f,
                                ).map { (f, a) -> f to Color.Black.copy(alpha = a) }.toTypedArray()
                                drawRect(
                                    Brush.verticalGradient(*stops, startY = top, endY = size.height),
                                    topLeft = androidx.compose.ui.geometry.Offset(0f, top),
                                    size = androidx.compose.ui.geometry.Size(size.width, length),
                                )
                            }
                        } else Modifier,
                    ) {
                        if (route != ROUTE_QUEUE) { com.floe.app.ui.components.HandOverCard(); MiniPlayer() }
                        if (app.connectOpen.collectAsState().value) com.floe.app.ui.components.ConnectSheet(onDismiss = { app.showConnect(false) })
                        val premium = app.settings.premiumTab.collectAsState().value
                        val tabIcon = 26.dp
                        // Measured against Spotify's (2026-12-17): the labels were 1dp low at 14.5dp.
                        val labelAt = if (premium) Modifier.paddingFromBaseline(top = 13.5.dp) else Modifier
                        // Spotify's tap, measured at 30fps: nothing while held; on letting go the
                        // whole tab, icon and label, dips to 91% in 100ms and comes back in 130ms,
                        // already showing its chosen icon.
                        val tabScope = rememberCoroutineScope()
                        fun bounce(scale: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>) {
                            tabScope.launch {
                                scale.animateTo(0.91f, androidx.compose.animation.core.tween(100, easing = androidx.compose.animation.core.LinearEasing))
                                scale.animateTo(1f, androidx.compose.animation.core.tween(130, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
                            }
                        }
                        if (fade) {
                            // A compact bar of plain icons and small labels, on the fade.
                            // Measured against Spotify: a shorter bar, its labels close above the system bar.
                            // With the Premium tab, five tabs spaced as Spotify's five (measured from a screenshot at
                            // 3px a dp): icons 6.5dp below the bar's top, labels' baselines 14.5dp under them.
                            Row(Modifier.fillMaxWidth().navigationBarsPadding().height(52.dp)) {
                                Tab.entries.forEach { tab ->
                                    val selected = stack[0] == tab.route
                                    // As on Spotify, the colour and the icon change at once.
                                    val tint = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .padding(top = if (premium) 6.5.dp else 0.dp)
                                            .selectable(selected = selected, interactionSource = null, indication = null, role = Role.Tab) { bounce(scale); selectTab(tab.route) }
                                            .graphicsLayer { scaleX = scale.value; scaleY = scale.value },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = if (premium) Arrangement.Top else Arrangement.Bottom,
                                    ) {
                                        Icon(
                                            if (selected) tab.lineSelectedIcon else tab.lineIcon,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(tabIcon),
                                        )
                                        if (!premium) Spacer(Modifier.height(1.dp))
                                        Text(tab.label, color = tint, fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, modifier = labelAt)
                                    }
                                }
                                if (premium) {
                                    // Premium, Floe's mark where Spotify has theirs; a joke page of absurd plans.
                                    // The mark 22dp across, as Spotify's (measured 2026-12-17; it was 20.7dp).
                                    val selected = stack[0] == ROUTE_PREMIUM
                                    val tint = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    // As the other tabs: the whole tab dips when tapped.
                                    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .padding(top = 6.5.dp)
                                            .selectable(selected = selected, interactionSource = null, indication = null, role = Role.Tab) { bounce(scale); selectTab(ROUTE_PREMIUM) }
                                            .graphicsLayer { scaleX = scale.value; scaleY = scale.value },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(Modifier.size(tabIcon), contentAlignment = Alignment.Center) {
                                            Icon(androidx.compose.ui.res.painterResource(com.floe.app.R.drawable.ic_floe_mark), contentDescription = null, tint = tint, modifier = Modifier.size(23.4.dp))
                                        }
                                        Text("Premium", color = tint, fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, modifier = labelAt)
                                    }
                                }
                                // Create: opens its menu, where the plus turns into a close button.
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(top = if (premium) 6.5.dp else 0.dp)
                                        // No highlight block, as the other tabs.
                                        .clickable(
                                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                            indication = null,
                                            role = Role.Button,
                                        ) { creating.targetState = !creating.targetState },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = if (premium) Arrangement.Top else Arrangement.Bottom,
                                ) {
                                    // While the menu's open, its close button draws this plus, turning.
                                    Icon(FloeIcons.Create, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(tabIcon).then(trackCreate).graphicsLayer { alpha = if (createTurn > 0f) 0f else 1f })
                                    if (!premium) Spacer(Modifier.height(1.dp))
                                    Text("Create", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, modifier = labelAt.graphicsLayer { alpha = 1f - createTurn })
                                }
                            }
                        } else run {
                            val style = LocalFloeStyle.current
                            NavigationBar(
                                containerColor = if (style.layout.navBar != "container") Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Tab.entries.forEach { tab ->
                                    val selected = stack[0] == tab.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            // Tapping a tab goes to its top, like leaving whatever was open there.
                                            selectTab(tab.route)
                                        },
                                        icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                                        label = { Text(tab.label) },
                                        colors = if (fade) {
                                            NavigationBarItemDefaults.colors(
                                                indicatorColor = Color.Transparent,
                                                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else NavigationBarItemDefaults.colors(),
                                    )
                                }
                                if (premium) NavigationBarItem(
                                    selected = stack[0] == ROUTE_PREMIUM,
                                    onClick = { selectTab(ROUTE_PREMIUM) },
                                    icon = { Icon(androidx.compose.ui.res.painterResource(com.floe.app.R.drawable.ic_floe_mark), contentDescription = null, modifier = Modifier.size(24.dp)) },
                                    label = { Text("Premium") },
                                )
                                NavigationBarItem(
                                    selected = false,
                                    onClick = { creating.targetState = !creating.targetState },
                                    icon = { Icon(FloeIcons.Create, contentDescription = null, modifier = Modifier.then(trackCreate).graphicsLayer { alpha = if (createTurn > 0f) 0f else 1f }) },
                                    label = { Text("Create", modifier = Modifier.graphicsLayer { alpha = 1f - createTurn }) },
                                )
                            }
                        }
                    }
                }
            },
        ) { outer ->
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    when {
                        depth(targetState) == 0 && depth(initialState) == 0 ->
                            fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                        else -> {
                            val sign = if (depth(targetState) >= depth(initialState)) 1 else -1
                            (slideInHorizontally(tween(300)) { sign * it / 8 } + fadeIn(tween(300)))
                                .togetherWith(slideOutHorizontally(tween(300)) { -sign * it / 8 } + fadeOut(tween(150)))
                        }
                    }
                },
                label = "screens",
            ) { r ->
                visited += r
                stateHolder.SaveableStateProvider(r) {
                    // With a fading tab bar, screens run underneath it and the mini player, and
                    // their lists leave room at the end instead.
                    val under = layout.navBar == "fade"
                    val pad = if (under) Modifier else Modifier.padding(bottom = outer.calculateBottomPadding())
                    CompositionLocalProvider(LocalBottomInset provides if (under) outer.calculateBottomPadding() else 0.dp) {
                    Column(if (r == ROUTE_NOW || r.startsWith(ROUTE_REWIND) || r.startsWith(ROUTE_PREVIEW) || r.startsWith(ROUTE_DESIGN)) Modifier.fillMaxSize() else pad.fillMaxSize()) {
                        when {
                            r == ROUTE_QUEUE -> QueueScreen()
                            r == ROUTE_SETTINGS -> SettingsScreen()
                            r == ROUTE_STARRED -> StarredSongsScreen()
                            r == ROUTE_VIBE -> VibeScreen()
                            r == ROUTE_STATS -> StatsScreen()
                            r == ROUTE_COLLECTION -> CollectionScreen()
                            r.startsWith(ROUTE_REWIND) -> RewindScreen(r.removePrefix(ROUTE_REWIND))
                            r.startsWith(ROUTE_TOP_SONGS) -> com.floe.app.ui.screens.TopSongsScreen(r.removePrefix(ROUTE_TOP_SONGS))
                            r.startsWith(ROUTE_ARTWORK) -> r.removePrefix(ROUTE_ARTWORK).let { ArtworkScreen(it.substringBefore('/'), it.substringAfter('/')) }
                            r.startsWith(ROUTE_GENRE) -> GenreScreen(r.removePrefix(ROUTE_GENRE))
                            r.startsWith(ROUTE_ALBUMS) -> AlbumsScreen(r.removePrefix(ROUTE_ALBUMS))
                            r.startsWith(ROUTE_ALBUM) -> AlbumScreen(r.removePrefix(ROUTE_ALBUM))
                            r == ROUTE_WHATS_NEW -> com.floe.app.ui.screens.WhatsNewScreen()
                            r.startsWith(ROUTE_EXPLORE) -> com.floe.app.ui.screens.ExploreScreen(r.removePrefix(ROUTE_EXPLORE))
                            r == ROUTE_STORAGE -> com.floe.app.ui.screens.StorageDetailsScreen()
                            r == ROUTE_EQUALIZER -> com.floe.app.ui.screens.EqualizerScreen()
                            r.startsWith(ROUTE_FOLDER) -> com.floe.app.ui.screens.FolderScreen(r.removePrefix(ROUTE_FOLDER))
                            r == ROUTE_PODCASTS -> com.floe.app.ui.screens.PodcastsScreen()
                            r == ROUTE_STATIONS -> com.floe.app.ui.screens.StationsScreen()
                            r.startsWith(ROUTE_PODCAST) -> com.floe.app.ui.screens.PodcastScreen(r.removePrefix(ROUTE_PODCAST))
                            r.startsWith(ROUTE_BOOKS) -> com.floe.app.ui.screens.BooksScreen(r.removePrefix(ROUTE_BOOKS))
                            r.startsWith(ROUTE_BOOK) -> com.floe.app.ui.screens.BookScreen(r.removePrefix(ROUTE_BOOK))
                            r.startsWith(ROUTE_ARTIST) -> ArtistScreen(r.removePrefix(ROUTE_ARTIST))
                            r.startsWith(ROUTE_RELEASES) -> com.floe.app.ui.screens.ReleasesScreen(r.removePrefix(ROUTE_RELEASES))
                            r.startsWith(ROUTE_DESIGN) -> com.floe.app.ui.screens.CoverDesignerScreen(r.removePrefix(ROUTE_DESIGN))
                            r.startsWith(ROUTE_PREVIEW) -> com.floe.app.ui.screens.ArtistPreviewScreen(r.removePrefix(ROUTE_PREVIEW))
                            r.startsWith(ROUTE_ABOUT) -> com.floe.app.ui.screens.AboutArtistScreen(r.removePrefix(ROUTE_ABOUT))
                            r.startsWith(ROUTE_PLAYLIST) -> PlaylistScreen(r.removePrefix(ROUTE_PLAYLIST))
                            r == ROUTE_PREMIUM -> com.floe.app.ui.screens.PremiumScreen()
                            r == ROUTE_LIBRARY -> LibraryScreen()
                            r == ROUTE_SEARCH -> SearchScreen()
                            else -> HomeScreen()
                        }
                    }
                    }
                }
            }
        }
        // Create: a menu over everything, from the tab bar's last tab.
        if (!full) {
            val fadeBar = layout.navBar == "fade"
            val vibeOn = app.settings.geminiKey.collectAsState().value.isNotEmpty()
            com.floe.app.ui.components.CreateMenu(
                creating,
                com.floe.app.ui.components.createChoices(vibeOn, playlist = { naming = true }, vibeMix = { nav.vibe() }),
                barHeight = if (fadeBar) 52.dp else 80.dp,
                progress = createTurn,
                iconCentre = createAt,
                onDismiss = { creating.targetState = false },
            )
        }
        // The player, over everything, wherever a drag or the route puts it.
        if (sheetShown || sheetOpen) {
            // The screen behind darkens as the player is dragged, and the player's top corners
            // round off while it's on the move. Encore, as Spotify: opened with a tap, nothing
            // behind darkens (measured flat in a 120fps recording).
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (!(encoreSheet && sheet.tapped)) drawRect(Color.Black.copy(alpha = 0.6f * (1f - sheet.hidden.value)))
                    },
            )
            val corner = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val h = sheet.hidden.value
                        translationY = h * size.height
                        clip = h > 0f
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(
                            topStart = androidx.compose.foundation.shape.CornerSize(corner * (h * 40f).coerceAtMost(1f)),
                            topEnd = androidx.compose.foundation.shape.CornerSize(corner * (h * 40f).coerceAtMost(1f)),
                            bottomEnd = androidx.compose.foundation.shape.CornerSize(0f),
                            bottomStart = androidx.compose.foundation.shape.CornerSize(0f),
                        )
                    }
                    .background(MaterialTheme.colorScheme.background),
            ) {
                if (queueOverPlayer) QueueScreen() else NowPlayingScreen()
            }
        }
        if (naming) com.floe.app.ui.screens.NewPlaylistDialog(onDone = { naming = false })
        // Losing and finding the server: a pill drops in at the top.
        com.floe.app.ui.components.ConnectionPill()
        }
    }
    }
}

private fun depth(route: String): Int = when (route) {
    ROUTE_HOME, ROUTE_LIBRARY, ROUTE_SEARCH, ROUTE_PREMIUM -> 0
    else -> 1
}

/** Shows the previous crash so it can be copied into a bug report. */
@Composable
private fun CrashScreen(report: String, onContinue: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(24.dp),
    ) {
        Text("Floe closed unexpectedly", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Copy this report and send it along, so the problem can be fixed.",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        SelectionContainer(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState()),
        ) {
            Text(report, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            com.floe.app.ui.components.PillButton(onClick = onContinue) { Text("Continue") }
            Button(onClick = { clipboard.setText(AnnotatedString(report)) }) { Text("Copy report") }
        }
    }
}
