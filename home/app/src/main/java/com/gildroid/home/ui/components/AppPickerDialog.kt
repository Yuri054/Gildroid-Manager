package com.gildroid.home.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings

/** Words in a weather app's name or package, in a few languages. */
private val WEATHER_WORDS = listOf("weather", "forecast", "meteo", "wetter", "clima", "tiempo", "tempo", "radar", "accu")

/** True if [app] looks like a weather app, to suggest it first. */
fun looksLikeWeather(app: LaunchableApp): Boolean {
    val name = app.searchKey
    val pkg = app.packageName.lowercase()
    return WEATHER_WORDS.any { it in name || it in pkg }
}

/** An option in [AppPickerDialog] that isn't an app, like "Web search". */
class PickerOption(val value: String, val label: String, val detail: String?, val icon: androidx.compose.ui.graphics.vector.ImageVector)

/**
 * Chooses an app for a button on the home screen: [options] first (like "Web
 * search"), then [suggested] apps under [suggestedTitle], then every app, searchable.
 */
@Composable
fun AppPickerDialog(
    title: String,
    explanation: String,
    apps: List<LaunchableApp>,
    selected: String?,
    suggestedTitle: String,
    suggested: (List<LaunchableApp>) -> List<LaunchableApp>,
    options: List<PickerOption>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val own = remember(apps) { apps.filter { !it.isWork }.distinctBy { it.key }.sortedBy { it.searchKey } }
    val suggestedApps = remember(own, suggested) { suggested(own) }
    val q = LaunchableApp.fold(query.trim())
    val shown = remember(own, q) { if (q.isEmpty()) own else own.filter { q in it.searchKey } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    query, { query = it },
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    if (q.isEmpty()) {
                        items(options, key = { "o" + it.value }) { o ->
                            Choice(o.label, o.detail, selected = selected == o.value, onClick = { onSelect(o.value) }) {
                                Icon(o.icon, contentDescription = null, modifier = Modifier.size(28.dp))
                            }
                        }
                        if (suggestedApps.isNotEmpty()) {
                            item("suggested") { Heading(suggestedTitle) }
                            items(suggestedApps, key = { "s" + it.key }) { app -> AppChoice(app, selected, onSelect) }
                            item("all") { Heading("All apps") }
                        }
                    }
                    items(shown, key = { "a" + it.key }) { app -> AppChoice(app, selected, onSelect) }
                    if (shown.isEmpty()) {
                        item("none") { Text("No apps match.", Modifier.padding(vertical = 12.dp)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Chooses what tapping the weather opens: any app (weather apps suggested first),
 * or a web search for the forecast.
 */
@Composable
fun WeatherAppDialog(apps: List<LaunchableApp>, selected: String?, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AppPickerDialog(
        title = "Weather app",
        explanation = "Tapping the weather opens this. Long-press the weather to change it.",
        apps = apps,
        selected = selected,
        suggestedTitle = "Weather apps",
        suggested = { own -> own.filter(::looksLikeWeather) },
        options = listOf(PickerOption(Settings.WEATHER_WEB, "Web search", "Search the web for the forecast", Icons.Outlined.Language)),
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun AppChoice(app: LaunchableApp, selected: String?, onSelect: (String) -> Unit) {
    Choice(app.label, null, selected = selected == app.key, onClick = { onSelect(app.key) }) {
        AppIconImage(app, 28.dp, Modifier.size(28.dp))
    }
}

@Composable
private fun Choice(label: String, detail: String?, selected: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.size(12.dp))
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { icon() }
        Column(Modifier.padding(start = 12.dp)) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** How the weather app setting reads in settings. */
fun weatherAppSummary(choice: String?, apps: List<LaunchableApp>): String = when (choice) {
    null -> "Not chosen yet: you'll be asked the first time you tap the weather"
    Settings.WEATHER_WEB -> "Web search"
    else -> apps.firstOrNull { it.key == choice }?.label ?: "The chosen app is gone: you'll be asked again"
}
