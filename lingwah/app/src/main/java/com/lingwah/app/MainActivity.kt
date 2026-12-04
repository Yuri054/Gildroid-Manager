package com.lingwah.app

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.lingwah.app.data.Reminder
import com.lingwah.app.data.ThemeMode
import com.lingwah.app.ui.screens.CourseScreen
import com.lingwah.app.ui.screens.HomeScreen
import com.lingwah.app.ui.screens.SettingsScreen
import com.lingwah.app.ui.screens.StudyScreen
import com.lingwah.app.ui.theme.LingwahTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        val app = application as LingwahApp
        val settings = app.settings

        // After a crash, show only the report, without starting anything that might
        // crash again, so it can always be copied. "Continue" starts the app normally.
        val lastCrash = CrashLog.take(this)
        if (lastCrash != null) {
            setContent {
                LingwahTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = settings.dynamicColor.value) {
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
            LingwahTheme(darkTheme = dark, dynamicColor = dynamicColor) {
                Surface { LingwahUi(app) }
            }
        }

        // Off the main thread: binder calls that nothing on screen waits for.
        lifecycleScope.launch(Dispatchers.Default) {
            Reminder.sync(applicationContext, settings)
            Reminder.cancelNotification(applicationContext)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) (application as LingwahApp).speaker.stop()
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

private const val ROUTE_HOME = "home"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_COURSE = "course/"
private const val ROUTE_STUDY = "study/"

@Composable
private fun LingwahUi(app: LingwahApp) {
    val lingwah = app.lingwah
    val stack = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(ROUTE_HOME) }
    val stateHolder = rememberSaveableStateHolder()

    fun navigate(route: String) {
        if (stack.last() != route) stack.add(route)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    BackHandler(enabled = stack.size > 1, onBack = ::back)

    AnimatedContent(
        targetState = stack.last(),
        transitionSpec = {
            val sign = if (stack.indexOf(targetState) >= stack.indexOf(initialState)) 1 else -1
            (slideInHorizontally(tween(300)) { sign * it / 8 } + fadeIn(tween(300)))
                .togetherWith(slideOutHorizontally(tween(300)) { -sign * it / 8 } + fadeOut(tween(150)))
        },
        label = "screens",
    ) { route ->
        stateHolder.SaveableStateProvider(route) {
            when {
                route == ROUTE_SETTINGS -> SettingsScreen(app.settings, onBack = ::back)
                route.startsWith(ROUTE_STUDY) -> StudyScreen(lingwah, app.speaker, route.removePrefix(ROUTE_STUDY), onBack = ::back)
                route.startsWith(ROUTE_COURSE) -> {
                    val code = route.removePrefix(ROUTE_COURSE)
                    CourseScreen(lingwah, app.speaker, code, onBack = ::back, onStudy = { navigate(ROUTE_STUDY + code) })
                }
                else -> HomeScreen(
                    lingwah,
                    onStudy = { navigate(ROUTE_STUDY + it) },
                    onOpenCourse = { navigate(ROUTE_COURSE + it) },
                    onOpenSettings = { navigate(ROUTE_SETTINGS) },
                )
            }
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
        Text("Lingwah closed unexpectedly", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Your progress is safe. Copy this report and send it along, so the problem can be fixed.",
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
