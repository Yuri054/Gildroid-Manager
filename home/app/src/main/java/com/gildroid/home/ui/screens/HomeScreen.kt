package com.gildroid.home.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.app.SearchManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Dehaze
import androidx.compose.material.icons.outlined.FilterDrama
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import com.gildroid.home.data.FavouriteStyle
import com.gildroid.home.data.WeatherKind
import com.gildroid.home.data.WeatherNow
import com.gildroid.home.data.WeatherProblem
import com.gildroid.home.data.WeatherSource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlin.math.sign
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.outlined.SwapHoriz
import com.gildroid.home.data.IconOrder
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.painterResource
import com.gildroid.home.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import com.gildroid.home.ui.components.AppRow
import java.time.Instant
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings
import com.gildroid.home.data.WordOfTheDay
import com.gildroid.home.ui.DrawerState
import com.gildroid.home.ui.components.AppMenu
import com.gildroid.home.ui.components.AppTile
import com.gildroid.home.ui.components.ScreenBounds
import com.gildroid.home.ui.components.wallpaperTextStyle
import com.gildroid.home.ui.theme.TitleFont
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * The home screen, straight on the wallpaper: the clock, the date, your next alarm
 * and Word Nerd's word of the day, then your favourite apps, and the Gildroid apps
 * along the bottom. Swipe up for all apps, down for notifications, and long-press
 * anywhere else for settings and wallpaper.
 */
