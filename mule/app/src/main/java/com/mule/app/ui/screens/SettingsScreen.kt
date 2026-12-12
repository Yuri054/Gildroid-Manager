@file:OptIn(ExperimentalMaterial3Api::class)

package com.mule.app.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mule.app.AppIcon
import com.mule.app.BuildConfig
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.mule.app.data.Backup
import com.mule.app.data.Riffs
import com.mule.app.data.Settings
import com.mule.app.data.Stats
import com.mule.app.data.ThemeMode
import com.mule.app.ui.components.SectionHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SettingsScreen(settings: Settings, riffs: Riffs, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val a4 by settings.a4.collectAsStateWithLifecycle()
    val practice by riffs.practice.collectAsStateWithLifecycle()
    val stats = remember(practice) { Stats.of(practice, LocalDate.now()) }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showIconDialog by rememberSaveable { mutableStateOf(false) }
    var appIcon by remember { mutableStateOf(AppIcon.current(context)) }
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }

    fun say(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { Backup.write(context, riffs, settings, uri) } }
            say(
                result.fold(
                    onSuccess = { if (it == 1) "Backed up 1 riff" else "Backed up $it riffs" },
                    onFailure = { "Couldn't back up: ${it.message ?: "unknown error"}" },
                ),
            )
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmRestore = uri
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            SectionHeader("Practice")
            ListItem(
                leadingContent = { Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null) },
                headlineContent = {
                    Text(if (stats.currentStreak == 1) "1-day streak" else "${stats.currentStreak}-day streak")
                },
                supportingContent = {
                    Text(
                        (if (stats.todaySeconds > 0) "${Stats.duration(stats.todaySeconds)} today" else "Nothing yet today") +
                            " · best ${stats.longestStreak} days. Missing a day or two in a week won't end it. A day counts after a minute of tuning, playing to the pitch finder, recording, playing riffs back or the metronome.",
                    )
                },
            )

            com.mule.app.reminder.StreakReminderSettings()

            SectionHeader("Tuner")
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                headlineContent = { Text("Reference pitch") },
                supportingContent = { Text("A4 = $a4 Hz. Most music uses 440") },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { settings.setA4(a4 - 1) }, enabled = a4 > Settings.MIN_A4) {
                            Icon(Icons.Outlined.Remove, contentDescription = "Lower")
                        }
                        IconButton(onClick = { settings.setA4(a4 + 1) }, enabled = a4 < Settings.MAX_A4) {
                            Icon(Icons.Outlined.Add, contentDescription = "Higher")
                        }
                    }
                },
            )
            if (a4 != 440) {
                ListItem(
                    modifier = Modifier.clickable { settings.setA4(440) },
                    headlineContent = { Text("Reset to 440 Hz") },
                    leadingContent = { Icon(Icons.Outlined.Tune, contentDescription = null, tint = androidx.compose.ui.graphics.Color.Transparent) },
                )
            }

            SectionHeader("Backup")
            ListItem(
                modifier = Modifier.clickable { backup.launch("mule-${LocalDate.now()}.zip") },
                leadingContent = { Icon(Icons.Outlined.Upload, contentDescription = null) },
                headlineContent = { Text("Back up") },
                supportingContent = { Text("Save every riff, recording and video, your practice log and settings to a file you choose") },
            )
            ListItem(
                modifier = Modifier.clickable { restore.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                leadingContent = { Icon(Icons.Outlined.Download, contentDescription = null) },
                headlineContent = { Text("Restore") },
                supportingContent = { Text("Replace everything with a backup") },
            )

            SectionHeader("Appearance")
            ListItem(
                modifier = Modifier.clickable { showThemeDialog = true },
                leadingContent = { Icon(Icons.Outlined.DarkMode, contentDescription = null) },
                headlineContent = { Text("Theme") },
                supportingContent = { Text(themeMode.label) },
            )
            ListItem(
                modifier = Modifier.clickable { showIconDialog = true },
                leadingContent = { IconPreview(appIcon, 24.dp) },
                headlineContent = { Text("App icon") },
                supportingContent = { Text(appIcon.label) },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    modifier = Modifier.clickable { settings.setDynamicColor(!dynamicColor) },
                    leadingContent = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                    headlineContent = { Text("Dynamic colour") },
                    supportingContent = { Text("Use colours from your wallpaper") },
                    trailingContent = { Switch(checked = dynamicColor, onCheckedChange = settings::setDynamicColor) },
                )
            }

            SectionHeader("About")
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                headlineContent = { Text("Mule") },
                supportingContent = { Text("Version ${BuildConfig.VERSION_NAME} · build ${BuildConfig.COMMIT}\nYour riffs stay on this phone.") },
            )
        }
    }

    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Restore this backup?") },
            text = { Text("Every riff and setting on this phone will be replaced by the ones in the backup. Mule restarts afterwards.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = null
                    scope.launch {
                        val result = runCatching { withContext(Dispatchers.IO) { Backup.restore(context, riffs, settings, uri) } }
                        result.fold(
                            onSuccess = { Backup.restart(context) },
                            onFailure = { say(if (it is IllegalStateException) it.message ?: "Couldn't restore" else "Couldn't read that backup") },
                        )
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Cancel") } },
        )
    }

    if (showIconDialog) {
        AlertDialog(
            onDismissRequest = { showIconDialog = false },
            title = { Text("App icon") },
            text = {
                Column {
                    AppIcon.entries.forEach { icon ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = icon == appIcon,
                                    role = Role.RadioButton,
                                    onClick = {
                                        if (icon != appIcon) {
                                            AppIcon.set(context, icon)
                                            appIcon = icon
                                            say("Your home screen may take a moment to show the new icon")
                                        }
                                        showIconDialog = false
                                    },
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = icon == appIcon, onClick = null)
                            Box(Modifier.padding(horizontal = 16.dp)) { IconPreview(icon, 48.dp) }
                            Column(Modifier.weight(1f)) {
                                Text(icon.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    icon.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showIconDialog = false }) { Text("Cancel") } },
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Theme") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = mode == themeMode,
                                    role = Role.RadioButton,
                                    onClick = {
                                        settings.setThemeMode(mode)
                                        showThemeDialog = false
                                    },
                                )
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = mode == themeMode, onClick = null)
                            Text(mode.label, modifier = Modifier.padding(start = 16.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showThemeDialog = false }) { Text("Cancel") } },
        )
    }
}

/** The launcher icon as the home screen shows it: the middle of the adaptive icon, in a circle. */
@Composable
private fun IconPreview(icon: AppIcon, size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(0xFF8C4A1F)),
        contentAlignment = Alignment.Center,
    ) {
        // The foreground is drawn on 108 units, of which the middle 72 show.
        Image(painterResource(icon.foreground), contentDescription = null, modifier = Modifier.requiredSize(size * 1.5f))
    }
}
