@file:OptIn(ExperimentalMaterial3Api::class)

package com.lingwah.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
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
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingwah.app.BuildConfig
import com.lingwah.app.data.BackupFile
import com.lingwah.app.data.Lingwah
import com.lingwah.app.data.Reminder
import com.lingwah.app.data.Settings
import com.lingwah.app.data.ThemeMode
import com.lingwah.app.ui.components.SectionHeader
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun SettingsScreen(settings: Settings, lingwah: Lingwah, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var restoreUri by rememberSaveable { mutableStateOf<String?>(null) }
    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val out = context.contentResolver.openOutputStream(uri) ?: error("Couldn't open the file")
                lingwah.writeBackup(out)
            }
            snackbar.showSnackbar(if (result.isSuccess) "Backup saved" else "Couldn't save the backup")
        }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreUri = uri.toString()
    }
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val autoplay by settings.autoplay.collectAsStateWithLifecycle()
    val dailyGoal by settings.dailyGoal.collectAsStateWithLifecycle()
    var showGoalDialog by rememberSaveable { mutableStateOf(false) }
    val reminder by settings.reminder.collectAsStateWithLifecycle()
    val reminderTime by settings.reminderTime.collectAsStateWithLifecycle()
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showTimeDialog by rememberSaveable { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(Reminder.canNotify(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canNotify = Reminder.canNotify(context) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = it
    }
    fun setReminder(enabled: Boolean) {
        settings.setReminder(enabled)
        Reminder.sync(context, settings)
        if (enabled && !canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            SectionHeader("Studying")
            ListItem(
                modifier = Modifier.clickable { showGoalDialog = true },
                leadingContent = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                headlineContent = { Text("Daily goal") },
                supportingContent = { Text("${goalName(dailyGoal)} · $dailyGoal XP a day") },
            )
            ListItem(
                modifier = Modifier.clickable { settings.setAutoplay(!autoplay) },
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null) },
                headlineContent = { Text("Say words aloud") },
                supportingContent = { Text("Play each word's pronunciation when it's shown") },
                trailingContent = { Switch(checked = autoplay, onCheckedChange = settings::setAutoplay) },
            )
            ListItem(
                modifier = Modifier.clickable {
                    runCatching {
                        context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                leadingContent = { Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null) },
                headlineContent = { Text("Voices") },
                supportingContent = { Text("Lingwah uses your phone's text-to-speech. Add German and French voices there") },
            )

            SectionHeader("Reminder")
            ListItem(
                modifier = Modifier.clickable { setReminder(!reminder) },
                leadingContent = { Icon(Icons.Outlined.Notifications, contentDescription = null) },
                headlineContent = { Text("Remind me to study") },
                supportingContent = { Text("Once a day, unless you've already studied. Missing a day or two in a week won't end your streak") },
                trailingContent = { Switch(checked = reminder, onCheckedChange = ::setReminder) },
            )
            if (reminder) {
                ListItem(
                    modifier = Modifier.clickable { showTimeDialog = true },
                    leadingContent = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
                    headlineContent = { Text("Time") },
                    supportingContent = { Text(timeFormat.format(reminderTime)) },
                )
                if (!canNotify) {
                    ListItem(
                        modifier = Modifier.clickable {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                        leadingContent = { Icon(Icons.Outlined.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        headlineContent = { Text("Notifications are off") },
                        supportingContent = { Text("Tap to allow them in App info, so the reminder can show") },
                    )
                }
            }

            SectionHeader("Backup")
            ListItem(
                modifier = Modifier.clickable { backupSaver.launch("lingwah-backup-${LocalDate.now()}.json") },
                leadingContent = { Icon(Icons.Outlined.Backup, contentDescription = null) },
                headlineContent = { Text("Back up") },
                supportingContent = { Text("Save your progress and settings to a file, to keep on Drive or move to a new phone") },
            )
            ListItem(
                modifier = Modifier.clickable { backupPicker.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                leadingContent = { Icon(Icons.Outlined.SettingsBackupRestore, contentDescription = null) },
                headlineContent = { Text("Restore") },
                supportingContent = { Text("Replace your progress here with a backup") },
            )

            SectionHeader("Appearance")
            ListItem(
                modifier = Modifier.clickable { showThemeDialog = true },
                leadingContent = { Icon(Icons.Outlined.DarkMode, contentDescription = null) },
                headlineContent = { Text("Theme") },
                supportingContent = { Text(themeMode.label) },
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
                headlineContent = { Text("Lingwah") },
                supportingContent = {
                    Text(
                        "Version ${BuildConfig.VERSION_NAME} · build ${BuildConfig.COMMIT}\n" +
                            "Spaced repetition the Anki way: each word comes back just before you'd forget it.",
                    )
                },
            )
        }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restore this backup?") },
            text = { Text("Your progress and settings here are replaced with the backup's. Lingwah restarts when it's done.") },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri = null
                    scope.launch {
                        val result = runCatching {
                            val input = context.contentResolver.openInputStream(Uri.parse(uri)) ?: error("Couldn't open the file")
                            lingwah.restoreBackup(input)
                        }
                        val error = result.exceptionOrNull()
                        if (error == null) {
                            BackupFile.restart(context)
                        } else {
                            snackbar.showSnackbar((error as? IllegalArgumentException)?.message ?: "Couldn't restore the backup")
                        }
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } },
        )
    }

    if (showGoalDialog) {
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Daily goal") },
            text = {
                Column {
                    Text(
                        "A lesson earns 10 XP (15 if perfect); a review, 1 XP for each word you know.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    for (goal in GOALS) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { settings.setDailyGoal(goal); showGoalDialog = false }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = goal == dailyGoal, onClick = { settings.setDailyGoal(goal); showGoalDialog = false })
                            Text(goalName(goal), modifier = Modifier.weight(1f))
                            Text("$goal XP", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showGoalDialog = false }) { Text("Close") } },
        )
    }

    if (showTimeDialog) {
        val state = rememberTimePickerState(
            initialHour = reminderTime.hour,
            initialMinute = reminderTime.minute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context),
        )
        AlertDialog(
            onDismissRequest = { showTimeDialog = false },
            title = { Text("Reminder time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    settings.setReminderTime(LocalTime.of(state.hour, state.minute))
                    Reminder.sync(context, settings)
                    showTimeDialog = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimeDialog = false }) { Text("Cancel") } },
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

private val GOALS = listOf(10, 20, 30, 50)

private fun goalName(xp: Int) = when {
    xp <= 10 -> "Casual"
    xp <= 20 -> "Regular"
    xp <= 30 -> "Serious"
    else -> "Intense"
}
