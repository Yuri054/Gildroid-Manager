@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.scribidib.app

import com.scribidib.app.widget.GildroidWidget
import com.scribidib.app.widget.ScribidibWidget
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Reminder
import com.scribidib.app.data.Settings
import com.scribidib.app.data.ThemeMode
import com.scribidib.app.ui.components.AppTitle
import com.scribidib.app.ui.components.longDate
import com.scribidib.app.ui.screens.CalendarScreen
import com.scribidib.app.ui.screens.EntryEditor
import com.scribidib.app.ui.screens.JournalScreen
import com.scribidib.app.ui.screens.NoteEditor
import com.scribidib.app.ui.screens.NotesScreen
import com.scribidib.app.ui.screens.SettingsScreen
import com.scribidib.app.ui.theme.ScribidibTheme
import com.scribidib.app.ui.theme.WritingFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private var locked by mutableStateOf(false)
    /** When the app last went to the background (elapsedRealtime), or 0. */
    private var stoppedAt = 0L
    /** Show the unlock prompt by itself once each time the app locks, not again after a cancel. */
    private var promptOnResume = false
    private lateinit var lock: Lock

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        val app = application as ScribidibApp
        val settings = app.settings
        lock = Lock(this) { locked = false }

        // After a crash, show only the report, without starting anything that might
        // crash again, so it can always be copied. "Continue" starts the app normally.
        val lastCrash = CrashLog.take(this)
        if (lastCrash != null) {
            setContent {
                ScribidibTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = settings.dynamicColor.value) {
                    Surface { CrashScreen(lastCrash, onContinue = ::recreate) }
                }
            }
            return
        }

        if (savedInstanceState == null) {
            locked = settings.appLock.value
            promptOnResume = locked
        } else {
            locked = savedInstanceState.getBoolean(KEY_LOCKED)
            stoppedAt = savedInstanceState.getLong(KEY_STOPPED_AT)
        }
        val journal = app.journal

        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            ScribidibTheme(darkTheme = dark, dynamicColor = dynamicColor) {
                Surface {
                    if (locked) {
                        LockScreen(onUnlock = lock::prompt)
                    } else {
                        ScribidibUi(journal, settings)
                    }
                }
            }
        }

        // Keep the journal out of screenshots and the recent-apps preview while the lock is on.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                settings.appLock.collect { on ->
                    if (on) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        locked = false
                    }
                }
            }
        }

        // Off the main thread: binder calls that nothing on screen waits for.
        lifecycleScope.launch(Dispatchers.Default) {
            Reminder.sync(applicationContext, settings)
            Reminder.cancelNotification(applicationContext)
        }
    }

    override fun onStart() {
        super.onStart()
        val app = application as ScribidibApp
        val now = SystemClock.elapsedRealtime()
        val wasAway = stoppedAt != 0L && now - stoppedAt > LOCK_AFTER_MS && now > app.awayUntil
        app.awayUntil = 0L
        if (app.settings.appLock.value && wasAway) {
            locked = true
            promptOnResume = true
        }
        stoppedAt = 0L
    }

    override fun onResume() {
        super.onResume()
        if (locked && promptOnResume) {
            promptOnResume = false
            lock.prompt()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
        // Today's entry shows on the home-screen widget straight away.
        GildroidWidget.refresh(this, ScribidibWidget::class.java)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_LOCKED, locked)
        outState.putLong(KEY_STOPPED_AT, stoppedAt)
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

    private companion object {
        const val KEY_LOCKED = "locked"
        const val KEY_STOPPED_AT = "stopped_at"
        /** Leaving the app for less than this doesn't lock it, so a quick look elsewhere is painless. */
        const val LOCK_AFTER_MS = 60_000L
    }
}

private const val ROUTE_TODAY = "today"
private const val ROUTE_JOURNAL = "journal"
private const val ROUTE_CALENDAR = "calendar"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ENTRY = "entry/"
private const val ROUTE_NOTES = "notes"
private const val ROUTE_NOTE = "note/"

