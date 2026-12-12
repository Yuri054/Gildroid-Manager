@file:OptIn(ExperimentalMaterial3Api::class)

package com.scribidib.app.ui.screens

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
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Upload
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
import com.scribidib.app.BuildConfig
import com.scribidib.app.Lock
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Reminder
import com.scribidib.app.data.Settings
import com.scribidib.app.data.ThemeMode
import com.scribidib.app.data.WordNerd
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import com.scribidib.app.ui.components.SectionHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun SettingsScreen(settings: Settings, journal: Journal, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val reminder by settings.reminder.collectAsStateWithLifecycle()
    val reminderTime by settings.reminderTime.collectAsStateWithLifecycle()
    val appLock by settings.appLock.collectAsStateWithLifecycle()
    val showPrompts by settings.showPrompts.collectAsStateWithLifecycle()
    val suggestWords by settings.suggestWords.collectAsStateWithLifecycle()
    var wordNerd by remember { mutableStateOf<WordNerd.Result?>(null) }
    var resumes by remember { mutableIntStateOf(0) }
    LaunchedEffect(resumes) { wordNerd = WordNerd.load(context) }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showTimeDialog by rememberSaveable { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(Reminder.canNotify(context)) }
    var lockAvailable by remember { mutableStateOf(Lock.isAvailable(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canNotify = Reminder.canNotify(context)
        lockAvailable = Lock.isAvailable(context)
        resumes++
    }

    fun say(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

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

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { journal.export(it) }
                }
            }
            say(
                result.fold(
                    onSuccess = { "Exported " + counted(it) },
                    onFailure = { "Couldn't export: ${it.message ?: "unknown error"}" },
                ),
            )
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { journal.import(it) }
                }
            }
            say(
                result.fold(
                    onSuccess = { if (it.entries + it.notes == 0) "Nothing new to import" else "Imported " + counted(it) },
                    onFailure = { if (it is IllegalArgumentException) it.message ?: "" else "Couldn't read that file" },
                ),
            )
        }
    }

    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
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
            SectionHeader("Writing")
            ListItem(
                modifier = Modifier.clickable { settings.setShowPrompts(!showPrompts) },
                leadingContent = { Icon(Icons.Outlined.Lightbulb, contentDescription = null) },
                headlineContent = { Text("Daily prompt") },
                supportingContent = { Text("Start each new day with a question to write about") },
                trailingContent = { Switch(checked = showPrompts, onCheckedChange = settings::setShowPrompts) },
            )

            ListItem(
                modifier = Modifier.clickable { settings.setSuggestWords(!suggestWords) },
                leadingContent = { Icon(Icons.Outlined.Spellcheck, contentDescription = null) },
                headlineContent = { Text("Word to use") },
                supportingContent = {
                    Text(
                        when (val r = wordNerd) {
                            WordNerd.Result.NotInstalled -> "Needs Word Nerd, which you can get from Gildroid Manager"
                            WordNerd.Result.NeedsUpdate -> "Update Word Nerd to version 1.9 or later to use this"
                            is WordNerd.Result.Words -> {
                                val saved = r.words.count { it.saved }
                                "A word to try in each entry: Word Nerd's word of the day" +
                                    when (saved) {
                                        0 -> ". Save words in Word Nerd to see them here too"
                                        1 -> " or your 1 saved word"
                                        else -> " or one of your $saved saved words"
                                    }
                            }
                            null -> "A word from Word Nerd to try in each entry"
                        },
                    )
                },
                trailingContent = { Switch(checked = suggestWords, onCheckedChange = settings::setSuggestWords) },
            )

            SectionHeader("Reminder")
            ListItem(
                modifier = Modifier.clickable { setReminder(!reminder) },
                leadingContent = { Icon(Icons.Outlined.Notifications, contentDescription = null) },
                headlineContent = { Text("Remind me to write") },
                supportingContent = { Text("Once a day, with the day's prompt, unless you've already written. Missing a day or two in a week won't end your streak") },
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

            SectionHeader("Privacy")
            ListItem(
                modifier = Modifier.clickable(enabled = lockAvailable || appLock) { settings.setAppLock(!appLock) },
                leadingContent = { Icon(Icons.Outlined.Fingerprint, contentDescription = null) },
                headlineContent = { Text("Lock Scribidib") },
                supportingContent = {
                    Text(
                        if (lockAvailable) {
                            "Ask for your fingerprint, face or screen lock when opening the app"
                        } else {
                            "Set up a screen lock on your phone first"
                        },
                    )
                },
                trailingContent = {
                    Switch(checked = appLock, onCheckedChange = settings::setAppLock, enabled = lockAvailable || appLock)
                },
            )

            SectionHeader("Backup")
            ListItem(
                modifier = Modifier.clickable { exporter.launch("scribidib-${LocalDate.now()}.zip") },
                leadingContent = { Icon(Icons.Outlined.Upload, contentDescription = null) },
                headlineContent = { Text("Export journal") },
                supportingContent = { Text("Save every entry and photo to a file you choose") },
            )
            ListItem(
                modifier = Modifier.clickable { importer.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/json", "application/octet-stream", "text/plain")) },
                leadingContent = { Icon(Icons.Outlined.Download, contentDescription = null) },
                headlineContent = { Text("Import journal") },
                supportingContent = { Text("Add entries and notes from an export. Where one is in both, the newer one is kept") },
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
                headlineContent = { Text("Scribidib") },
                supportingContent = { Text("Version ${BuildConfig.VERSION_NAME} · build ${BuildConfig.COMMIT}\nYour journal stays on this phone.") },
            )
        }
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

/** "3 entries and 1 note", leaving out notes when there are none. */
private fun counted(c: com.scribidib.app.data.Journal.Counts): String {
    val entries = if (c.entries == 1) "1 entry" else "${c.entries} entries"
    return when (c.notes) {
        0 -> entries
        1 -> "$entries and 1 note"
        else -> "$entries and ${c.notes} notes"
    }
}
