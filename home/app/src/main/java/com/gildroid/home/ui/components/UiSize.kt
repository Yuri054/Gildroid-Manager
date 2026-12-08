package com.gildroid.home.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.gildroid.home.data.Settings
import kotlin.math.roundToInt

/** [base] scaled by [scale]: how the home screen and the drawer are drawn. */
fun scaledDensity(base: Density, scale: Float) = Density(base.density * scale, base.fontScale)

/** How the size setting reads: "100%". */
fun sizeLabel(scale: Float) = "${(scale * 100).roundToInt()}%"

private const val STEP = 0.05f

/**
 * The size setting, over the real home screen: the home screen behind it is drawn
 * at [scale] as the slider moves, and nothing changes until it's saved.
 */
@Composable
fun SizePanel(scale: Float, onChange: (Float) -> Unit, onSave: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val steps = ((Settings.MAX_SCALE - Settings.MIN_SCALE) / STEP).roundToInt() - 1
    Surface(
        modifier.navigationBarsPadding().padding(12.dp),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Size", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    if ((scale * 100).roundToInt() == 100) "100% · as your phone" else sizeLabel(scale),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("A", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = scale,
                    onValueChange = { onChange((it / STEP).roundToInt() * STEP) },
                    valueRange = Settings.MIN_SCALE..Settings.MAX_SCALE,
                    steps = steps,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .semantics { contentDescription = "Size, ${sizeLabel(scale)}" },
                )
                Text("A", style = MaterialTheme.typography.titleLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if ((scale * 100).roundToInt() != 100) TextButton(onClick = { onChange(1f) }) { Text("Reset") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onCancel) { Text("Cancel") }
                Button(onClick = onSave, modifier = Modifier.padding(start = 8.dp)) { Text("Save") }
            }
        }
    }
}

/**
 * Over the top of the home screen while the icons along the bottom are being
 * arranged: what to do, and Done.
 */
@Composable
fun ArrangePanel(pickedLabel: String?, canReset: Boolean, onReset: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier.statusBarsPadding().padding(12.dp),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Arrange icons", style = MaterialTheme.typography.titleMedium)
            Text(
                if (pickedLabel == null) "Tap an icon to pick it up, then tap where it should go."
                else "Now tap where $pickedLabel should go, or tap it again to put it back.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canReset) TextButton(onClick = onReset) { Text("Reset") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDone) { Text("Done") }
            }
        }
    }
}
