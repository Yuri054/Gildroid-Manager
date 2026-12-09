@file:OptIn(ExperimentalLayoutApi::class)

package com.mule.app

import android.os.Build
import android.os.Bundle
import android.view.Display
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AvTimer
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.AvTimer
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mule.app.audio.Tone
import com.mule.app.data.ThemeMode
import com.mule.app.ui.screens.ListenScreen
import com.mule.app.ui.screens.MetronomeScreen
import com.mule.app.ui.screens.RiffScreen
import com.mule.app.ui.screens.RiffsScreen
import com.mule.app.ui.screens.SettingsScreen
import com.mule.app.ui.screens.TunerScreen
import com.mule.app.ui.theme.MuleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        val app = application as MuleApp
        val settings = app.settings

        // After a crash, show only the report, without starting anything that might
        // crash again, so it can always be copied. "Continue" starts the app normally.
        val lastCrash = CrashLog.take(this)
        if (lastCrash != null) {
            setContent {
                MuleTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = settings.dynamicColor.value) {
                    Surface { CrashScreen(lastCrash, onContinue = ::recreate) }
                }
            }
            return
        }

        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            MuleTheme(darkTheme = dark, dynamicColor = dynamicColor) {
                Surface { MuleUi(app) }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Without a foreground service, sound in the background would be cut off at random; stop it cleanly instead.
        if (!isChangingConfigurations) {
            (application as MuleApp).metronome.stop()
            Tone.stop()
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

private const val ROUTE_TUNER = "tuner"
private const val ROUTE_RIFFS = "riffs"
private const val ROUTE_LISTEN = "listen"
private const val ROUTE_METRONOME = "metronome"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_CAPTURE = "capture"
private const val ROUTE_RIFF = "riff/"

private enum class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    TUNER(ROUTE_TUNER, "Tuner", Icons.Outlined.Speed, Icons.Filled.Speed),
    RIFFS(ROUTE_RIFFS, "Riffs", Icons.Outlined.LibraryMusic, Icons.Filled.LibraryMusic),
    LISTEN(ROUTE_LISTEN, "Listen", Icons.Outlined.Hearing, Icons.Filled.Hearing),
    METRONOME(ROUTE_METRONOME, "Metronome", Icons.Outlined.AvTimer, Icons.Filled.AvTimer),
}

@Composable
private fun MuleUi(app: MuleApp) {
    val stack = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(ROUTE_TUNER) }
    val stateHolder = rememberSaveableStateHolder()
    LaunchedEffect(Unit) { app.riffs.load() }

    fun navigate(route: String) {
        if (stack.last() != route) stack.add(route)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else stack[0] = ROUTE_TUNER
    }
    /** Shows a riff that was just saved in place of the screen that saved it. */
    fun replaceWith(route: String) {
        if (stack.size > 1 && stack.last() == ROUTE_CAPTURE) stack[stack.lastIndex] = route else navigate(route)
    }

    BackHandler(enabled = stack.size > 1 || stack[0] != ROUTE_TUNER, onBack = ::back)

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
                val openSettings = { navigate(ROUTE_SETTINGS) }
                when {
                    r == ROUTE_SETTINGS -> SettingsScreen(app.settings, app.riffs, onBack = ::back)
                    r.startsWith(ROUTE_RIFF) -> RiffScreen(
                        app.riffs, app.settings, app.scope, r.removePrefix(ROUTE_RIFF).toLong(), onBack = ::back,
                    )
                    r == ROUTE_CAPTURE -> ListenScreen(
                        app.mic, app.settings, app.riffs, app.scope,
                        capture = true,
                        onSaved = { replaceWith(ROUTE_RIFF + it) },
                        onBack = ::back,
                        onOpenSettings = openSettings,
                    )
                    r == ROUTE_RIFFS -> RiffsScreen(
                        app.riffs, app.settings, app.scope,
                        onOpen = { navigate(ROUTE_RIFF + it) },
                        onRecord = { navigate(ROUTE_CAPTURE) },
                        onOpenSettings = openSettings,
                        modifier = tabModifier,
                    )
                    r == ROUTE_LISTEN -> ListenScreen(
                        app.mic, app.settings, app.riffs, app.scope,
                        capture = false,
                        onSaved = { navigate(ROUTE_RIFF + it) },
                        onBack = ::back,
                        onOpenSettings = openSettings,
                        modifier = tabModifier,
                    )
                    r == ROUTE_METRONOME -> MetronomeScreen(app.metronome, app.settings, openSettings, tabModifier)
                    else -> TunerScreen(app.mic, app.settings, app.riffs, openSettings, tabModifier)
                }
            }
        }
    }
}

private fun depth(route: String): Int = when (route) {
    ROUTE_TUNER, ROUTE_RIFFS, ROUTE_LISTEN, ROUTE_METRONOME -> 0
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
        Text("Mule closed unexpectedly", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Your riffs are safe. Copy this report and send it along, so the problem can be fixed.",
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
