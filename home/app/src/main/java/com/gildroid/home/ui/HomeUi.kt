package com.gildroid.home.ui

import android.app.Activity
import android.content.Intent
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import com.gildroid.home.data.WeatherSource
import com.gildroid.home.ui.screens.WeatherState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.gildroid.home.HomeApp
import com.gildroid.home.data.Apps
import com.gildroid.home.data.Gildroid
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.ui.components.BrowserDialog
import com.gildroid.home.ui.components.WeatherAppDialog
import com.gildroid.home.ui.components.MusicDialog
import com.gildroid.home.ui.components.SizePanel
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.gildroid.home.data.Progress
import com.gildroid.home.data.ProgressRow
import com.gildroid.home.ui.screens.ProgressScreen
import com.gildroid.home.ui.components.ArrangePanel
import com.gildroid.home.ui.screens.HomeIcon
import com.gildroid.home.data.IconOrder
import com.gildroid.home.R
import com.gildroid.home.ui.components.scaledDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import com.gildroid.home.ui.screens.openWebForecast
import com.gildroid.home.data.Settings
import com.gildroid.home.ui.components.IconRenderSize
import com.gildroid.home.ui.components.LocalApps
import com.gildroid.home.ui.components.LocalIconVersion
import com.gildroid.home.ui.screens.AppDrawer
import com.gildroid.home.ui.screens.HomeScreen
import com.gildroid.home.ui.screens.SettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** What the activity tells the UI: go home, with an animation (home pressed) or at once (left). */
enum class Reset { ANIMATED, INSTANT }