private enum class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    TODAY(ROUTE_TODAY, "Today", Icons.Outlined.EditNote, Icons.Filled.EditNote),
    JOURNAL(ROUTE_JOURNAL, "Journal", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    CALENDAR(ROUTE_CALENDAR, "Calendar", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    NOTES(ROUTE_NOTES, "Notes", Icons.AutoMirrored.Outlined.StickyNote2, Icons.AutoMirrored.Filled.StickyNote2),
}

@Composable
private fun ScribidibUi(journal: Journal, settings: Settings) {
    val stack = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(ROUTE_TODAY) }
    val stateHolder = rememberSaveableStateHolder()
    // The date rolls over while the app sits open overnight.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { today = LocalDate.now() }

    fun navigate(route: String) {
        if (stack.last() != route) stack.add(route)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else stack[0] = ROUTE_TODAY
    }
    fun open(day: LocalDate) = if (day == today && stack.size == 1) {
        stack[0] = ROUTE_TODAY
    } else {
        navigate(ROUTE_ENTRY + day.toEpochDay())
    }

    BackHandler(enabled = stack.size > 1 || stack[0] != ROUTE_TODAY, onBack = ::back)

    val route = stack.last()
    val onTab = stack.size == 1
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(
                visible = onTab && !WindowInsets.isImeVisible,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        val selected = route == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { stack[0] = tab.route },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { outer ->
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                val forward = depth(targetState) >= depth(initialState)
                if (depth(targetState) == 0 && depth(initialState) == 0) {
                    fadeIn(tween(200)).togetherWith(fadeOut(tween(120)))
                } else {
                    val sign = if (forward) 1 else -1
                    (slideInHorizontally(tween(300)) { sign * it / 8 } + fadeIn(tween(300)))
                        .togetherWith(slideOutHorizontally(tween(300)) { -sign * it / 8 } + fadeOut(tween(150)))
                }
            },
            label = "screens",
        ) { r ->
            stateHolder.SaveableStateProvider(r) {
                val tabModifier = Modifier.padding(bottom = outer.calculateBottomPadding())
                when {
                    r == ROUTE_SETTINGS -> SettingsScreen(settings, journal, onBack = ::back)
                    r.startsWith(ROUTE_ENTRY) -> {
                        val day = LocalDate.ofEpochDay(r.removePrefix(ROUTE_ENTRY).toLong())
                        EntryScreen(journal, settings, day, today, onBack = ::back)
                    }
                    r.startsWith(ROUTE_NOTE) -> NoteEditor(journal, r.removePrefix(ROUTE_NOTE).toLong(), onBack = ::back)
                    r == ROUTE_NOTES -> NotesScreen(
                        journal,
                        onOpen = { navigate(ROUTE_NOTE + it) },
                        onNew = { navigate(ROUTE_NOTE + journal.newNoteId()) },
                        onOpenSettings = { navigate(ROUTE_SETTINGS) },
                        modifier = tabModifier,
                    )
                    r == ROUTE_JOURNAL -> JournalScreen(journal, ::open, { navigate(ROUTE_SETTINGS) }, tabModifier)
                    r == ROUTE_CALENDAR -> CalendarScreen(journal, today, ::open, { navigate(ROUTE_SETTINGS) }, tabModifier)
                    else -> TodayScreen(journal, settings, today, { navigate(ROUTE_SETTINGS) }, tabModifier)
                }
            }
        }
    }
}

private fun depth(route: String): Int = when (route) {
    ROUTE_TODAY, ROUTE_JOURNAL, ROUTE_CALENDAR, ROUTE_NOTES -> 0
    else -> 1
}

@Composable
private fun TodayScreen(journal: Journal, settings: Settings, today: LocalDate, onOpenSettings: () -> Unit, modifier: Modifier) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { AppTitle() },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
            )
        },
    ) { padding ->
        EntryEditor(journal, settings, today, isToday = true, contentPadding = padding)
    }
}

@Composable
private fun EntryScreen(journal: Journal, settings: Settings, day: LocalDate, today: LocalDate, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(day.longDate(), fontFamily = WritingFont) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        EntryEditor(journal, settings, day, isToday = day == today, contentPadding = padding)
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(24.dp))
        AppTitle()
        Text(
            "Your journal is locked",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 32.dp),
        )
        Button(onClick = onUnlock) {
            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Unlock")
        }
    }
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
        Text("Scribidib closed unexpectedly", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Your entries are safe. Copy this report and send it along, so the problem can be fixed.",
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
            OutlinedButton(onClick = onContinue) { Text("Continue") }
            Button(onClick = { clipboard.setText(AnnotatedString(report)) }) { Text("Copy report") }
        }
    }
}