@Composable
fun HomeScreen(
    drawer: DrawerState,
    settings: Settings,
    darkText: Boolean,
    word: WordOfTheDay?,
    wordNerd: LaunchableApp?,
    icons: List<HomeIcon>,
    favourites: List<LaunchableApp>,
    showFavourites: Boolean,
    favouriteStyle: FavouriteStyle,
    simpleIcons: Boolean,
    /** Arranging the icons: taps pick an icon up and put it down, instead of opening it. */
    arranging: Boolean,
    picked: String?,
    onArrangeTap: (String) -> Unit,
    onArrange: () -> Unit,
    showAlarm: Boolean,
    weather: WeatherState,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuAt by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier
            .fillMaxSize()
            .then(
                if (arranging) Modifier
                else Modifier
                    .homeGestures(drawer, onPullDown = { expandNotifications(context) })
                    .pointerInput(Unit) { detectTapGestures(onLongPress = { menuAt = it }) },
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(48.dp))
            Glance(
                darkText, word, showAlarm, weather,
                onOpenWord = wordNerd?.let { app -> { bounds: android.graphics.Rect? -> onOpen(app, bounds) } },
                onOpenSettings = onOpenSettings,
            )
            Spacer(Modifier.weight(1f))
            val names = favouriteStyle == FavouriteStyle.NAMES
            val rowStyle = wallpaperTextStyle(
                if (names) {
                    TextStyle(fontFamily = TitleFont, fontSize = 28.sp, lineHeight = 34.sp, textAlign = TextAlign.Center)
                } else {
                    TextStyle(fontFamily = TitleFont, fontSize = 24.sp, lineHeight = 30.sp)
                },
                darkText,
            )
            if (showFavourites) Column(
                Modifier.weight(3f, fill = false).then(if (names) Modifier.fillMaxWidth() else Modifier),
                horizontalAlignment = if (names) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                if (favourites.isEmpty()) {
                    Text(
                        "Long-press an app in the drawer to put it here.",
                        style = wallpaperTextStyle(MaterialTheme.typography.bodyLarge.copy(fontFamily = TitleFont), darkText),
                        modifier = Modifier.alpha(0.8f).padding(horizontal = 4.dp),
                    )
                }
                for (app in favourites) {
                    AppRow(
                        app,
                        iconSize = if (names) null else 36.dp,
                        labelStyle = rowStyle,
                        onOpen = onOpen,
                        menu = { bounds, dismiss -> AppMenu(app, bounds, settings, inDrawer = false, onDismiss = dismiss) },
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (icons.isNotEmpty()) {
                // All of them in view, no scrolling: tiles narrow to fit, and past
                // about nine to a row they wrap into rows of even length.
                val ink = wallpaperInk(darkText)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val perRow = (maxWidth / MIN_TILE).toInt().coerceAtLeast(1)
                    val rows = (icons.size + perRow - 1) / perRow
                    val rowSize = (icons.size + rows - 1) / rows
                    val tile = minOf(MAX_TILE, maxWidth / rowSize)
                    val glyph = minOf(34.dp, tile - 6.dp)
                    val colour = minOf(40.dp, tile - 6.dp)
                    Column(Modifier.fillMaxWidth()) {
                        for (row in icons.chunked(rowSize)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                for (icon in row) {
                                    val mark = Modifier
                                        .width(tile)
                                        .then(
                                            when {
                                                !arranging -> Modifier
                                                icon.id == picked -> Modifier.background(ink.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                                else -> Modifier.border(1.dp, ink.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                            },
                                        )
                                    when (icon) {
                                        is HomeIcon.App -> AppTile(
                                            icon.app,
                                            iconSize = if (simpleIcons) glyph else colour,
                                            labelStyle = null,
                                            onOpen = if (arranging) { _, _ -> onArrangeTap(icon.id) } else onOpen,
                                            modifier = mark,
                                            simpleTint = if (simpleIcons) ink else null,
                                            menu = if (arranging) null else { bounds, dismiss -> AppMenu(icon.app, bounds, settings, inDrawer = false, onDismiss = dismiss) },
                                        )
                                        is HomeIcon.Shortcut -> ShortcutGlyph(
                                            icon.glyph, icon.label, darkText, glyph,
                                            onClick = if (arranging) { _ -> onArrangeTap(icon.id) } else icon.onClick,
                                            onLongPress = if (arranging) null else icon.onLongPress,
                                            modifier = mark,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        val at = menuAt
        if (at != null) {
            // Back closes just the menu (on Android 13+ the menu doesn't get the key itself).
            BackHandler { menuAt = null }
            Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }) {
                DropdownMenu(expanded = true, onDismissRequest = { menuAt = null }, shape = RoundedCornerShape(20.dp)) {
                    DropdownMenuItem(
                        text = { Text("Wallpaper") },
                        leadingIcon = { Icon(Icons.Outlined.Wallpaper, contentDescription = null) },
                        onClick = {
                            menuAt = null
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Choose a wallpaper")
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("All apps") },
                        leadingIcon = { Icon(Icons.Outlined.Apps, contentDescription = null) },
                        onClick = { menuAt = null; drawer.open() },
                    )
                    if (icons.size > 1) DropdownMenuItem(
                        text = { Text("Arrange icons") },
                        leadingIcon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
                        onClick = { menuAt = null; onArrange() },
                    )
                    DropdownMenuItem(
                        text = { Text("Home settings") },
                        leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                        onClick = { menuAt = null; onOpenSettings() },
                    )
                }
            }
        }
    }
}

/**
 * Swipe up anywhere for the drawer (it follows the finger), down for notifications.
 * Watches touches before the icons and lists under the finger do, and takes over
 * once a drag is clearly vertical, so no child can swallow the swipe. Taps, long
 * presses and sideways scrolls still go to whatever is under the finger.
 */
private fun Modifier.homeGestures(drawer: DrawerState, onPullDown: () -> Unit): Modifier = pointerInput(drawer) {
    val slop = viewConfiguration.touchSlop
    val pullThreshold = 56.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var total = Offset.Zero
        var dragging = false
        var pulled = 0f
        fun drag(dy: Float) {
            if (!drawer.isClosed || (dy < 0f && pulled <= 0f)) drawer.dragBy(dy) else pulled += dy
        }
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(change.uptimeMillis, change.position)
            val delta = change.positionChangeIgnoreConsumed()
            if (!dragging) {
                total += delta
                if (abs(total.y) > slop && abs(total.y) > abs(total.x)) {
                    dragging = true
                    drag(total.y - sign(total.y) * slop)
                } else if (abs(total.x) > slop) {
                    return@awaitEachGesture // sideways: not ours
                }
            } else {
                drag(delta.y)
            }
            if (dragging) change.consume()
            if (!change.pressed) break
        }
        if (dragging) {
            val velocity = tracker.calculateVelocity().y
            if (drawer.isClosed && (pulled > pullThreshold || velocity > 1500f)) onPullDown() else drawer.settle(velocity)
        }
    }
}

/** What the home screen shows at a glance, refreshed on the minute while it's showing. */
private data class GlanceInfo(val now: ZonedDateTime, val battery: Int?, val nextAlarm: Long?)

/**
 * The time, battery and next alarm, refreshed on the minute, and at once when an
 * alarm is set, changed or turned off (so the alarm line only shows while one is set).
 */
@Composable
private fun rememberGlance(): State<GlanceInfo> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val glance = remember { mutableStateOf(GlanceInfo(ZonedDateTime.now(), null, null)) }
    LaunchedEffect(lifecycle) {
        val battery = context.getSystemService(BatteryManager::class.java)
        val alarms = context.getSystemService(AlarmManager::class.java)
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val changed = Channel<Unit>(Channel.CONFLATED)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    changed.trySend(Unit)
                }
            }
            val filter = IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                while (true) {
                    glance.value = GlanceInfo(
                        now = ZonedDateTime.now(),
                        battery = runCatching { battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }
                            .getOrNull()?.takeIf { it in 0..100 },
                        nextAlarm = runCatching { alarms?.nextAlarmClock?.triggerTime }.getOrNull()
                            ?.takeIf { it > System.currentTimeMillis() },
                    )
                    withTimeoutOrNull(60_000L - System.currentTimeMillis() % 60_000L + 20L) { changed.receive() }
                }
            } finally {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }
    return glance
}

@Composable
private fun Glance(
    darkText: Boolean,
    word: WordOfTheDay?,
    showAlarm: Boolean,
    weather: WeatherState,
    onOpenWord: ((android.graphics.Rect?) -> Unit)?,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val info by rememberGlance()
    val now = info.now
    val locale = LocalConfiguration.current.locales[0]
    val is24 = DateFormat.is24HourFormat(context)
    val time = remember(now, is24, locale) { now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", locale)) }
    val datePattern = remember(locale) { DateFormat.getBestDateTimePattern(locale, "EEEdMMM") }
    val date = remember(now.toLocalDate(), datePattern) { now.format(DateTimeFormatter.ofPattern(datePattern, locale)) }
    val alarm = remember(info.nextAlarm, is24, locale, showAlarm) {
        info.nextAlarm?.takeIf { showAlarm }?.let {
            val pattern = DateFormat.getBestDateTimePattern(locale, if (is24) "EEEHHmm" else "EEEhmma")
            Instant.ofEpochMilli(it).atZone(now.zone).format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }
    val textColor = if (darkText) Color(0xDE000000) else Color.White
    val small = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontSize = 17.sp, lineHeight = 24.sp), darkText)

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            time,
            style = wallpaperTextStyle(
                TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 84.sp, lineHeight = 90.sp),
                darkText,
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClickLabel = "Open alarms") { openAlarms(context) },
        )
        Spacer(Modifier.weight(1f))
        WeatherBadge(weather, darkText, onOpenSettings)
        }
        Text(
            if (info.battery != null) "$date  ·  ${info.battery}%" else date,
            style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 20.sp), darkText),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Open calendar") { openCalendar(context) }
                .padding(vertical = 2.dp),
        )
        if (alarm != null) {
            Row(
                Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Open alarms") { openAlarms(context) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Alarm, contentDescription = "Next alarm", tint = textColor, modifier = Modifier.size(18.dp))
                Text(alarm, style = small, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (word != null && onOpenWord != null) {
            val bounds = remember { ScreenBounds() }
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) { append(word.word) }
                    if (word.definition.isNotBlank()) append("  ·  " + word.definition.trim().removeSuffix("."))
                },
                style = small,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = 18.dp)
                    .alpha(0.9f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Open Word Nerd") { onOpenWord(bounds.rect()) }
                    .onPlaced { bounds.coordinates = it }
                    .padding(vertical = 2.dp),
            )
        }
    }
}