@Composable
fun HomeUi(app: HomeApp, darkTheme: Boolean, resets: Flow<Reset>) {
    val settings = app.settings
    val repo = app.apps
    val context = LocalContext.current
    val view = LocalView.current

    val all by repo.apps.collectAsStateWithLifecycle()
    val iconVersion by repo.icons.version.collectAsStateWithLifecycle()
    val hidden by settings.hidden.collectAsStateWithLifecycle()
    val dockKeys by settings.dock.collectAsStateWithLifecycle()
    val columns by settings.columns.collectAsStateWithLifecycle()
    val showWord by settings.showWord.collectAsStateWithLifecycle()
    val showFamily by settings.showFamily.collectAsStateWithLifecycle()
    val showFavourites by settings.showFavourites.collectAsStateWithLifecycle()
    val favouriteStyle by settings.favouriteStyle.collectAsStateWithLifecycle()
    val simpleIcons by settings.simpleIcons.collectAsStateWithLifecycle()
    val showAlarm by settings.showAlarm.collectAsStateWithLifecycle()
    val weatherSource by settings.weather.collectAsStateWithLifecycle()
    val tempUnit by settings.tempUnit.collectAsStateWithLifecycle()
    val place by settings.place.collectAsStateWithLifecycle()
    val weatherNow by app.weather.now.collectAsStateWithLifecycle()
    val weatherProblem by app.weather.problem.collectAsStateWithLifecycle()
    val searchKeyboard by settings.searchKeyboard.collectAsStateWithLifecycle()
    val showPhone by settings.showPhone.collectAsStateWithLifecycle()
    val browserChoice by settings.browser.collectAsStateWithLifecycle()
    val musicChoice by settings.music.collectAsStateWithLifecycle()
    val uiScale by settings.uiScale.collectAsStateWithLifecycle()
    // Adjusting the size: the scale being tried, over the real home screen; null otherwise.
    var sizing by rememberSaveable { mutableStateOf<Float?>(null) }
    val iconOrder by settings.iconOrder.collectAsStateWithLifecycle()
    val showProgress by settings.showProgress.collectAsStateWithLifecycle()
    // The home screen, and a swipe to the left, the progress page.
    val pager = rememberPagerState { if (showProgress) 2 else 1 }
    // Arranging the icons along the bottom, and the one picked up to move.
    var arranging by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val weatherApp by settings.weatherApp.collectAsStateWithLifecycle()
    val darkText by app.wallpaperText.dark.collectAsStateWithLifecycle()
    val word by app.dailyWord.word.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val drawer = remember { DrawerState(scope) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val list = all.orEmpty()
    val drawerApps = remember(list, hidden) { list.filter { it.key !in hidden } }
    val dock = remember(list, dockKeys) {
        val byKey = list.associateBy { it.key }
        dockKeys.orEmpty().mapNotNull { byKey[it] }
    }
    val family = remember(list) { Gildroid.installed(list, context.packageName) }
    val wordNerd = family.firstOrNull { it.packageName == Gildroid.WORD_NERD }
    // The phone and browser buttons under the Gildroid apps.
    val phone by produceState<LaunchableApp?>(null, list, showPhone) {
        value = if (showPhone && list.isNotEmpty()) repo.defaultFor(Intent(Intent.ACTION_DIAL), list) else null
    }
    val browser by produceState<LaunchableApp?>(null, list, browserChoice) {
        value = if (list.isNotEmpty()) repo.browserFor(browserChoice, list) else null
    }
    var choosingBrowser by rememberSaveable { mutableStateOf(false) }
    val music by produceState<LaunchableApp?>(null, list, musicChoice) {
        value = if (list.isNotEmpty()) repo.musicFor(musicChoice, list) else null
    }
    var choosingMusic by rememberSaveable { mutableStateOf(false) }
    // Asked because the music button was tapped with no app to open: open the choice straight away.
    var openMusicAfter by rememberSaveable { mutableStateOf(false) }

    fun open(target: LaunchableApp, bounds: android.graphics.Rect?) {
        if (!repo.launch(target, bounds, Apps.revealOptions(view, bounds))) {
            Toast.makeText(context, "Couldn't open ${target.label}", Toast.LENGTH_SHORT).show()
        }
    }

    // Home pressed, or the launcher left for an app: back to the home screen.
    LaunchedEffect(resets) {
        resets.collect { reset ->
            settingsOpen = false
            sizing = null
            arranging = false
            picked = null
            if (pager.currentPage != 0) {
                if (reset == Reset.ANIMATED) pager.animateScrollToPage(0) else pager.scrollToPage(0)
            }
            if (reset == Reset.ANIMATED) drawer.close() else drawer.snapClosed()
        }
    }

    // First run: favourites to start with, the phone, messages, browser and camera.
    LaunchedEffect(all != null) {
        val apps = all ?: return@LaunchedEffect
        if (settings.dock.value != null) return@LaunchedEffect
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        settings.setDock(intents.mapNotNull { repo.defaultFor(it, apps)?.key })
    }

    // Word Nerd's word: checked when you come home, fetched at most once a day.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(showWord, wordNerd != null) {
        if (!showWord || wordNerd == null) return@LaunchedEffect
        app.dailyWord.refresh(force = app.dailyWord.word.value == null)
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { app.dailyWord.refresh() }
    }

    // The weather: on coming home if it's over half an hour old, and every half hour
    // while home shows. Changing where or which unit starts afresh.
    val weatherKey = Triple(weatherSource, tempUnit, place)
    var lastWeatherKey by remember { mutableStateOf<Any?>(null) }
    var weatherRetries by remember { mutableIntStateOf(0) }
    LaunchedEffect(weatherKey, weatherRetries) {
        if (lastWeatherKey != null && lastWeatherKey != weatherKey) app.weather.clear()
        val force = lastWeatherKey == weatherKey // a retry
        lastWeatherKey = weatherKey
        if (weatherSource == WeatherSource.OFF) return@LaunchedEffect
        app.weather.refresh(force = force)
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                app.weather.refresh()
                delay(30 * 60_000L)
            }
        }
    }
    var choosingWeatherApp by rememberSaveable { mutableStateOf(false) }
    // Asked because the weather was tapped (not long-pressed): open the choice straight away.
    var openWeatherAfter by rememberSaveable { mutableStateOf(false) }
    val weather = WeatherState(
        source = weatherSource,
        now = weatherNow,
        problem = weatherProblem,
        onAllowed = { weatherRetries++ },
        onRetry = { weatherRetries++ },
        onOpen = { bounds ->
            when (val choice = weatherApp) {
                null -> { openWeatherAfter = true; choosingWeatherApp = true }
                Settings.WEATHER_WEB -> openWebForecast(context)
                // The chosen app, or (uninstalled since) the question again.
                else -> list.firstOrNull { it.key == choice }?.let { open(it, bounds) } ?: run { openWeatherAfter = true; choosingWeatherApp = true }
            }
        },
        onChooseApp = { openWeatherAfter = false; choosingWeatherApp = true },
    )

    // Draw every icon ahead of time, home screen first, so nothing pops in.
    val iconPx = with(LocalDensity.current) { IconRenderSize.roundToPx() }
    LaunchedEffect(all, iconVersion) {
        if (all == null) return@LaunchedEffect
        repo.icons.preload(dock + family, iconPx)
        delay(500)
        repo.icons.preload(drawerApps, iconPx)
    }

    // Status bar icons: by the wallpaper on the home screen, by the theme over it.
    val covered by remember { derivedStateOf { drawer.progress.value > 0.5f } }
    val drawerShut by remember { derivedStateOf { drawer.progress.value == 0f } }
    val darkIcons = if (settingsOpen || covered) !darkTheme else darkText
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkIcons
            isAppearanceLightNavigationBars = darkIcons
        }
    }

    // Back closes whatever is open, and is ignored on the home screen itself.
    BackHandler {
        when {
            sizing != null -> { sizing = null; settingsOpen = true }
            arranging -> { arranging = false; picked = null }
            settingsOpen -> settingsOpen = false
            !drawer.isClosed -> drawer.close()
            else -> Unit
        }
    }

    // The icons along the bottom: the Gildroid apps and the phone, music and browser
    // buttons, as one set in the order chosen (by default, the apps then the buttons).
    val iconsById = LinkedHashMap<String, HomeIcon>()
    if (showFamily) family.forEach { iconsById[it.packageName] = HomeIcon.App(it) }
    phone?.let { p -> iconsById[IconOrder.PHONE] = HomeIcon.Shortcut(IconOrder.PHONE, R.drawable.glyph_phone, "Phone", { b -> open(p, b) }) }
    if (musicChoice != Settings.MUSIC_OFF) {
        iconsById[IconOrder.MUSIC] = HomeIcon.Shortcut(
            IconOrder.MUSIC, R.drawable.glyph_music, "Music",
            onClick = { b -> val m = music; if (m != null) open(m, b) else { openMusicAfter = true; choosingMusic = true } },
            onLongPress = { openMusicAfter = false; choosingMusic = true },
        )
    }
    browser?.let { br ->
        iconsById[IconOrder.BROWSER] = HomeIcon.Shortcut(
            IconOrder.BROWSER, R.drawable.glyph_browser, "Browser",
            onClick = { b -> open(br, b) },
            onLongPress = { choosingBrowser = true },
        )
    }
    val icons = IconOrder.arrange(iconsById.keys.toList(), iconOrder).map { iconsById.getValue(it) }
    fun arrangeTap(id: String) {
        val from = picked
        if (from == null) { picked = id; return }
        if (from != id) {
            val ids = icons.map { it.id }
            settings.setIconOrder(IconOrder.toSave(IconOrder.move(ids, from, ids.indexOf(id)), iconOrder))
        }
        picked = null
    }

    // The streaks, read whenever the progress page comes into view.
    var progressRows by remember { mutableStateOf<List<ProgressRow>?>(null) }
    val onProgressPage = pager.currentPage == 1
    LaunchedEffect(onProgressPage, family, lifecycle) {
        if (!onProgressPage) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            progressRows = Progress.read(context, family)
        }
    }

    val lift = with(LocalDensity.current) { 48.dp.toPx() }
    CompositionLocalProvider(LocalApps provides repo, LocalIconVersion provides iconVersion) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { drawer.dragDistance = it.height * 0.45f },
        ) {
            // The size setting scales the home screen and the drawer, not settings or dialogs.
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides scaledDensity(base, sizing ?: uiScale)) {
            HorizontalPager(
                state = pager,
                // Only the home screen itself swipes between pages.
                userScrollEnabled = drawerShut && !settingsOpen && !arranging && sizing == null,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (page == 0) {
                    HomeScreen(
                        drawer = drawer,
                        settings = settings,
                        darkText = darkText,
                        word = if (showWord) word else null,
                        wordNerd = wordNerd,
                        icons = icons,
                        favourites = dock,
                        showFavourites = showFavourites,
                        favouriteStyle = favouriteStyle,
                        simpleIcons = simpleIcons,
                        arranging = arranging,
                        picked = picked,
                        onArrangeTap = ::arrangeTap,
                        onArrange = { picked = null; arranging = true },
                        showAlarm = showAlarm,
                        weather = weather,
                        onOpen = ::open,
                        onOpenSettings = { settingsOpen = true },
                        modifier = Modifier
                            // Screen readers see only what's in front.
                            .then(if (covered || settingsOpen) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                val p = drawer.progress.value
                                alpha = 1f - p
                                translationY = -p * lift
                            },
                    )
                } else {
                    ProgressScreen(
                        progressRows, darkText, simpleIcons, onOpen = ::open,
                        modifier = Modifier.then(if (covered || settingsOpen) Modifier.clearAndSetSemantics {} else Modifier),
                    )
                }
            }
            AppDrawer(
                drawer = drawer,
                apps = drawerApps,
                settings = settings,
                columns = columns,
                searchKeyboard = searchKeyboard,
                onOpen = ::open,
                onOpenSettings = { settingsOpen = true },
                modifier = Modifier
                    .then(if (drawerShut || settingsOpen) Modifier.clearAndSetSemantics {} else Modifier)
                    // Out of the way (and out of reach of touches) while it's shut.
                    .offset { IntOffset(0, if (drawer.progress.value == 0f) OFFSCREEN else 0) }
                    .graphicsLayer {
                        val p = drawer.progress.value
                        alpha = p
                        translationY = (1f - p) * drawer.dragDistance
                    },
            )
            }
            if (arranging) {
                ArrangePanel(
                    pickedLabel = icons.firstOrNull { it.id == picked }?.let { (it as? HomeIcon.App)?.app?.label ?: (it as? HomeIcon.Shortcut)?.label },
                    canReset = iconOrder != null,
                    onReset = { settings.setIconOrder(null); picked = null },
                    onDone = { arranging = false; picked = null },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
            val trying = sizing
            if (trying != null) {
                // The home screen is only to look at while the size is being chosen.
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
                )
                SizePanel(
                    trying,
                    onChange = { sizing = it },
                    onSave = { settings.setUiScale(trying); sizing = null; settingsOpen = true },
                    onCancel = { sizing = null; settingsOpen = true },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            AnimatedVisibility(
                visible = settingsOpen,
                enter = fadeIn(tween(220)) + slideInVertically(tween(300)) { it / 12 },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 12 },
            ) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsScreen(settings, list, wordNerdInstalled = wordNerd != null, weather = app.weather, onBack = { settingsOpen = false },
                        onAdjustSize = { drawer.snapClosed(); sizing = uiScale; settingsOpen = false },
                        onArrangeIcons = { drawer.snapClosed(); picked = null; arranging = true; settingsOpen = false },
                    )
                }
            }
            if (choosingWeatherApp) {
                WeatherAppDialog(
                    list, weatherApp,
                    onSelect = { choice ->
                        settings.setWeatherApp(choice)
                        choosingWeatherApp = false
                        if (openWeatherAfter) {
                            if (choice == Settings.WEATHER_WEB) openWebForecast(context)
                            else list.firstOrNull { it.key == choice }?.let { open(it, null) }
                        }
                    },
                    onDismiss = { choosingWeatherApp = false },
                )
            }
            if (choosingMusic) {
                MusicDialog(
                    list, musicChoice,
                    onSelect = { choice ->
                        settings.setMusic(choice)
                        choosingMusic = false
                        if (openMusicAfter) list.firstOrNull { it.key == choice }?.let { open(it, null) }
                    },
                    onDismiss = { choosingMusic = false },
                )
            }
            if (choosingBrowser) {
                BrowserDialog(
                    list, browserChoice,
                    onSelect = { settings.setBrowser(it); choosingBrowser = false },
                    onDismiss = { choosingBrowser = false },
                )
            }
        }
    }
}

private const val OFFSCREEN = 100_000
