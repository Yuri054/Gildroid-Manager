package com.gildroid.home.ui.screens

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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
 * The home screen, over the wallpaper: the clock and date, Word Nerd's word of the
 * day, the Gildroid apps, your dock and a search bar. Swipe up for all apps, down
 * for notifications, and long-press anywhere for settings and wallpaper.
 */
@Composable
fun HomeScreen(
    drawer: DrawerState,
    settings: Settings,
    darkText: Boolean,
    word: WordOfTheDay?,
    wordNerd: LaunchableApp?,
    family: List<LaunchableApp>,
    missingFamily: Int,
    manager: LaunchableApp?,
    dock: List<LaunchableApp>,
    dockLabels: Boolean,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pullThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    // How far a drag has gone down, to open notifications. Not read while composing.
    val pulled = remember { mutableFloatStateOf(0f) }
    var menuAt by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier
            .fillMaxSize()
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { dy ->
                    if (!drawer.isClosed || (dy < 0f && pulled.floatValue <= 0f)) {
                        drawer.dragBy(dy)
                    } else {
                        pulled.floatValue += dy
                    }
                },
                onDragStarted = { pulled.floatValue = 0f },
                onDragStopped = { velocity ->
                    if (drawer.isClosed && (pulled.floatValue > pullThreshold || velocity > 1500f)) {
                        expandNotifications(context)
                    } else {
                        drawer.settle(velocity)
                    }
                },
            )
            .pointerInput(Unit) { detectTapGestures(onLongPress = { menuAt = it }) },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(28.dp))
            ClockAndDate(darkText)
            if (word != null && wordNerd != null) {
                Spacer(Modifier.height(20.dp))
                WordCard(word, onClick = { bounds -> onOpen(wordNerd, bounds) })
            }
            Spacer(Modifier.weight(1f))
            if (family.isNotEmpty()) {
                FamilyCard(family, missingFamily, manager, settings, onOpen)
                Spacer(Modifier.height(12.dp))
            }
            if (dock.isNotEmpty()) {
                Row(Modifier.fillMaxWidth()) {
                    val labelStyle = if (dockLabels) wallpaperTextStyle(MaterialTheme.typography.labelMedium, darkText) else null
                    for (app in dock) {
                        AppTile(
                            app,
                            iconSize = 56.dp,
                            labelStyle = labelStyle,
                            onOpen = onOpen,
                            modifier = Modifier.weight(1f),
                            menu = { bounds, dismiss -> AppMenu(app, bounds, settings, inDrawer = false, onDismiss = dismiss) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            SearchBar(onClick = { drawer.open(keyboard = true) })
            Spacer(Modifier.height(12.dp))
        }

        val at = menuAt
        if (at != null) {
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

/** The time, updated on the minute while the home screen is showing. */
@Composable
private fun rememberNow(): State<ZonedDateTime> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now = remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now.value = ZonedDateTime.now()
                delay(60_000L - System.currentTimeMillis() % 60_000L + 20L)
            }
        }
    }
    return now
}

@Composable
private fun ClockAndDate(darkText: Boolean) {
    val context = LocalContext.current
    val now by rememberNow()
    val locale = LocalConfiguration.current.locales[0]
    val is24 = DateFormat.is24HourFormat(context)
    val time = remember(now, is24, locale) { now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", locale)) }
    val datePattern = remember(locale) { DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM") }
    val date = remember(now.toLocalDate(), datePattern) { now.format(DateTimeFormatter.ofPattern(datePattern, locale)) }
    val typography = MaterialTheme.typography

    Column {
        Text(
            time,
            style = wallpaperTextStyle(
                typography.displayLarge.copy(fontFamily = TitleFont, fontWeight = FontWeight.Medium, fontSize = 76.sp, lineHeight = 84.sp),
                darkText,
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClickLabel = "Open alarms") {
                    runCatching { context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                .padding(horizontal = 4.dp),
        )
        Text(
            date,
            style = wallpaperTextStyle(typography.titleMedium.copy(fontWeight = FontWeight.Medium), darkText),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Open calendar") { openCalendar(context) }
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun openCalendar(context: Context) {
    val uri = ContentUris.appendId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time"), System.currentTimeMillis()).build()
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun WordCard(word: WordOfTheDay, onClick: (android.graphics.Rect?) -> Unit) {
    val bounds = remember { ScreenBounds() }
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = { onClick(bounds.rect()) },
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainer.copy(alpha = 0.92f),
        modifier = Modifier
            .fillMaxWidth()
            .onPlaced { bounds.coordinates = it },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text("Word of the day", style = MaterialTheme.typography.labelMedium, color = scheme.primary)
            Text(
                word.word,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = TitleFont,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 2.dp),
            )
            val detail = listOf(word.partOfSpeech, word.definition).filter { it.isNotBlank() }.joinToString(" · ")
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** The Gildroid apps you have, and a way to get the rest from Gildroid Manager. */
@Composable
private fun FamilyCard(
    family: List<LaunchableApp>,
    missing: Int,
    manager: LaunchableApp?,
    settings: Settings,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainer.copy(alpha = 0.92f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Gildroid",
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = TitleFont,
                    fontWeight = FontWeight.Bold,
                    color = scheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (missing > 0 && manager != null) {
                    val bounds = remember { ScreenBounds() }
                    TextButton(
                        onClick = { onOpen(manager, bounds.rect()) },
                        modifier = Modifier.onPlaced { bounds.coordinates = it },
                    ) { Text(if (missing == 1) "Get 1 more" else "Get $missing more") }
                }
            }
            val labelStyle = MaterialTheme.typography.labelMedium.copy(color = scheme.onSurface)
            val tile: @Composable (LaunchableApp, Modifier) -> Unit = { app, mod ->
                AppTile(
                    app,
                    iconSize = 48.dp,
                    labelStyle = labelStyle,
                    onOpen = onOpen,
                    modifier = mod,
                    menu = { bounds, dismiss -> AppMenu(app, bounds, settings, inDrawer = false, onDismiss = dismiss) },
                )
            }
            if (family.size <= 5) {
                Row(Modifier.fillMaxWidth()) {
                    for (app in family) tile(app, Modifier.weight(1f))
                    repeat(4 - family.size.coerceAtMost(4)) { Spacer(Modifier.weight(1f)) }
                }
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    for (app in family) tile(app, Modifier.width(76.dp))
                }
            }
        }
    }
}

@Composable
private fun SearchBar(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = scheme.surfaceContainerHigh.copy(alpha = 0.94f),
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            Text(
                "Search apps",
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
}

/** Pulls down the notification shade, as a swipe down on the home screen does on most phones. */
@android.annotation.SuppressLint("WrongConstant")
fun expandNotifications(context: Context) {
    runCatching {
        val manager = context.getSystemService("statusbar")
        Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(manager)
    }
}

