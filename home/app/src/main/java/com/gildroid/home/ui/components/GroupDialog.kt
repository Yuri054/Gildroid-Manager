package com.gildroid.home.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.gildroid.home.data.Favourite
import com.gildroid.home.data.Favourites
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings

/** A group of favourites, opened: its apps, and its name to change. */
@Composable
fun GroupDialog(
    group: Favourite.Group,
    apps: List<LaunchableApp>,
    settings: Settings,
    inDrawer: Boolean,
    labelStyle: androidx.compose.ui.text.TextStyle,
    /** Changes the list the group is in: the drawer's favourites or the home screen's. */
    onChange: ((List<Favourite>) -> List<Favourite>) -> Unit,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(group.id) { mutableStateOf(group.name) }
    fun save() {
        val n = name.trim().ifEmpty { Favourites.DEFAULT_GROUP_NAME }
        if (n != group.name) onChange { Favourites.rename(it, group.id, n) }
    }
    AlertDialog(
        onDismissRequest = { save(); onDismiss() },
        confirmButton = { TextButton(onClick = { save(); onDismiss() }) { Text("Done") } },
        title = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.replace('\n', ' ').replace('\t', ' ') },
                singleLine = true,
                label = { Text("Group name") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                apps.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { app ->
                            AppTile(
                                app,
                                iconSize = 48.dp,
                                labelStyle = labelStyle,
                                onOpen = onOpen,
                                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                                menu = { bounds, dismiss ->
                                    AppMenu(
                                        app, bounds, settings, inDrawer = inDrawer, onDismiss = dismiss,
                                        onTakeOutOfGroup = { onChange { Favourites.takeOut(it, group.id, app.key) } },
                                    )
                                },
                            )
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text(
                    "Hold an app for its options.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
    )
}

