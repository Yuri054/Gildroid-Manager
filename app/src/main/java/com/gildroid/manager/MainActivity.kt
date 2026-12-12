package com.gildroid.manager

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
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.gildroid.manager.data.AppRepository
import com.gildroid.manager.data.Catalog
import com.gildroid.manager.data.ThemeMode
import com.gildroid.manager.data.UpdateCheckJob
import com.gildroid.manager.ui.components.Launch
import com.gildroid.manager.ui.screens.AppActions
import com.gildroid.manager.ui.screens.AppDetailScreen
import com.gildroid.manager.ui.screens.VersionHistoryScreen
import com.gildroid.manager.ui.screens.AppsScreen
import com.gildroid.manager.ui.screens.SettingsScreen
import com.gildroid.manager.ui.theme.GildroidTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        val app = application as GildroidApp
        val settings = app.settings

        // After a crash, show only the report, without starting anything that might
        // crash again, so it can always be copied. "Continue" starts the app normally.
        val lastCrash = CrashLog.take(this)
        if (lastCrash != null) {
            setContent {
                GildroidTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = settings.dynamicColor.value) {
                    Surface { CrashScreen(lastCrash, onContinue = ::recreate) }
                }
            }
            return
        }
        val repository = app.repository

        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            GildroidTheme(darkTheme = dark, dynamicColor = dynamicColor) {
                Surface { GildroidUi(repository) }
            }
        }

        // Show Android's install confirmation whenever an install needs one, one at a time:
        // while a prompt is on top this activity isn't resumed, so the next one waits.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                repository.pendingTasks.collect {
                    val (appId, intent) = repository.nextConfirmation() ?: return@collect
                    repository.markConfirmationShown(appId)
                    Launch.start(this@MainActivity, intent)
                }
            }
        }

        // Off the main thread: it's a binder call and nothing on screen depends on it.
        lifecycleScope.launch(Dispatchers.Default) {
            UpdateCheckJob.sync(applicationContext, settings.backgroundChecks.value)
        }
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
}

private const val ROUTE_APPS = "apps"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_APP = "app/"
private const val ROUTE_HISTORY = "history/"
private const val UPDATE_ALL = "*"

@Composable
private fun GildroidUi(repository: AppRepository) {
    val context = LocalContext.current
    val stack = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(ROUTE_APPS) }
    val stateHolder = rememberSaveableStateHolder()
    // Installs the user asked for while the "install apps" permission was missing.
    var waitingForPermission by rememberSaveable { mutableStateOf(listOf<String>()) }
    var showPermissionDialog by rememberSaveable { mutableStateOf(false) }

    fun navigate(route: String) {
        if (stack.last() != route) stack.add(route)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    fun runInstall(id: String) = if (id == UPDATE_ALL) repository.updateAll() else repository.install(id)
    fun requestInstall(id: String) {
        if (repository.installer.canInstall()) {
            runInstall(id)
        } else {
            if (id !in waitingForPermission) waitingForPermission = waitingForPermission + id
            showPermissionDialog = true
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        repository.refreshInstalled()
        repository.refresh(force = false)
        UpdateCheckJob.clearNotification(context)
        if (waitingForPermission.isNotEmpty() && repository.installer.canInstall()) {
            waitingForPermission.forEach(::runInstall)
            waitingForPermission = emptyList()
        }
    }

    val actions = remember(repository) {
        AppActions(
            open = { navigate(ROUTE_APP + it) },
            install = ::requestInstall,
            updateAll = { requestInstall(UPDATE_ALL) },
            launch = { Launch.app(context, it.app.packageName) },
            cancel = repository::cancel,
            confirm = repository::retryConfirmation,
            dismissFailure = repository::dismissFailure,
            uninstall = { Launch.uninstall(context, it.app.packageName) },
            history = { navigate(ROUTE_HISTORY + it) },
        )
    }

    BackHandler(enabled = stack.size > 1, onBack = ::back)

    AnimatedContent(
        targetState = stack.last(),
        transitionSpec = {
            val forward = depth(targetState) >= depth(initialState)
            val sign = if (forward) 1 else -1
            (slideInHorizontally(tween(300)) { sign * it / 8 } + fadeIn(tween(300)))
                .togetherWith(slideOutHorizontally(tween(300)) { -sign * it / 8 } + fadeOut(tween(150)))
        },
        label = "screens",
    ) { route ->
        stateHolder.SaveableStateProvider(route) {
            when {
                route == ROUTE_SETTINGS -> SettingsScreen(repository, onBack = ::back)
                route.startsWith(ROUTE_HISTORY) -> {
                    val id = route.removePrefix(ROUTE_HISTORY)
                    val entries by repository.entries.collectAsStateWithLifecycle()
                    VersionHistoryScreen(entries.firstOrNull { it.app.id == id }, onBack = ::back)
                }
                route.startsWith(ROUTE_APP) -> {
                    val id = route.removePrefix(ROUTE_APP)
                    val entries by repository.entries.collectAsStateWithLifecycle()
                    AppDetailScreen(entries.firstOrNull { it.app.id == id }, actions, onBack = ::back)
                }
                else -> AppsScreen(repository, actions, onOpenSettings = { navigate(ROUTE_SETTINGS) })
            }
        }
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = {
                showPermissionDialog = false
                waitingForPermission = emptyList()
            },
            title = { Text("Allow installing apps") },
            text = {
                Text(
                    "Android needs your permission before ${Catalog.self.name} can install apps. " +
                        "Turn on “Allow from this source” on the next screen, then come back.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionDialog = false
                    Launch.installPermissionSettings(context)
                }) { Text("Open settings") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPermissionDialog = false
                    waitingForPermission = emptyList()
                }) { Text("Not now") }
            },
        )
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
        Text("Gildroid closed unexpectedly", style = MaterialTheme.typography.headlineSmall)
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
            OutlinedButton(onClick = onContinue) { Text("Continue") }
            Button(onClick = { clipboard.setText(AnnotatedString(report)) }) { Text("Copy report") }
        }
    }
}

private fun depth(route: String): Int = when {
    route == ROUTE_APPS -> 0
    route.startsWith(ROUTE_HISTORY) -> 2
    else -> 1
}
