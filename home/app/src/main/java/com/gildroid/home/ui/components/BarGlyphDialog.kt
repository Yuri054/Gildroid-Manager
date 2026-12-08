package com.gildroid.home.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gildroid.home.data.BarGlyphs

/**
 * Chooses the flat icon an app shows on the shortcut bar. [current] (the guess, for a
 * new app) starts selected; Done saves the choice.
 */
@Composable
fun BarGlyphDialog(appLabel: String, current: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Icon for $appLabel") },
        text = {
            LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.heightIn(max = 380.dp)) {
                items(BarGlyphs.all, key = { it.name }) { g ->
                    val picked = g.name == chosen
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        Modifier
                            .padding(4.dp)
                            .aspectRatio(1f)
                            .clip(shape)
                            .then(
                                if (picked) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(2.dp, MaterialTheme.colorScheme.primary, shape)
                                else Modifier,
                            )
                            .selectable(selected = picked, role = Role.RadioButton, onClick = { chosen = g.name })
                            .semantics { contentDescription = g.label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(g.drawable), contentDescription = null,
                            tint = if (picked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSelect(chosen) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
