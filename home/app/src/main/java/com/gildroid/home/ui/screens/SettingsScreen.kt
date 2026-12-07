@file:OptIn(ExperimentalMaterial3Api::class)

package com.gildroid.home.ui.screens

import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gildroid.home.BuildConfig
import com.gildroid.home.CrashLog
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings
import com.gildroid.home.data.ThemeMode
import com.gildroid.home.ui.components.AppIconImage
import com.gildroid.home.ui.theme.TitleFont

@Composable
fun SettingsScreen(
    settings: Settings,
    allApps: List<LaunchableApp>,
    wordNerdInstalled: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val showWord by settings.showWord.collectAsStateWithLifecycle()
    val showFamily by settings.showFamily.collectAsStateWithLifecycle()
    val dockLabels by settings.dockLabels.collectAsStateWithLifecycle()
    val columns by settings.columns.collectAsStateWithLifecycle()
    val searchKeyboard by settings.searchKeyboard.collectAsStateWithLifecycle()
    val hidden by settings.hidden.collectAsStateWithLifecycle()
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var isDefault by remember { mutableStateOf(isDefaultHome(context)) }
    var crash by remember { mutableStateOf(CrashLog.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isDefault = isDefaultHome(context) }

    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = isDefaultHome(context)
    }
    fun makeDefault() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                runCatching { roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }.onSuccess { return }
            }
        }
        runCatching { context.startActivity(Intent(AndroidSettings.ACTION_HOME_SETTINGS)) }
            .onFailure { runCatching { context.startActivity(Intent(AndroidSettings.ACTION_SETTINGS)) } }
    }

    val hiddenApps = remember(allApps, hidden) { allApps.filter { it.key in hidden } }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Home settings") },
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
            if (!isDefault) {
                Card(
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            "Make Gildroid Home your home screen",
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = TitleFont,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "So the home button brings you here, and app shortcuts appear when you long-press an app.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                        )
                        Button(onClick = ::makeDefault) { Text("Set as default") }
                    }
                }
            }

            SectionHeader("Home screen")
            ListItem(
                modifier = Modifier.clickable { settings.setShowWord(!showWord) },
                leadingContent = { Icon(Icons.Outlined.AutoStories, contentDescription = null) },
                headlineContent = { Text("Word of the day") },
                supportingContent = {
                    Text(if (wordNerdInstalled) "From Word Nerd" else "Install Word Nerd with Gildroid Manager to see it")
                },
                trailingContent = { Switch(checked = showWord, onCheckedChange = settings::setShowWord) },
            )
            ListItem(
                modifier = Modifier.clickable { settings.setShowFamily(!showFamily) },
                leadingContent = { Icon(Icons.Outlined.Widgets, contentDescription = null) },
                headlineContent = { Text("Gildroid apps") },
                supportingContent = { Text("Your Gildroid apps together on the home screen") },
                trailingContent = { Switch(checked = showFamily, onCheckedChange = settings::setShowFamily) },
            )
            ListItem(
                modifier = Modifier.clickable { settings.setDockLabels(!dockLabels) },
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null) },
                headlineContent = { Text("Names in the dock") },
                supportingContent = { Text("Long-press an app to add it to the dock or move it") },
                trailingContent = { Switch(checked = dockLabels, onCheckedChange = settings::setDockLabels) },
            )
            ListItem(
                modifier = Modifier.clickable {
                    runCatching {
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Choose a wallpaper"))
                    }
                },
                leadingContent = { Icon(Icons.Outlined.Wallpaper, contentDescription = null) },
                headlineContent = { Text("Wallpaper") },
                supportingContent = { Text("With dynamic colour, Gildroid Home takes its colours from it") },
            )

            SectionHeader("App drawer")
            ListItem(
                leadingContent = { Icon(Icons.Outlined.GridView, contentDescription = null) },
                headlineContent = { Text("Columns") },
                supportingContent = {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        val options = (Settings.MIN_COLUMNS..Settings.MAX_COLUMNS).toList()
                        options.forEachIndexed { i, n ->
                            SegmentedButton(
                                selected = n == columns,
                                onClick = { settings.setColumns(n) },
                                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                            ) { Text("$n") }
                        }
                    }
                },
            )
            ListItem(
                modifier = Modifier.clickable { settings.setSearchKeyboard(!searchKeyboard) },
                leadingContent = { Icon(Icons.Outlined.Keyboard, contentDescription = null) },
                headlineContent = { Text("Open the keyboard") },
                supportingContent = { Text("Every time the app drawer opens, ready to search") },
                trailingContent = { Switch(checked = searchKeyboard, onCheckedChange = settings::setSearchKeyboard) },
            )

            if (hiddenApps.isNotEmpty()) {
                SectionHeader("Hidden apps")
                for (app in hiddenApps) {
                    ListItem(
                        leadingContent = { AppIconImage(app, 40.dp) },
                        headlineContent = { Text(app.label) },
                        trailingContent = { TextButton(onClick = { settings.setHidden(app.key, false) }) { Text("Show") } },
                    )
                }
            }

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
            if (isDefault) {
                ListItem(
                    modifier = Modifier.clickable(onClick = ::makeDefault),
                    leadingContent = { Icon(Icons.Outlined.Home, contentDescription = null) },
                    headlineContent = { Text("Default home app") },
                    supportingContent = { Text("Gildroid Home is your home screen") },
                )
            }
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                headlineContent = { Text("Gildroid Home") },
                supportingContent = {
                    Text(
                        "Version ${BuildConfig.VERSION_NAME} · build ${BuildConfig.COMMIT}\n" +
                            "The home screen for the Gildroid apps.",
                    )
                },
            )
            val report = crash
            if (report != null) {
                ListItem(
                    modifier = Modifier.clickable {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard.setPrimaryClip(ClipData.newPlainText("Gildroid Home crash report", report))
                        Toast.makeText(context, "Crash report copied", Toast.LENGTH_SHORT).show()
                        CrashLog.clear(context)
                        crash = null
                    },
                    leadingContent = { Icon(Icons.Outlined.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    headlineContent = { Text("Gildroid Home closed unexpectedly") },
                    supportingContent = { Text("Tap to copy the report for a bug report") },
                )
            }
        }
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

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

fun isDefaultHome(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val resolved = runCatching {
        context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }.getOrNull()
    return resolved == context.packageName
}
