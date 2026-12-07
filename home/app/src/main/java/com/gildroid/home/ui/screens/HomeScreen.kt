package com.gildroid.home.ui.screens

import android.app.AlarmManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlin.math.sign
import android.os.BatteryManager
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
    family: List<LaunchableApp>,
    favourites: List<LaunchableApp>,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuAt by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier
            .fillMaxSize()
            .homeGestures(drawer, onPullDown = { expandNotifications(context) })
            .pointerInput(Unit) { detectTapGestures(onLongPress = { menuAt = it }) },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(48.dp))
            Glance(darkText, word, onOpenWord = wordNerd?.let { app -> { bounds: android.graphics.Rect? -> onOpen(app, bounds) } })
            Spacer(Modifier.weight(1f))
            val rowStyle = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontSize = 24.sp, lineHeight = 30.sp), darkText)
            Column(Modifier.weight(3f, fill = false)) {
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
                        iconSize = 36.dp,
                        labelStyle = rowStyle,
                        onOpen = onOpen,
                        menu = { bounds, dismiss -> AppMenu(app, bounds, settings, inDrawer = false, onDismiss = dismiss) },
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (family.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    for (app in family) {
                        AppTile(
                            app,
                            iconSize = 40.dp,
                            labelStyle = null,
                            onOpen = onOpen,
                            modifier = Modifier.width(56.dp),
                            menu = { bounds, dismiss -> AppMenu(app, bounds, settings, inDrawer = false, onDismiss = dismiss) },
                        )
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

@Composable
private fun rememberGlance(): State<GlanceInfo> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val glance = remember { mutableStateOf(GlanceInfo(ZonedDateTime.now(), null, null)) }
    LaunchedEffect(lifecycle) {
        val battery = context.getSystemService(BatteryManager::class.java)
        val alarms = context.getSystemService(AlarmManager::class.java)
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                glance.value = GlanceInfo(
                    now = ZonedDateTime.now(),
                    battery = runCatching { battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }
                        .getOrNull()?.takeIf { it in 0..100 },
                    nextAlarm = runCatching { alarms?.nextAlarmClock?.triggerTime }.getOrNull(),
                )
                delay(60_000L - System.currentTimeMillis() % 60_000L + 20L)
            }
        }
    }
    return glance
}

@Composable
private fun Glance(darkText: Boolean, word: WordOfTheDay?, onOpenWord: ((android.graphics.Rect?) -> Unit)?) {
    val context = LocalContext.current
    val info by rememberGlance()
    val now = info.now
    val locale = LocalConfiguration.current.locales[0]
    val is24 = DateFormat.is24HourFormat(context)
    val time = remember(now, is24, locale) { now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", locale)) }
    val datePattern = remember(locale) { DateFormat.getBestDateTimePattern(locale, "EEEdMMM") }
    val date = remember(now.toLocalDate(), datePattern) { now.format(DateTimeFormatter.ofPattern(datePattern, locale)) }
    val alarm = remember(info.nextAlarm, is24, locale) {
        info.nextAlarm?.let {
            val pattern = DateFormat.getBestDateTimePattern(locale, if (is24) "EEEHHmm" else "EEEhmma")
            Instant.ofEpochMilli(it).atZone(now.zone).format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }
    val textColor = if (darkText) Color(0xDE000000) else Color.White
    val small = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontSize = 17.sp, lineHeight = 24.sp), darkText)

    Column {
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