/** An icon in the set along the bottom: a Gildroid app, or the phone, music or browser button. */
@Immutable
sealed interface HomeIcon {
    /** Stable, for saving the order: the app's package name, or one of [IconOrder]'s. */
    val id: String

    data class App(val app: LaunchableApp) : HomeIcon {
        override val id: String get() = app.packageName
    }

    data class Shortcut(
        override val id: String,
        val glyph: Int,
        val label: String,
        val onClick: (android.graphics.Rect?) -> Unit,
        /** Choosing its app, for the music and browser buttons. */
        val onLongPress: (() -> Unit)? = null,
    ) : HomeIcon
}

/**
 * A flat button on the wallpaper, like the phone, the size of a Gildroid app's tile.
 * Long-press runs [onLongPress], when there is one (choosing the app it opens).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutGlyph(
    icon: Int,
    label: String,
    darkText: Boolean,
    size: androidx.compose.ui.unit.Dp,
    onClick: (android.graphics.Rect?) -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bounds = remember { ScreenBounds() }
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClickLabel = "Open ${label.lowercase()}",
                onLongClickLabel = if (onLongPress != null) "Choose the ${label.lowercase()} app" else null,
                onLongClick = onLongPress,
                onClick = { onClick(bounds.rect()) },
            )
            .onPlaced { bounds.coordinates = it }
            .semantics { contentDescription = label }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = wallpaperInk(darkText), modifier = Modifier.size(size))
    }
}

/** Widths of a Gildroid app's tile: as wide as it gets, and as narrow before the row wraps. */
private val MAX_TILE = 60.dp
private val MIN_TILE = 40.dp

