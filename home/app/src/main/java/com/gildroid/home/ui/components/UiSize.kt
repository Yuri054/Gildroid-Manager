package com.gildroid.home.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gildroid.home.R
import com.gildroid.home.data.Settings
import com.gildroid.home.ui.theme.TitleFont
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** The phone's own density, before the size setting scales it. */
val LocalBaseDensity = staticCompositionLocalOf<Density?> { null }

/** [base] scaled by [scale], for everything Gildroid Home draws. */
fun scaledDensity(base: Density, scale: Float) = Density(base.density * scale, base.fontScale)

/** Draws [content] at [scale] of the phone's size, whatever the current setting. */
@Composable
fun AtScale(scale: Float, content: @Composable () -> Unit) {
    val base = LocalBaseDensity.current ?: LocalDensity.current
    CompositionLocalProvider(LocalDensity provides scaledDensity(base, scale), content = content)
}

/** How the size setting reads: "100%". */
fun sizeLabel(scale: Float) = "${(scale * 100).roundToInt()}%"

/**
 * Chooses how big Gildroid Home draws everything, with a preview of the home screen
 * at that size before it's saved.
 */
@Composable
fun SizeDialog(current: Float, favourites: List<String>, onSave: (Float) -> Unit, onDismiss: () -> Unit) {
    var scale by rememberSaveable { mutableFloatStateOf(current) }
    val steps = ((Settings.MAX_SCALE - Settings.MIN_SCALE) / STEP).roundToInt() - 1
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Size") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SizePreview(scale, favourites, Modifier.fillMaxWidth().height(280.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("A", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = scale,
                        onValueChange = { scale = (it / STEP).roundToInt() * STEP },
                        valueRange = Settings.MIN_SCALE..Settings.MAX_SCALE,
                        steps = steps,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .semantics { contentDescription = "Size, ${sizeLabel(scale)}" },
                    )
                    Text("A", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    if ((scale * 100).roundToInt() == 100) "100% · as your phone's display size" else sizeLabel(scale),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(scale) }) { Text("Save") } },
        dismissButton = {
            Row {
                if ((scale * 100).roundToInt() != 100) TextButton(onClick = { scale = 1f }) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private const val STEP = 0.05f

/** The top and bottom of the home screen, drawn at [scale] and cut to the box. */
@Composable
private fun SizePreview(scale: Float, favourites: List<String>, modifier: Modifier) {
    val now = remember { ZonedDateTime.now() }
    val is24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
    val ink = Color.White
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1B1F2A), Color(0xFF0B0C10))))
            .semantics { contentDescription = "Preview of the home screen at ${sizeLabel(scale)}" },
    ) {
        AtScale(scale) {
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
                Text(
                    now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm")),
                    style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 84.sp, lineHeight = 90.sp), false),
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    now.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                    style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 20.sp), false),
                    maxLines = 1,
                )
                Spacer(Modifier.height(16.dp))
                for (name in favourites.ifEmpty { listOf("Phone", "Messages", "Camera") }.take(3)) {
                    Text(
                        name,
                        style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontSize = 28.sp, lineHeight = 40.sp, textAlign = TextAlign.Center), false),
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                    for (glyph in listOf(R.drawable.glyph_word_nerd, R.drawable.glyph_buchmory, R.drawable.glyph_ordelees, R.drawable.glyph_manager)) {
                        Icon(painterResource(glyph), contentDescription = null, tint = ink, modifier = Modifier.size(34.dp))
                    }
                }
            }
        }
    }
}
