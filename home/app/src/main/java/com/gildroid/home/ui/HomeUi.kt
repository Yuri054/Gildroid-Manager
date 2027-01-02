package com.gildroid.home.ui

import com.gildroid.home.ui.components.cardLabelStyle
import com.gildroid.home.ui.components.shownFavourites
import com.gildroid.home.ui.components.ShownFavourite
import com.gildroid.home.ui.components.GroupDialog
import com.gildroid.home.data.Favourites
import com.gildroid.home.data.Favourite
import com.gildroid.home.ui.components.PickerOption
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import android.app.Activity
import com.gildroid.home.ui.components.WidgetPickerDialog
import com.gildroid.home.ui.screens.HomeWidgetState
import com.gildroid.home.ui.screens.ExtraScreen
import com.gildroid.home.data.Screen
import kotlinx.coroutines.launch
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
import com.gildroid.home.ui.components.Shortcut
import com.gildroid.home.ui.components.BarGlyphDialog
import com.gildroid.home.ui.components.AppPickerDialog
import com.gildroid.home.data.BarApp
import com.gildroid.home.data.BarGlyphs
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
    // The home screen, a swipe to the left the progress page, then the screens you've added.
    val screens by settings.screens.collectAsStateWithLifecycle()
    val firstExtra = if (showProgress) 2 else 1
    val pager = rememberPagerState { firstExtra + screens.size }
    // The added screen an app or widget is being chosen for (widgets: 0 is home).
    var addingAppTo by rememberSaveable { mutableStateOf<Int?>(null) }
    // Where the phone, music and browser bar has been moved to, and whether it's held right now.
    val barSpot by settings.barSpot.collectAsStateWithLifecycle()
    val hiddenFamily by settings.hiddenFamily.collectAsStateWithLifecycle()
    val hiddenProgress by settings.hiddenProgress.collectAsStateWithLifecycle()
    val familySpot by settings.familySpot.collectAsStateWithLifecycle()
    val barApps by settings.barApps.collectAsStateWithLifecycle()
    // Adding an app to the bar: first the app, then its icon. Or changing an added app's icon.
    var pickingBarApp by rememberSaveable { mutableStateOf(false) }
    var glyphFor by rememberSaveable { mutableStateOf<String?>(null) }
    var barHeld by remember { mutableStateOf(false) }
    val weatherApp by settings.weatherApp.collectAsStateWithLifecycle()
    val widgetId by settings.widgetId.collectAsStateWithLifecycle()
    val widgetSize by settings.widgetSize.collectAsStateWithLifecycle()
    var choosingWidgetFor by rememberSaveable { mutableStateOf<Int?>(null) }
    val darkText by app.wallpaperText.dark.collectAsStateWithLifecycle()
    val word by app.dailyWord.word.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val drawer = remember { DrawerState(scope) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val list = all.orEmpty()
    val drawerApps = remember(list, hidden) { list.filter { it.key !in hidden } }
    val byKey = remember(list) { list.associateBy { it.key } }
    val dockList = remember(dockKeys) { Favourites.decode(dockKeys.orEmpty()) }
    val dock = remember(byKey, dockList) { shownFavourites(dockList, byKey) }
    // Every app in the favourites, groups included, for their icons.
    val dockApps = remember(dock) {
        dock.flatMap { if (it is ShownFavourite.Group) it.apps else listOf((it as ShownFavourite.App).app) }
    }
    var openDockGroup by rememberSaveable { mutableStateOf<String?>(null) }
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

    // Read again when apps change: uninstalling a widget's app takes it off.
    val widgetInfo = remember(widgetId, all) { widgetId?.let(app.widgets::info) }
    val widget = HomeWidgetState(
        widgets = app.widgets,
        id = widgetId,
        info = widgetInfo,
        size = widgetSize,
        onChoose = { choosingWidgetFor = 0 },
        onResize = settings::setWidgetSize,
        onRemove = app.widgets::remove,
    )

    // Draw every icon ahead of time, home screen first, so nothing pops in.
    val iconPx = with(LocalDensity.current) { IconRenderSize.roundToPx() }
    LaunchedEffect(all, iconVersion) {
        if (all == null) return@LaunchedEffect
        repo.icons.preload(dockApps + family, iconPx)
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
            settingsOpen -> settingsOpen = false
            !drawer.isClosed -> drawer.close()
            else -> Unit
        }
    }

    // The Gildroid apps along the bottom, and the phone, music and browser bar,
    // each in the order chosen (by default: the apps, then phone, music, browser).
    val familyRow = if (showFamily) {
        val byPackage = family.associateBy { it.packageName }
        IconOrder.arrange(family.map { it.packageName }, iconOrder)
            .filter { it !in hiddenFamily }
            .mapNotNull { byPackage[it] }
    } else emptyList()
    fun hidden(what: String) =
        Toast.makeText(context, "$what hidden. Hold the bar and tap Add an app to bring it back.", Toast.LENGTH_LONG).show()
    val shortcutsById = LinkedHashMap<String, Shortcut>()
    phone?.let { p ->
        shortcutsById[IconOrder.PHONE] = Shortcut(
            IconOrder.PHONE, R.drawable.glyph_phone, "Phone",
            onClick = { open(p, null) },
            onHide = { settings.setShowPhone(false); hidden("Phone") },
        )
    }
    if (musicChoice != Settings.MUSIC_OFF) {
        shortcutsById[IconOrder.MUSIC] = Shortcut(
            IconOrder.MUSIC, R.drawable.glyph_music, "Music",
            onClick = { val m = music; if (m != null) open(m, null) else { openMusicAfter = true; choosingMusic = true } },
            onHide = { settings.setMusic(Settings.MUSIC_OFF); hidden("Music") },
            chooseLabel = "Choose music app",
            onChoose = { openMusicAfter = false; choosingMusic = true },
        )
    }
    browser?.let { br ->
        shortcutsById[IconOrder.BROWSER] = Shortcut(
            IconOrder.BROWSER, R.drawable.glyph_browser, "Browser",
            onClick = { open(br, null) },
            onHide = { settings.setBrowser(Settings.BROWSER_OFF); hidden("Browser") },
            chooseLabel = "Choose browser",
            onChoose = { choosingBrowser = true },
        )
    }
    for (added in barApps) {
        val target = list.firstOrNull { it.key == added.key } ?: continue // uninstalled since
        val glyph = BarGlyphs.named(added.glyph)
        shortcutsById[added.id] = Shortcut(
            added.id, glyph.drawable, target.label,
            onClick = { open(target, null) },
            onHide = { settings.removeBarApp(added.key) },
            hideLabel = "Remove from the bar",
            chooseLabel = "Change icon",
            onChoose = { glyphFor = added.key },
        )
    }
    val shortcuts = IconOrder.arrange(shortcutsById.keys.toList(), iconOrder).map { shortcutsById.getValue(it) }
    fun moveShortcut(id: String, by: Int) {
        val ids = shortcuts.map { it.id }
        val at = ids.indexOf(id)
        if (at < 0) return
        settings.setIconOrder(IconOrder.toSave(IconOrder.move(ids, id, at + by), iconOrder))
    }

    // The streaks, read whenever the progress page comes into view.
    var progressRows by remember { mutableStateOf<List<ProgressRow>?>(null) }
    val onProgressPage = showProgress && pager.currentPage == 1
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
                userScrollEnabled = drawerShut && !settingsOpen && !barHeld && sizing == null,
                beyondViewportPageCount = 1,
                key = { page -> if (page < firstExtra) page else 1 + (screens.getOrNull(page - firstExtra)?.id ?: 0) },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (page == 0) {
                    HomeScreen(
                        drawer = drawer,
                        settings = settings,
                        darkText = darkText,
                        word = if (showWord) word else null,
                        wordNerd = wordNerd,
                        family = familyRow,
                        familySpot = familySpot,
                        onMoveFamily = { settings.setFamilySpot(it) },
                        shortcuts = shortcuts,
                        barSpot = barSpot,
                        onMoveBar = settings::setBarSpot,
                        onMoveShortcut = ::moveShortcut,
                        onAddToBar = if (shortcuts.size < MAX_BAR) ({ pickingBarApp = true }) else null,
                        onBarHeld = { barHeld = it },
                        favourites = dock,
                        onOpenGroup = { openDockGroup = it },
                        showFavourites = showFavourites,
                        favouriteStyle = favouriteStyle,
                        simpleIcons = simpleIcons,
                        showAlarm = showAlarm,
                        weather = weather,
                        widget = widget,
                        onAddScreen = if (screens.size < Screen.MAX_SCREENS) {
                            {
                                val added = firstExtra + screens.size
                                settings.addScreen()
                                scope.launch { pager.animateScrollToPage(added) }
                            }
                        } else {
                            null
                        },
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
                } else if (page < firstExtra) {
                    ProgressScreen(
                        progressRows?.filter { it.app.packageName !in hiddenProgress }, darkText, simpleIcons, onOpen = ::open,
                        modifier = Modifier.then(if (covered || settingsOpen) Modifier.clearAndSetSemantics {} else Modifier),
                    )
                } else {
                    screens.getOrNull(page - firstExtra)?.let { screen ->
                        ExtraScreen(
                            screen,
                            apps = screen.apps.mapNotNull { byKey[it] },
                            widgets = app.widgets,
                            widgetInfo = remember(screen.widget, all) { screen.widget?.let(app.widgets::info) },
                            drawer = drawer,
                            darkText = darkText,
                            onOpen = ::open,
                            onAddApp = { addingAppTo = screen.id },
                            onRemoveApp = { gone -> settings.updateScreen(screen.id) { it.copy(apps = it.apps - gone) } },
                            onChooseWidget = { choosingWidgetFor = screen.id },
                            onRemoveWidget = { app.widgets.removeFrom(screen) },
                            onRemoveScreen = { app.widgets.removeScreen(screen) },
                            onOpenSettings = { settingsOpen = true },
                            modifier = Modifier
                                .then(if (covered || settingsOpen) Modifier.clearAndSetSemantics {} else Modifier)
                                .graphicsLayer {
                                    val p = drawer.progress.value
                                    alpha = 1f - p
                                    translationY = -p * lift
                                },
                        )
                    }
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
                        onAddToBar = { pickingBarApp = true },
                    )
                }
            }
            val dockGroupId = openDockGroup
            if (dockGroupId != null) {
                val group = dockList.firstOrNull { it.id == dockGroupId } as? Favourite.Group
                if (group == null) {
                    LaunchedEffect(dockGroupId) { openDockGroup = null }
                } else {
                    GroupDialog(
                        group,
                        group.keys.mapNotNull { byKey[it] },
                        settings,
                        inDrawer = false,
                        labelStyle = cardLabelStyle(),
                        onChange = settings::updateDock,
                        onOpen = { app, rect -> openDockGroup = null; open(app, rect) },
                        onDismiss = { openDockGroup = null },
                    )
                }
            }
            if (pickingBarApp) {
                // The built-in buttons that have been hidden come first, to bring back.
                val phoneGlyph = ImageVector.vectorResource(R.drawable.glyph_phone)
                val musicGlyph = ImageVector.vectorResource(R.drawable.glyph_music)
                val browserGlyph = ImageVector.vectorResource(R.drawable.glyph_browser)
                val hiddenBuiltIns = buildList {
                    if (!showPhone) add(PickerOption(BRING_BACK_PHONE, "Phone", "Bring back the phone button", phoneGlyph))
                    if (musicChoice == Settings.MUSIC_OFF) add(PickerOption(BRING_BACK_MUSIC, "Music", "Bring back the music button", musicGlyph))
                    if (browserChoice == Settings.BROWSER_OFF) add(PickerOption(BRING_BACK_BROWSER, "Browser", "Bring back the browser button", browserGlyph))
                }
                AppPickerDialog(
                    title = "Add to the bar",
                    explanation = "It sits on the bar next to the phone, music and browser, with a flat icon you choose next.",
                    apps = list.filter { a -> barApps.none { it.key == a.key } },
                    selected = null,
                    suggestedTitle = "",
                    suggested = { emptyList() },
                    options = hiddenBuiltIns,
                    onSelect = { key ->
                        pickingBarApp = false
                        when (key) {
                            BRING_BACK_PHONE -> settings.setShowPhone(true)
                            BRING_BACK_MUSIC -> settings.setMusic(Settings.MUSIC_DEFAULT)
                            BRING_BACK_BROWSER -> settings.setBrowser(Settings.BROWSER_DEFAULT)
                            else -> glyphFor = key
                        }
                    },
                    onDismiss = { pickingBarApp = false },
                )
            }
            val glyphKey = glyphFor
            val glyphApp = glyphKey?.let { k -> list.firstOrNull { it.key == k } }
            if (glyphKey != null && glyphApp != null) {
                BarGlyphDialog(
                    appLabel = glyphApp.label,
                    current = barApps.firstOrNull { it.key == glyphKey }?.glyph ?: BarGlyphs.suggest(glyphApp.label, glyphApp.packageName),
                    onSelect = { g -> settings.putBarApp(BarApp(glyphKey, g)); glyphFor = null },
                    onDismiss = { glyphFor = null },
                )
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
            val appScreen = screens.firstOrNull { it.id == addingAppTo }
            if (appScreen != null) {
                AppPickerDialog(
                    title = "Add an app",
                    explanation = "It goes on this screen.",
                    apps = list.filter { it.key !in appScreen.apps },
                    selected = null,
                    suggestedTitle = "",
                    suggested = { emptyList() },
                    options = emptyList(),
                    onSelect = { key ->
                        addingAppTo = null
                        settings.updateScreen(appScreen.id) { it.copy(apps = (it.apps + key).distinct().take(Screen.MAX_APPS)) }
                    },
                    onDismiss = { addingAppTo = null },
                )
            }
            val widgetTarget = choosingWidgetFor
            if (widgetTarget != null) {
                WidgetPickerDialog(
                    app.widgets,
                    onSelect = { info ->
                        choosingWidgetFor = null
                        (context as? Activity)?.let { app.widgets.add(it, info, widgetTarget.takeIf { id -> id > 0 }) }
                    },
                    onDismiss = { choosingWidgetFor = null },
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

// Picker choices that bring back a hidden built-in button rather than add an app.
private const val BRING_BACK_PHONE = "builtin:phone"
private const val BRING_BACK_MUSIC = "builtin:music"
private const val BRING_BACK_BROWSER = "builtin:browser"

/** The most buttons the shortcut bar takes: past this they'd be too small to hit. */
private const val MAX_BAR = 8
