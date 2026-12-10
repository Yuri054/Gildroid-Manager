package com.floe.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.data.ThemeStore
import com.floe.app.ui.theme.ThemeSpec

/** The themes to choose from, each with a little preview of its colours. */
@Composable
fun ThemePicker(store: ThemeStore, onDismiss: () -> Unit) {
    val current by store.current.collectAsState()
    val imported by store.imported.collectAsState()
    val themes = store.builtIn + imported
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Theme") },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(themes, key = { it.id }) { t ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { store.select(t.id) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = t.id == current.id, onClick = { store.select(t.id) })
                        Swatch(t)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.titleSmall)
                            val about = t.description.ifEmpty { if (t.author.isNotEmpty()) "By ${t.author}" else "" }
                            if (about.isNotEmpty()) {
                                Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (!store.isBuiltIn(t.id)) {
                            IconButton(onClick = { store.delete(t.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove ${t.name}") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** The theme's background with a card and its accent on it. */
@Composable
private fun Swatch(t: ThemeSpec) {
    val look = t.look(dark = t.dark != null)
    fun c(role: String, fallback: Color) = look[role]?.let { Color(it) } ?: fallback
    val background = c("background", MaterialTheme.colorScheme.background)
    val card = c("surfaceContainerHigh", MaterialTheme.colorScheme.surfaceContainerHigh)
    val accent = c("primary", MaterialTheme.colorScheme.primary)
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(7.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().size(width = 30.dp, height = 10.dp).clip(RoundedCornerShape(4.dp)).background(card))
            Box(Modifier.size(12.dp).clip(CircleShape).background(accent))
        }
    }
}
