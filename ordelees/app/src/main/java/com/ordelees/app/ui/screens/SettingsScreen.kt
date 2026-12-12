@file:OptIn(ExperimentalMaterial3Api::class)

package com.ordelees.app.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Height
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ordelees.app.BuildConfig
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.BackupFile
import com.ordelees.app.data.HeightUnit
import com.ordelees.app.data.Strava
import com.ordelees.app.data.StravaAccount
import com.ordelees.app.data.ThemeMode
import com.ordelees.app.data.WeightUnit
import com.ordelees.app.ui.components.SectionHeader
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

@Composable
fun SettingsScreen(app: OrdeleesApp, snackbar: SnackbarHostState, onMyFoods: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings = app.settings
    val scope = rememberCoroutineScope()
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val weightUnit by settings.weightUnit.collectAsStateWithLifecycle()
    val heightUnit by settings.heightUnit.collectAsStateWithLifecycle()
    val online by settings.online.collectAsStateWithLifecycle()
    val strava by settings.strava.collectAsStateWithLifecycle()
    val gemini by settings.gemini.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var syncing by rememberSaveable { mutableStateOf(false) }
    var restoreUri by rememberSaveable { mutableStateOf<String?>(null) }

    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val out = context.contentResolver.openOutputStream(uri) ?: error("Couldn't open the file")
                app.ordelees.writeBackup(out)
            }
            snackbar.showSnackbar(if (result.isSuccess) "Backup saved" else "Couldn't save the backup")
        }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreUri = uri.toString()
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader("Foods")
            ListItem(
                modifier = Modifier.clickable(onClick = onMyFoods),
                leadingContent = { Icon(Icons.Outlined.RestaurantMenu, null) },
                headlineContent = { Text("My foods") },
                supportingContent = { Text("Foods you made: change or delete them") },
            )
            ListItem(
                modifier = Modifier.clickable { settings.setOnline(!online) },
                leadingContent = { Icon(Icons.Outlined.CloudQueue, null) },
                headlineContent = { Text("Search products online") },
                supportingContent = { Text("Look up packaged foods and barcodes on Open Food Facts") },
                trailingContent = { Switch(online, settings::setOnline) },
            )

            ListItem(
                modifier = Modifier.clickable { dialog = "gemini" },
                leadingContent = { Icon(Icons.Outlined.AutoAwesome, null) },
                headlineContent = { Text("Describe meals with Gemini") },
                supportingContent = {
                    Text(if (gemini.configured) "API key added · ${gemini.model}" else "Add your Gemini API key to estimate meals from a photo or a description")
                },
            )

            SectionHeader("Strava")
            when {
                strava.connected -> {
                    ListItem(
                        leadingContent = { Icon(Icons.AutoMirrored.Outlined.DirectionsRun, null) },
                        headlineContent = { Text("Connected as ${strava.athlete}") },
                        supportingContent = {
                            Text(
                                "Activities from the last two weeks come into the diary as exercise" +
                                    if (strava.lastSync > 0) ". Last synced ${dayLabel(java.time.Instant.ofEpochMilli(strava.lastSync).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()).lowercase()}" else "",
                            )
                        },
                    )
                    ListItem(
                        modifier = Modifier.clickable(enabled = !syncing) {
                            syncing = true
                            scope.launch {
                                val r = runCatching { app.ordelees.syncStrava() }
                                syncing = false
                                snackbar.showSnackbar(
                                    r.fold(
                                        { n -> if (n == 0) "No new activities" else "$n ${if (n == 1) "activity" else "activities"} added" },
                                        { e -> "Couldn't reach Strava (${e.message})" },
                                    ),
                                )
                            }
                        },
                        leadingContent = { Icon(Icons.Outlined.Sync, null) },
                        headlineContent = { Text(if (syncing) "Syncing…" else "Sync now") },
                    )
                    ListItem(
                        modifier = Modifier.clickable { dialog = "disconnect" },
                        leadingContent = { Icon(Icons.Outlined.LinkOff, null) },
                        headlineContent = { Text("Disconnect") },
                    )
                }
                strava.configured -> {
                    ListItem(
                        modifier = Modifier.clickable { openStrava(context, strava) },
                        leadingContent = { Icon(Icons.AutoMirrored.Outlined.DirectionsRun, null) },
                        headlineContent = { Text("Connect to Strava") },
                        supportingContent = { Text("Sign in with Strava to bring your activities into the diary") },
                    )
                    ListItem(
                        modifier = Modifier.clickable { dialog = "strava" },
                        leadingContent = { Icon(Icons.Outlined.Info, null) },
                        headlineContent = { Text("API application") },
                        supportingContent = { Text("Client ID ${strava.clientId}") },
                    )
                }
                else -> ListItem(
                    modifier = Modifier.clickable { dialog = "strava" },
                    leadingContent = { Icon(Icons.AutoMirrored.Outlined.DirectionsRun, null) },
                    headlineContent = { Text("Set up Strava") },
                    supportingContent = { Text("Count your runs, rides and swims as exercise") },
                )
            }

            SectionHeader("Reminder")
            com.ordelees.app.reminder.StreakReminderSettings()

            SectionHeader("Units")
            ListItem(
                modifier = Modifier.clickable { dialog = "weight" },
                leadingContent = { Icon(Icons.Outlined.MonitorWeight, null) },
                headlineContent = { Text("Weight") },
                supportingContent = { Text(weightUnitName(weightUnit)) },
            )
            ListItem(
                modifier = Modifier.clickable { settings.setHeightUnit(if (heightUnit == HeightUnit.CM) HeightUnit.FT_IN else HeightUnit.CM) },
                leadingContent = { Icon(Icons.Outlined.Height, null) },
                headlineContent = { Text("Height") },
                supportingContent = { Text(if (heightUnit == HeightUnit.CM) "Centimetres" else "Feet and inches") },
            )

            SectionHeader("Appearance")
            ListItem(
                modifier = Modifier.clickable { dialog = "theme" },
                leadingContent = { Icon(Icons.Outlined.DarkMode, null) },
                headlineContent = { Text("Theme") },
                supportingContent = { Text(themeMode.label) },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    modifier = Modifier.clickable { settings.setDynamicColor(!dynamicColor) },
                    leadingContent = { Icon(Icons.Outlined.Palette, null) },
                    headlineContent = { Text("Dynamic colour") },
                    supportingContent = { Text("Use colours from your wallpaper") },
                    trailingContent = { Switch(dynamicColor, settings::setDynamicColor) },
                )
            }

            SectionHeader("Data")
            ListItem(
                modifier = Modifier.clickable { backupSaver.launch("ordelees-backup-${LocalDate.now()}.json") },
                leadingContent = { Icon(Icons.Outlined.Backup, null) },
                headlineContent = { Text("Back up") },
                supportingContent = { Text("Save your diary, foods, weights and goals to a file, to keep on Drive or move to a new phone") },
            )
            ListItem(
                modifier = Modifier.clickable { backupPicker.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                leadingContent = { Icon(Icons.Outlined.SettingsBackupRestore, null) },
                headlineContent = { Text("Restore") },
                supportingContent = { Text("Replace everything here with a backup") },
            )
            ListItem(
                modifier = Modifier.clickable {
                    scope.launch {
                        val csv = app.ordelees.exportCsv()
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val file = File(dir, "ordelees-${LocalDate.now()}.csv").apply { writeText(csv) }
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/csv")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(send, "Export diary"))
                    }
                },
                leadingContent = { Icon(Icons.Outlined.Download, null) },
                headlineContent = { Text("Export diary") },
                supportingContent = { Text("Everything you've logged and weighed, as a spreadsheet (CSV)") },
            )

            SectionHeader("About")
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Info, null) },
                headlineContent = { Text("Ordelees") },
                supportingContent = {
                    Text(
                        "Version ${BuildConfig.VERSION_NAME} · build ${BuildConfig.COMMIT}\n" +
                            "Named after Thomas Orde-Lees, storekeeper on Shackleton's Endurance expedition, " +
                            "who guarded every ration and was famously sparing with his own.\n" +
                            "Common foods from USDA FoodData Central (SR Legacy and FNDDS), in the public domain. " +
                            "Product data from Open Food Facts, under the Open Database License. " +
                            "Your diary stays on this phone.",
                    )
                },
            )
        }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "Everything in Ordelees now is replaced with what's in the backup. " +
                        "Your Gemini key and Strava sign-in stay as they are. Ordelees restarts when it's done.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri = null
                    scope.launch {
                        val result = runCatching {
                            val input = context.contentResolver.openInputStream(Uri.parse(uri)) ?: error("Couldn't open the file")
                            app.ordelees.restoreBackup(input)
                        }
                        result.exceptionOrNull()?.let { e ->
                            snackbar.showSnackbar((e as? IllegalArgumentException)?.message ?: "Couldn't restore the backup")
                        } ?: BackupFile.restart(context)
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } },
        )
    }

    when (dialog) {
        "theme" -> ChoiceDialog("Theme", ThemeMode.entries, themeMode, { it.label }, { settings.setThemeMode(it); dialog = null }) { dialog = null }
        "weight" -> ChoiceDialog("Weight unit", WeightUnit.entries, weightUnit, ::weightUnitName, { settings.setWeightUnit(it); dialog = null }) { dialog = null }
        "strava" -> StravaSetupDialog(strava, onDismiss = { dialog = null }) { id, secret ->
            dialog = null
            val account = StravaAccount(clientId = id.trim(), clientSecret = secret.trim())
            settings.setStrava(account)
            openStrava(context, account)
        }
        "gemini" -> GeminiSetupDialog(gemini, onDismiss = { dialog = null }) { g ->
            dialog = null
            settings.setGemini(g)
        }
        "disconnect" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Disconnect Strava?") },
            text = { Text("Activities already in the diary stay. New ones stop coming in.") },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    settings.setStrava(StravaAccount(clientId = strava.clientId, clientSecret = strava.clientSecret))
                }) { Text("Disconnect") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
    }
}

