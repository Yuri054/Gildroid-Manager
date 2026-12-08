package com.ordelees.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import android.provider.Settings as AndroidSettings
import com.ordelees.app.ui.theme.TitleFont

/** The app's name in the same bold serif as the other Gildroid apps. */
@Composable
fun AppTitle(text: String = "Ordelees") {
    Text(text, style = MaterialTheme.typography.headlineSmall, fontFamily = TitleFont, fontWeight = FontWeight.Bold)
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** A text field for numbers. */
@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    decimal: Boolean = true,
    isError: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
    supportingText: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValueChange(v.filter { it.isDigit() || (decimal && (it == '.' || it == ',' || it == '/' || it == ' ')) }) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = imeAction),
        modifier = modifier,
    )
}

/** Whether the user turned animations off. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return AndroidSettings.Global.getFloat(context.contentResolver, AndroidSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}

/** A ring that fills to [progress] (0..1, past 1 shows in [overColor]). */
@Composable
fun Ring(
    progress: Float,
    color: Color,
    overColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
    stroke: Dp = 12.dp,
    content: @Composable () -> Unit,
) {
    val animated by animateFloatAsState(progress, tween(if (rememberReduceMotion()) 0 else 700), label = "ring")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx()
            val arcSize = Size(this.size.width - w, this.size.height - w)
            val topLeft = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(w))
            val p = animated.coerceAtLeast(0f)
            drawArc(color, -90f, 360f * p.coerceAtMost(1f), false, topLeft, arcSize, style = Stroke(w, cap = StrokeCap.Round))
            if (p > 1f) {
                drawArc(overColor, -90f, 360f * (p - 1f).coerceAtMost(1f), false, topLeft, arcSize, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** One macro: name, grams of goal, and a bar. */
@Composable
fun MacroBar(name: String, grams: Double, goal: Int, color: Color, modifier: Modifier = Modifier) {
    val p = if (goal > 0) (grams / goal).toFloat() else 0f
    val animated by animateFloatAsState(p.coerceIn(0f, 1f), tween(if (rememberReduceMotion()) 0 else 700), label = "macro")
    Column(modifier) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = color)
        Text(
            "${grams.toInt()} / $goal g",
            style = MaterialTheme.typography.bodySmall,
            color = if (p > 1.1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        LinearProgressIndicator(
            progress = { animated },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
    }
}

/** Macro grams in a row: "P 12 g · C 30 g · F 5 g", each in its colour. */
@Composable
fun MacroLine(protein: Double?, carbs: Double?, fat: Double?, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MacroChip("Protein", protein, com.ordelees.app.ui.theme.MacroColors.protein)
        MacroChip("Carbs", carbs, com.ordelees.app.ui.theme.MacroColors.carbs)
        MacroChip("Fat", fat, com.ordelees.app.ui.theme.MacroColors.fat)
    }
}

@Composable
private fun MacroChip(name: String, grams: Double?, color: Color) {
    Column {
        Text(if (grams == null) "–" else "${com.ordelees.app.data.fmt(grams)} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(name, style = MaterialTheme.typography.labelMedium, color = color)
    }
}
