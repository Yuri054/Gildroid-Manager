package com.mule.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mule.app.audio.Notes
import com.mule.app.audio.Tone
import com.mule.app.audio.Tuning

/**
 * Make or change a tuning of your own: a name, and each string's note, from the lowest
 * string up. Tap a note to hear it. [onDelete] is only offered for a saved tuning.
 */
@Composable
fun TuningEditor(
    initial: Tuning,
    isNew: Boolean,
    a4: Double,
    onSave: (Tuning) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(if (isNew) "" else initial.label) }
    val strings = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        initial.strings.ifEmpty { Tuning.STANDARD.strings }.toMutableStateList()
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    fun move(i: Int, by: Int) {
        strings[i] = (strings[i] + by).coerceIn(Tuning.LOWEST, Tuning.HIGHEST)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New tuning" else "Edit tuning") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Open C") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Strings, from the lowest. Tap a note to hear it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                strings.forEachIndexed { i, midi ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Guitarists number strings from the highest (1st) down.
                        Text(
                            "${strings.size - i}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(20.dp),
                        )
                        IconButton(onClick = { move(i, -1) }, enabled = midi > Tuning.LOWEST) {
                            Icon(Icons.Outlined.Remove, contentDescription = "Down a semitone")
                        }
                        TextButton(
                            onClick = { Tone.play(Notes.frequency(midi, a4)) },
                            modifier = Modifier.widthIn(min = 64.dp),
                        ) {
                            Text(Notes.label(midi), style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(onClick = { move(i, 1) }, enabled = midi < Tuning.HIGHEST) {
                            Icon(Icons.Outlined.Add, contentDescription = "Up a semitone")
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { strings.removeAt(i) }, enabled = strings.size > 1) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove string")
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val canAdd = strings.size < Tuning.MAX_STRINGS
                    OutlinedButton(
                        onClick = { strings.add(0, (strings.first() - 5).coerceAtLeast(Tuning.LOWEST)) },
                        enabled = canAdd,
                        modifier = Modifier.weight(1f),
                    ) { Text("Add lower") }
                    OutlinedButton(
                        onClick = { strings.add((strings.last() + 5).coerceAtMost(Tuning.HIGHEST)) },
                        enabled = canAdd,
                        modifier = Modifier.weight(1f),
                    ) { Text("Add higher") }
                }
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Delete this tuning", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    Tone.stop()
                    val label = name.trim().ifEmpty { strings.joinToString(" ") { Notes.name(it) } }
                    onSave(if (isNew) Tuning.custom(label, strings.toList()) else initial.copy(label = label, strings = strings.toList()))
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = {
                Tone.stop()
                onDismiss()
            }) { Text("Cancel") }
        },
    )

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${initial.label}\"?") },
            text = { Text("Riffs marked with this tuning keep its name.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