private fun weightUnitName(u: WeightUnit) = when (u) {
    WeightUnit.KG -> "Kilograms"
    WeightUnit.LB -> "Pounds"
    WeightUnit.ST -> "Stones"
}

private fun openStrava(context: android.content.Context, account: StravaAccount) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Strava.authorizeUri(account.clientId)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun <T> ChoiceDialog(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().selectable(o == selected, role = Role.RadioButton) { onSelect(o) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(o == selected, null)
                        Text(label(o), Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun StravaSetupDialog(account: StravaAccount, onDismiss: () -> Unit, onConnect: (String, String) -> Unit) {
    val context = LocalContext.current
    var id by rememberSaveable { mutableStateOf(account.clientId) }
    var secret by rememberSaveable { mutableStateOf(account.clientSecret) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set up Strava") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Strava lets apps like Ordelees connect through an API application of your own. It takes a minute:\n\n" +
                        "1. Open Strava's API settings and create an application. Any name and website will do.\n" +
                        "2. Set “Authorization Callback Domain” to localhost\n" +
                        "3. Copy the Client ID and Client Secret here.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.strava.com/settings/api")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text("Open Strava API settings") }
                OutlinedTextField(
                    id, { v -> id = v.filter(Char::isDigit) }, label = { Text("Client ID") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    secret, { secret = it.trim() }, label = { Text("Client Secret") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConnect(id, secret) }, enabled = id.isNotBlank() && secret.length >= 20) { Text("Connect") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
