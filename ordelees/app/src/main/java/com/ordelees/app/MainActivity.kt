package com.ordelees.app

import com.ordelees.app.widget.GildroidWidget
import com.ordelees.app.widget.OrdeleesWidget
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
import com.ordelees.app.data.Strava
import com.ordelees.app.data.ThemeMode
import com.ordelees.app.ui.screens.AddFoodScreen
import com.ordelees.app.ui.screens.DescribeMealScreen
import com.ordelees.app.ui.screens.FoodEditorScreen
import com.ordelees.app.ui.screens.HomeScreen
import com.ordelees.app.ui.screens.MyFoodsScreen
import com.ordelees.app.ui.screens.ScanScreen
import com.ordelees.app.ui.theme.OrdeleesTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        val app = application as OrdeleesApp
        val settings = app.settings

        // After a crash, show only the report, without starting anything that might
        // crash again, so it can always be copied. "Continue" starts the app normally.
        val lastCrash = CrashLog.take(this)
        if (lastCrash != null) {
            setContent {
                OrdeleesTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = settings.dynamicColor.value) {
                    Surface { CrashScreen(lastCrash, onContinue = ::recreate) }
                }
            }
            return
        }

        if (savedInstanceState == null) handleRedirect(intent)
        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            OrdeleesTheme(darkTheme = dark, dynamicColor = dynamicColor) {
                Surface { OrdeleesUi(app) }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Whatever was logged shows on the home-screen widget straight away.
        GildroidWidget.refresh(this, OrdeleesWidget::class.java)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleRedirect(intent)
    }

    /** Strava sends the browser back to ordelees://localhost/strava?code=… after sign-in. */
    private fun handleRedirect(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "ordelees" || uri.path?.startsWith("/strava") != true) return
        val app = application as OrdeleesApp
        val code = uri.getQueryParameter("code")
        val error = uri.getQueryParameter("error")
        if (code == null) {
            app.message.value = if (error == "access_denied") "Strava wasn't connected" else "Strava sign-in didn't finish"
            return
        }
        app.scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { Strava.exchange(app.settings.strava.value, code) }
            }
            result.onSuccess { account ->
                app.settings.setStrava(account)
                app.message.value = "Connected to Strava as ${account.athlete}"
                runCatching { app.ordelees.syncStrava() }
                    .onSuccess { n -> if (n > 0) app.message.value = "Strava: $n ${if (n == 1) "activity" else "activities"} added" }
            }.onFailure { e ->
                app.message.value = "Couldn't connect to Strava (${e.message}). Check the client ID and secret."
            }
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

const val ROUTE_HOME = "home"
const val ROUTE_ADD = "add/" // add/<day>/<meal>
const val ROUTE_SCAN = "scan"
const val ROUTE_NEW_FOOD = "food/new/" // food/new/<barcode or empty>
const val ROUTE_EDIT_FOOD = "food/edit"
const val ROUTE_MY_FOODS = "myfoods"
const val ROUTE_DESCRIBE = "describe/" // describe/<day>/<meal>

@Composable
private fun OrdeleesUi(app: OrdeleesApp) {
    val stack = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(ROUTE_HOME) }
    val stateHolder = rememberSaveableStateHolder()

    fun navigate(route: String) {
        if (stack.last() != route) stack.add(route)
    }
    fun back() {
        if (stack.size > 1) {
            val gone = stack.removeAt(stack.lastIndex)
            // A screen closed for good forgets its saved state, so opening it again starts fresh.
            if (gone !in stack) stateHolder.removeState(gone)
        }
    }

    // A food made from the add screen opens there, ready to log.
    fun foodMade(food: com.ordelees.app.data.Food) {
        if (stack.getOrNull(stack.lastIndex - 1)?.startsWith(ROUTE_ADD) == true) app.madeFood = food
        back()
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
                route.startsWith(ROUTE_ADD) -> {
                    val parts = route.removePrefix(ROUTE_ADD).split('/')
                    AddFoodScreen(
                        app,
                        day = parts[0].toLong(),
                        meal = com.ordelees.app.data.Meal.entries[parts[1].toInt()],
                        onBack = ::back,
                        onScan = { navigate(ROUTE_SCAN) },
                        onNewFood = { barcode -> navigate(ROUTE_NEW_FOOD + (barcode ?: "")) },
                        onEditFood = { food -> app.foodToEdit = food; navigate(ROUTE_EDIT_FOOD) },
                        onDescribe = { navigate("$ROUTE_DESCRIBE${parts[0]}/${parts[1]}") },
                    )
                }
                route.startsWith(ROUTE_DESCRIBE) -> {
                    val parts = route.removePrefix(ROUTE_DESCRIBE).split('/')
                    DescribeMealScreen(
                        app,
                        day = parts[0].toLong(),
                        meal = com.ordelees.app.data.Meal.entries[parts[1].toInt()],
                        onBack = ::back,
                        // Logged: back past the add screen to the diary, which shows what was added.
                        onDone = { back(); back() },
                    )
                }
                route == ROUTE_SCAN -> ScanScreen(onBack = ::back, onBarcode = { app.scannedBarcode = it; back() })
                route.startsWith(ROUTE_NEW_FOOD) -> FoodEditorScreen(
                    app, existing = null, barcode = route.removePrefix(ROUTE_NEW_FOOD).ifEmpty { null },
                    onDone = ::foodMade, onBack = ::back,
                )
                route == ROUTE_EDIT_FOOD -> FoodEditorScreen(
                    app, existing = app.foodToEdit, barcode = null,
                    onDone = ::foodMade, onBack = ::back,
                )
                route == ROUTE_MY_FOODS -> MyFoodsScreen(
                    app, onBack = ::back,
                    onNew = { navigate(ROUTE_NEW_FOOD) },
                    onEdit = { food -> app.foodToEdit = food; navigate(ROUTE_EDIT_FOOD) },
                )
                else -> HomeScreen(
                    app,
                    onAdd = { day, meal -> navigate("$ROUTE_ADD$day/${meal.ordinal}") },
                    onMyFoods = { navigate(ROUTE_MY_FOODS) },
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
        Text("Ordelees closed unexpectedly", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Your diary is safe. Copy this report and send it along, so the problem can be fixed.",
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
