@file:OptIn(ExperimentalMaterial3Api::class)

package com.gildroid.home.ui.screens

import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.selection.toggleable
import com.gildroid.home.data.Gildroid
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.TouchApp
import com.gildroid.home.ui.components.WeatherAppDialog
import com.gildroid.home.ui.components.sizeLabel
import com.gildroid.home.ui.components.weatherAppSummary
import android.Manifest
import android.net.Uri
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import com.gildroid.home.R
import com.gildroid.home.data.FavouriteStyle
import com.gildroid.home.data.Place
import com.gildroid.home.data.TempUnit
import com.gildroid.home.data.Weather
import com.gildroid.home.data.WeatherSource
import kotlinx.coroutines.launch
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
    weather: Weather,
    onBack: () -> Unit,
    onAdjustSize: () -> Unit,
    /** Choosing an app to add to the shortcut bar. */
    onAddToBar: () -> Unit,
) {
    val context = LocalContext.current
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val showWord by settings.showWord.collectAsStateWithLifecycle()
    val showFamily by settings.showFamily.collectAsStateWithLifecycle()
    val showFavourites by settings.showFavourites.collectAsStateWithLifecycle()
    val favouriteStyle by settings.favouriteStyle.collectAsStateWithLifecycle()
    val simpleIcons by settings.simpleIcons.collectAsStateWithLifecycle()
    val showAlarm by settings.showAlarm.collectAsStateWithLifecycle()
    val showProgress by settings.showProgress.collectAsStateWithLifecycle()
    val weatherApp by settings.weatherApp.collectAsStateWithLifecycle()
    var showWeatherAppDialog by rememberSaveable { mutableStateOf(false) }
    val uiScale by settings.uiScale.collectAsStateWithLifecycle()
    val weatherSource by settings.weather.collectAsStateWithLifecycle()
    val tempUnit by settings.tempUnit.collectAsStateWithLifecycle()
    val place by settings.place.collectAsStateWithLifecycle()
    var showWeatherDialog by rememberSaveable { mutableStateOf(false) }
    var showPlaceDialog by rememberSaveable { mutableStateOf(false) }
    var hasLocation by remember { mutableStateOf(weather.hasPermission()) }
    val locationRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasLocation = weather.hasPermission()
        if (!it) {
            // Asked before and refused for good: the app's settings are the only way.
            runCatching {
                context.startActivity(
                    Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            }
        }
    }
    val columns by settings.columns.collectAsStateWithLifecycle()
    val searchKeyboard by settings.searchKeyboard.collectAsStateWithLifecycle()
    val hidden by settings.hidden.collectAsStateWithLifecycle()
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showFamilyDialog by rememberSaveable { mutableStateOf(false) }
    var showProgressDialog by rememberSaveable { mutableStateOf(false) }
    var isDefault by remember { mutableStateOf(isDefaultHome(context)) }
    var crash by remember { mutableStateOf(CrashLog.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isDefault = isDefaultHome(context)
        hasLocation = weather.hasPermission()
    }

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
            Text(
                "Long-press any app to add it to your home screen, or to move or remove it there.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
            ListItem(
                modifier = Modifier.clickable { settings.setShowAlarm(!showAlarm) },
                leadingContent = { Icon(Icons.Outlined.Alarm, contentDescription = null) },
                headlineContent = { Text("Next alarm") },
                supportingContent = { Text("Under the date, only while an alarm is set") },
                trailingContent = { Switch(checked = showAlarm, onCheckedChange = settings::setShowAlarm) },
            )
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
                modifier = Modifier.clickable { settings.setShowFavourites(!showFavourites) },
                leadingContent = { Icon(Icons.Outlined.StarOutline, contentDescription = null) },
                headlineContent = { Text("Favourite apps") },
                supportingContent = { Text("Your chosen apps in the middle of the home screen") },
                trailingContent = { Switch(checked = showFavourites, onCheckedChange = settings::setShowFavourites) },
            )
            if (showFavourites) {
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, contentDescription = null) },
                    headlineContent = { Text("Favourites look") },
                    supportingContent = {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            FavouriteStyle.entries.forEachIndexed { i, style ->
                                SegmentedButton(
                                    selected = style == favouriteStyle,
                                    onClick = { settings.setFavouriteStyle(style) },
                                    shape = SegmentedButtonDefaults.itemShape(i, FavouriteStyle.entries.size),
                                ) { Text(style.label) }
                            }
                        }
                    },
                )
            }
            ListItem(
                modifier = Modifier.clickable { settings.setShowFamily(!showFamily) },
                leadingContent = { Icon(Icons.Outlined.Widgets, contentDescription = null) },
                headlineContent = { Text("Gildroid apps") },
                supportingContent = { Text("A row of your Gildroid apps along the bottom") },
                trailingContent = { Switch(checked = showFamily, onCheckedChange = settings::setShowFamily) },
            )
            if (showFamily) {
                ListItem(
                    modifier = Modifier.clickable { settings.setSimpleIcons(!simpleIcons) },
                    leadingContent = { Icon(painterResource(R.drawable.glyph_word_nerd), contentDescription = null) },
                    headlineContent = { Text("Simple icons") },
                    supportingContent = { Text("Flat white icons for the Gildroid apps") },
                    trailingContent = { Switch(checked = simpleIcons, onCheckedChange = settings::setSimpleIcons) },
                )
                val installedFamily = remember(allApps) { Gildroid.installed(allApps, context.packageName) }
                val hiddenFamily by settings.hiddenFamily.collectAsStateWithLifecycle()
                val familySpot by settings.familySpot.collectAsStateWithLifecycle()
                val shownCount = installedFamily.count { it.packageName !in hiddenFamily }
                ListItem(
                    modifier = Modifier.clickable { showFamilyDialog = true },
                    leadingContent = { Icon(Icons.Outlined.Visibility, contentDescription = null) },
                    headlineContent = { Text("Choose apps") },
                    supportingContent = {
                        Text(
                            if (installedFamily.isEmpty()) "No Gildroid apps installed yet"
                            else "$shownCount of ${installedFamily.size} shown in the row",
                        )
                    },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.SwapVert, contentDescription = null) },
                    headlineContent = { Text("Row position") },
                    supportingContent = {
                        Text(
                            if (familySpot == null) "Above the shortcut bar. Hold an app in the row and tap Move the row to put it elsewhere"
                            else "Moved. Hold an app in the row and tap Move the row to move it again",
                        )
                    },
                    trailingContent = if (familySpot != null) {
                        { TextButton(onClick = { settings.setFamilySpot(null) }) { Text("Put back") } }
                    } else null,
                )
                if (showFamilyDialog) {
                    FamilyPicker("Apps in the row", installedFamily, hiddenFamily, settings::setFamilyShown) { showFamilyDialog = false }
                }
            }
            ListItem(
                modifier = Modifier.clickable { settings.setShowProgress(!showProgress) },
                leadingContent = { Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null) },
                headlineContent = { Text("Progress page") },
                supportingContent = { Text("Swipe left on the home screen for your Gildroid apps' daily streaks") },
                trailingContent = { Switch(checked = showProgress, onCheckedChange = settings::setShowProgress) },
            )
            if (showProgress) {
                val installedFamily = remember(allApps) { Gildroid.installed(allApps, context.packageName) }
                val hiddenProgress by settings.hiddenProgress.collectAsStateWithLifecycle()
                ListItem(
                    modifier = Modifier.clickable { showProgressDialog = true },
                    leadingContent = { Icon(Icons.Outlined.Visibility, contentDescription = null) },
                    headlineContent = { Text("Choose apps") },
                    supportingContent = {
                        Text(
                            if (installedFamily.isEmpty()) "No Gildroid apps installed yet"
                            else "${installedFamily.count { it.packageName !in hiddenProgress }} of ${installedFamily.size} shown on the progress page",
                        )
                    },
                )
                if (showProgressDialog) {
                    FamilyPicker("Apps on the progress page", installedFamily, hiddenProgress, settings::setProgressShown) { showProgressDialog = false }
                }
            }
            val barSpot by settings.barSpot.collectAsStateWithLifecycle()
            ListItem(
                modifier = Modifier.clickable(onClick = onAddToBar),
                leadingContent = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
                headlineContent = { Text("Shortcut bar") },
                supportingContent = {
                    Text("Tap to add an app, or bring back the phone, music or browser. Hold the bar on the home screen to drag it, or a button for its options")
                },
                trailingContent = if (barSpot != null) {
                    { TextButton(onClick = { settings.setBarSpot(null) }) { Text("Put back") } }
                } else null,
            )

            SectionHeader("Weather")
            ListItem(
                modifier = Modifier.clickable { showWeatherDialog = true },
                leadingContent = { Icon(Icons.Outlined.WbSunny, contentDescription = null) },
                headlineContent = { Text("Weather") },
                supportingContent = { Text(weatherSource.label) },
            )
            if (weatherSource == WeatherSource.LOCATION && !hasLocation) {
                ListItem(
                    modifier = Modifier.clickable { locationRequest.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                    leadingContent = { Icon(Icons.Outlined.LocationOff, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    headlineContent = { Text("Allow approximate location") },
                    supportingContent = { Text("Needed for the weather where you are. Or choose a place instead") },
                )
            }
            if (weatherSource == WeatherSource.CITY) {
                ListItem(
                    modifier = Modifier.clickable { showPlaceDialog = true },
                    leadingContent = { Icon(Icons.Outlined.Place, contentDescription = null) },
                    headlineContent = { Text("Place") },
                    supportingContent = { Text(place?.name ?: "Choose a place") },
                )
            }
            if (weatherSource != WeatherSource.OFF) {
                ListItem(
                    modifier = Modifier.clickable { showWeatherAppDialog = true },
                    leadingContent = { Icon(Icons.Outlined.TouchApp, contentDescription = null) },
                    headlineContent = { Text("Weather app") },
                    supportingContent = { Text(weatherAppSummary(weatherApp, allApps)) },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Thermostat, contentDescription = null) },
                    headlineContent = { Text("Temperature") },
                    supportingContent = {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            TempUnit.entries.forEachIndexed { i, unit ->
                                SegmentedButton(
                                    selected = unit == tempUnit,
                                    onClick = { settings.setTempUnit(unit) },
                                    shape = SegmentedButtonDefaults.itemShape(i, TempUnit.entries.size),
                                ) {
                                    Text(
                                        when (unit) {
                                            TempUnit.AUTO -> "Auto"
                                            TempUnit.CELSIUS -> "°C"
                                            TempUnit.FAHRENHEIT -> "°F"
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
                Text(
                    "From Open-Meteo. Only a rough position (about a kilometre) is sent, never your exact location.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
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
                modifier = Modifier.clickable(onClick = onAdjustSize),
                leadingContent = { Icon(Icons.Outlined.FormatSize, contentDescription = null) },
                headlineContent = { Text("Size") },
                supportingContent = { Text("${sizeLabel(uiScale)} · how big the home screen and app drawer are") },
            )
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

    if (showWeatherAppDialog) {
        WeatherAppDialog(
            allApps, weatherApp,
            onSelect = { settings.setWeatherApp(it); showWeatherAppDialog = false },
            onDismiss = { showWeatherAppDialog = false },
        )
    }

    if (showWeatherDialog) {
        AlertDialog(
            onDismissRequest = { showWeatherDialog = false },
            title = { Text("Weather") },
            text = {
                Column {
                    WeatherSource.entries.forEach { source ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = source == weatherSource,
                                    role = Role.RadioButton,
                                    onClick = {
                                        settings.setWeather(source)
                                        showWeatherDialog = false
                                        if (source == WeatherSource.LOCATION && !weather.hasPermission()) {
                                            locationRequest.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        }
                                        if (source == WeatherSource.CITY && place == null) showPlaceDialog = true
                                    },
                                )
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = source == weatherSource, onClick = null)
                            Text(source.label, modifier = Modifier.padding(start = 16.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showWeatherDialog = false }) { Text("Cancel") } },
        )
    }

    if (showPlaceDialog) {
        PlaceDialog(weather, onChosen = { settings.setPlace(it); showPlaceDialog = false }, onDismiss = { showPlaceDialog = false })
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

/** Finds a place by name, for the weather. */
@Composable
private fun PlaceDialog(weather: Weather, onChosen: (Place) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun search() {
        if (query.isBlank()) return
        searching = true
        failed = false
        scope.launch {
            val found = runCatching { weather.search(query) }
            results = found.getOrNull()
            failed = found.isFailure
            searching = false
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a place") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Town or city") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    trailingIcon = {
                        IconButton(onClick = ::search) { Icon(Icons.Outlined.Search, contentDescription = "Search") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    searching -> Text("Searching…", modifier = Modifier.padding(top = 12.dp))
                    failed -> Text("Couldn't search. Check your connection.", modifier = Modifier.padding(top = 12.dp))
                    results?.isEmpty() == true -> Text("No places found.", modifier = Modifier.padding(top = 12.dp))
                }
                for (p in results.orEmpty()) {
                    Text(
                        p.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChosen(p) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A checklist of the installed Gildroid apps: ticked ones show, unticked ones are in [hidden]. */
@Composable
private fun FamilyPicker(
    title: String,
    installed: List<LaunchableApp>,
    hidden: Set<String>,
    onShown: (String, Boolean) -> Unit,
    onDone: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (installed.isEmpty()) Text("Install a Gildroid app and it will show up here.")
                installed.forEach { app ->
                    val shown = app.packageName !in hidden
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = shown, role = Role.Checkbox, onValueChange = { onShown(app.packageName, it) })
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = shown, onCheckedChange = null)
                        Text(app.label, modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Done") } },
    )
}
