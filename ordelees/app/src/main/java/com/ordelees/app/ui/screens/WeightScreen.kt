@file:OptIn(ExperimentalMaterial3Api::class)

package com.ordelees.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.Trend
import com.ordelees.app.data.Weight
import com.ordelees.app.data.WeightUnit
import com.ordelees.app.data.parseAmount
import com.ordelees.app.ui.components.NumberField
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

private enum class Range(val label: String, val days: Long?) { MONTH("Month", 30), QUARTER("3 months", 91), YEAR("Year", 365), ALL("All", null) }

@Composable
fun WeightScreen(app: OrdeleesApp, snackbar: SnackbarHostState, modifier: Modifier = Modifier) {
    val ordelees = app.ordelees
    val version by ordelees.version.collectAsStateWithLifecycle()
    val unit by app.settings.weightUnit.collectAsStateWithLifecycle()
    val goals by app.settings.goals.collectAsStateWithLifecycle()
    val weights by produceState<List<Weight>?>(null, version) { value = ordelees.weights() }
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<Weight?>(null) }
    var range by rememberSaveable { mutableStateOf(Range.QUARTER) }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text("Weight") })
            val list = weights ?: return@Column
            if (list.isEmpty()) {
                Text(
                    "Weigh yourself at the same time each day, say after waking up. Day-to-day ups and downs are mostly water; " +
                        "Ordelees draws a smoothed trend through them, so you see where you're really heading.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
                return@Column
            }
            val trend = remember(list) { Trend.of(list) }
            val today = LocalDate.now().toEpochDay()
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item("summary") {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.padding(20.dp)) {
                            val now = trend.last().kg
                            Text("Trend", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(unit.show(now), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                            val monthAgo = trend.lastOrNull { it.day <= today - 30 } ?: trend.first()
                            val change = now - monthAgo.kg
                            val days = (trend.last().day - monthAgo.day).coerceAtLeast(0)
                            if (days > 0) {
                                Text(
                                    "${if (change < 0) "−" else "+"}${unit.show(abs(change))} in $days ${if (days == 1L) "day" else "days"}",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                            val goalKg = goals.goalKg
                            if (goalKg != null) {
                                val toGo = goalKg - now
                                Text(
                                    if (abs(toGo) < 0.25) "At your goal of ${unit.show(goalKg)}"
                                    else "Goal ${unit.show(goalKg)} · ${unit.show(abs(toGo))} to go",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
                item("chart") {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.padding(16.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Range.entries.forEach { r -> FilterChip(range == r, { range = r }, label = { Text(r.label) }) }
                            }
                            val from = range.days?.let { today - it } ?: list.first().day
                            WeightChart(
                                list.filter { it.day >= from }, trend.filter { it.day >= from },
                                goals.goalKg, unit, from, today,
                                Modifier.fillMaxWidth().height(200.dp).padding(top = 12.dp),
                            )
                        }
                    }
                }
                item("history") { Text("History", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
                val reversed = list.asReversed()
                items(reversed, key = { it.day }) { w ->
                    val i = reversed.indexOf(w)
                    val prev = reversed.getOrNull(i + 1)
                    ListItem(
                        modifier = Modifier.clickable { dialog = w },
                        headlineContent = { Text(unit.show(w.kg)) },
                        supportingContent = { Text(dayLabel(w.day)) },
                        trailingContent = prev?.let {
                            {
                                val d = w.kg - it.kg
                                Text(
                                    (if (d < 0) "−" else "+") + unit.show(abs(d)),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { dialog = Weight(LocalDate.now().toEpochDay(), weights?.lastOrNull()?.kg ?: 0.0) },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Log weight") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).semantics { contentDescription = "Log weight" },
        )
    }

    dialog?.let { w ->
        val exists = weights?.any { it.day == w.day } == true
        WeightDialog(
            w, unit, exists,
            onDismiss = { dialog = null },
            onSave = { dialog = null; scope.launch { ordelees.logWeight(it) } },
            onDelete = {
                dialog = null
                scope.launch {
                    ordelees.deleteWeight(w.day)
                    if (snackbar.showSnackbar("Weight removed", "Undo") == SnackbarResult.ActionPerformed) ordelees.logWeight(w)
                }
            },
        )
    }
}

@Composable
private fun WeightChart(
    weights: List<Weight>,
    trend: List<Weight>,
    goalKg: Double?,
    unit: WeightUnit,
    from: Long,
    to: Long,
    modifier: Modifier,
) {
    val measurer = rememberTextMeasurer()
    val dot = MaterialTheme.colorScheme.outline
    val line = MaterialTheme.colorScheme.primary
    val goalColor = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = MaterialTheme.typography.labelSmall.fontSize)
    if (weights.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("No weights in this time", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        return
    }
    Canvas(modifier) {
        val values = weights.map { it.kg } + trend.map { it.kg }
        var lo = values.min()
        var hi = values.max()
        if (goalKg != null && goalKg > lo - 5 && goalKg < hi + 5) { lo = minOf(lo, goalKg); hi = maxOf(hi, goalKg) }
        val pad = maxOf((hi - lo) * 0.1, 0.5)
        lo -= pad; hi += pad
        val left = 44.dp.toPx()
        val w = size.width - left
        val h = size.height - 4.dp.toPx()
        val span = (to - from).coerceAtLeast(1).toFloat()
        fun x(day: Long) = left + (day - from) / span * w
        fun y(kg: Double) = ((hi - kg) / (hi - lo) * h).toFloat()

        for (i in 0..3) {
            val kg = lo + (hi - lo) * i / 3
            val yy = y(kg)
            drawLine(grid, Offset(left, yy), Offset(size.width, yy), 1.dp.toPx())
            val label = measurer.measure("%.1f".format(kg * unit.perKg), labelStyle)
            drawText(label, topLeft = Offset(0f, (yy - label.size.height / 2).coerceIn(0f, size.height - label.size.height)))
        }
        if (goalKg != null && goalKg in lo..hi) {
            drawLine(
                goalColor, Offset(left, y(goalKg)), Offset(size.width, y(goalKg)), 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
            )
        }
        weights.forEach { drawCircle(dot, 3.dp.toPx(), Offset(x(it.day), y(it.kg))) }
        if (trend.size > 1) {
            val path = Path()
            trend.forEachIndexed { i, t -> if (i == 0) path.moveTo(x(t.day), y(t.kg)) else path.lineTo(x(t.day), y(t.kg)) }
            drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        } else {
            drawCircle(line, 5.dp.toPx(), Offset(x(trend[0].day), y(trend[0].kg)))
        }
    }
}

@Composable
private fun WeightDialog(
    w: Weight,
    unit: WeightUnit,
    exists: Boolean,
    onDismiss: () -> Unit,
    onSave: (Weight) -> Unit,
    onDelete: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(if (w.kg > 0) "%.1f".format(w.kg * unit.perKg) else "") }
    var day by rememberSaveable { mutableStateOf(w.day) }
    var pick by rememberSaveable { mutableStateOf(false) }
    val value = parseAmount(text)?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Weight" else "Log weight") },
        text = {
            Column {
                NumberField(text, { text = it }, "Weight", suffix = unit.label)
                TextButton(onClick = { pick = true }) { Text(dayLabel(day)) }
            }
        },
        confirmButton = {
            TextButton(onClick = { value?.let { onSave(Weight(day, unit.from(it))) } }, enabled = value != null) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
    if (pick) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pick = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    pick = false
                }) { Text("OK") }
            },
        ) { DatePicker(state) }
    }
}
