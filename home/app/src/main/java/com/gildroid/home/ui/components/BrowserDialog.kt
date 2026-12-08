package com.gildroid.home.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings

/**
 * Chooses what the browser button under the Gildroid apps opens: the phone's
 * default browser, one of the installed browsers, or nothing (no button).
 */
@Composable
fun BrowserDialog(apps: List<LaunchableApp>, selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val repo = LocalApps.current
    val browsers by produceState<List<LaunchableApp>?>(null, apps) { value = repo.browsers(apps) }
    val default by produceState<LaunchableApp?>(null, apps) { value = repo.defaultBrowser(apps) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Browser") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Option(
                    "Default browser",
                    default?.label,
                    selected = selected == Settings.BROWSER_DEFAULT,
                    onClick = { onSelect(Settings.BROWSER_DEFAULT) },
                )
                for (b in browsers.orEmpty()) {
                    Option(b.label, null, app = b, selected = selected == b.packageName, onClick = { onSelect(b.packageName) })
                }
                Option(
                    "None",
                    "No browser button",
                    selected = selected == Settings.BROWSER_OFF,
                    onClick = { onSelect(Settings.BROWSER_OFF) },
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Option(label: String, detail: String?, selected: Boolean, onClick: () -> Unit, app: LaunchableApp? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        if (app != null) {
            AppIconImage(app, 28.dp, Modifier.padding(start = 16.dp).size(28.dp))
        } else {
            androidx.compose.foundation.layout.Spacer(Modifier.width(16.dp + 28.dp))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(label)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** How the browser button's setting reads in settings. */
fun browserSummary(choice: String, apps: List<LaunchableApp>): String = when (choice) {
    Settings.BROWSER_OFF -> "None"
    Settings.BROWSER_DEFAULT -> "Default browser"
    else -> apps.firstOrNull { it.packageName == choice && !it.isWork }?.label ?: "Default browser (the chosen one is gone)"
}