/** The colour of text and glyphs on the wallpaper. */
fun wallpaperInk(darkText: Boolean): Color = if (darkText) Color(0xDE000000) else Color.White

/** What the weather corner shows, and what tapping it does. */
@Immutable
data class WeatherState(
    val source: WeatherSource,
    val now: WeatherNow?,
    val problem: WeatherProblem?,
    val onAllowed: () -> Unit,
    val onRetry: () -> Unit,
    /** Opens the chosen weather app (or asks which, the first time). */
    val onOpen: (android.graphics.Rect?) -> Unit,
    /** Asks which app tapping the weather opens. */
    val onChooseApp: () -> Unit,
)

private fun weatherIcon(kind: WeatherKind): ImageVector = when (kind) {
    WeatherKind.CLEAR_DAY -> Icons.Outlined.WbSunny
    WeatherKind.CLEAR_NIGHT -> Icons.Outlined.DarkMode
    WeatherKind.PARTLY_DAY -> Icons.Outlined.FilterDrama
    WeatherKind.PARTLY_NIGHT -> Icons.Outlined.NightsStay
    WeatherKind.CLOUDY -> Icons.Outlined.Cloud
    WeatherKind.FOG -> Icons.Outlined.Dehaze
    WeatherKind.DRIZZLE -> Icons.Outlined.Grain
    WeatherKind.RAIN -> Icons.Outlined.Umbrella
    WeatherKind.SNOW -> Icons.Outlined.AcUnit
    WeatherKind.STORM -> Icons.Outlined.Bolt
}

/**
 * The weather beside the clock: an icon and the temperature. Until it can show the
 * weather, a faint "Weather" that asks for what it needs: your rough location, or a
 * place chosen in settings.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeatherBadge(state: WeatherState, darkText: Boolean, onOpenSettings: () -> Unit) {
    if (state.source == WeatherSource.OFF) return
    val context = LocalContext.current
    val ink = wallpaperInk(darkText)
    val style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 22.sp), darkText)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) state.onAllowed() else onOpenSettings()
    }
    val now = state.now
    val bounds = remember { ScreenBounds() }
    val (icon, text, label, action) = when {
        now != null -> Quad(weatherIcon(now.kind), now.text, "${now.kind.label}, ${now.text}. Open the forecast", { state.onOpen(bounds.rect()) })
        state.problem == WeatherProblem.NEEDS_PERMISSION ->
            Quad(Icons.Outlined.Cloud, "Weather", "Show the weather where you are", { permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) })
        state.problem == WeatherProblem.NEEDS_PLACE -> Quad(Icons.Outlined.Cloud, "Weather", "Choose a place for the weather", onOpenSettings)
        state.problem == WeatherProblem.NO_LOCATION ->
            Quad(Icons.Outlined.LocationOff, "–°", "Location unavailable for the weather. Try again", state.onRetry)
        state.problem != null -> Quad(Icons.Outlined.CloudOff, "–°", "Weather unavailable offline. Try again", state.onRetry)
        else -> return
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClickLabel = label,
                onLongClickLabel = "Choose the weather app",
                onLongClick = state.onChooseApp,
                onClick = action,
            )
            .onPlaced { bounds.coordinates = it }
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .alpha(if (now != null) 1f else 0.7f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
        Text(text, style = style, modifier = Modifier.padding(start = 6.dp))
    }
}

private data class Quad(val icon: ImageVector, val text: String, val label: String, val action: () -> Unit)

/** A web search for the weather: what tapping the weather does if you choose no app. */
fun openWebForecast(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "weather").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun openAlarms(context: Context) {
    runCatching { context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun openCalendar(context: Context) {
    val uri = ContentUris.appendId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time"), System.currentTimeMillis()).build()
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Pulls down the notification shade, as a swipe down on the home screen does on most phones. */
@android.annotation.SuppressLint("WrongConstant")
fun expandNotifications(context: Context) {
    runCatching {
        val manager = context.getSystemService("statusbar")
        Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(manager)
    }
}

