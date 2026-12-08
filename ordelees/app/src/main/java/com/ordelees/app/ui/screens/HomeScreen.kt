package com.ordelees.app.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.Meal
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    DIARY("Diary", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook),
    WEIGHT("Weight", Icons.Outlined.MonitorWeight, Icons.Filled.MonitorWeight),
    GOALS("Goals", Icons.Outlined.Flag, Icons.Filled.Flag),
    SETTINGS("Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
}

@Composable
fun HomeScreen(app: OrdeleesApp, onAdd: (Long, Meal) -> Unit, onMyFoods: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var day by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val tabs = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Messages from outside the screen, like the Strava sign-in's result.
    // (Collected here rather than keyed on the value: clearing it must not cancel the snackbar.)
    LaunchedEffect(Unit) {
        app.message.collect { m ->
            if (m != null) {
                app.message.value = null
                snackbar.showSnackbar(m)
            }
        }
    }

    // Pull new Strava activities when the app comes back, at most every 15 minutes.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val strava = app.settings.strava.value
        if (strava.connected && System.currentTimeMillis() - strava.lastSync > 15 * 60_000) {
            scope.launch { runCatching { app.ordelees.syncStrava() } }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = {
                            // Tapping Diary again goes back to today.
                            if (tab == i && t == Tab.DIARY) day = LocalDate.now().toEpochDay()
                            tab = i
                        },
                        icon = { Icon(if (tab == i) t.selectedIcon else t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        val inner = PaddingValues(bottom = padding.calculateBottomPadding())
        tabs.SaveableStateProvider(tab) {
            when (Tab.entries[tab]) {
                Tab.DIARY -> DiaryScreen(
                    app, day, onDay = { day = it }, onAdd = onAdd, snackbar = snackbar,
                    onGoals = { tab = Tab.GOALS.ordinal }, modifier = Modifier.padding(inner),
                )
                Tab.WEIGHT -> WeightScreen(app, snackbar, Modifier.padding(inner))
                Tab.GOALS -> GoalsScreen(app, Modifier.padding(inner))
                Tab.SETTINGS -> SettingsScreen(app, snackbar, onMyFoods = onMyFoods, modifier = Modifier.padding(inner))
            }
        }
    }
}
