@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ordelees.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.Activity
import com.ordelees.app.data.ExerciseCredit
import com.ordelees.app.data.Goals
import com.ordelees.app.data.HeightUnit
import com.ordelees.app.data.MacroSplit
import com.ordelees.app.data.Sex
import com.ordelees.app.data.Weight
import com.ordelees.app.data.WeightUnit
import com.ordelees.app.data.dailyKcal
import com.ordelees.app.data.effectiveRate
import com.ordelees.app.data.parseAmount
import com.ordelees.app.ui.components.NumberField
import com.ordelees.app.ui.components.SectionHeader
import com.ordelees.app.ui.theme.MacroColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun GoalsScreen(app: OrdeleesApp, modifier: Modifier = Modifier) {
    val settings = app.settings
    val goals by settings.goals.collectAsStateWithLifecycle()
    val unit by settings.weightUnit.collectAsStateWithLifecycle()
    val heightUnit by settings.heightUnit.collectAsStateWithLifecycle()
    val version by app.ordelees.version.collectAsStateWithLifecycle()
    val latest by produceState<Weight?>(null, version) { value = app.ordelees.latest() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val profile = goals.profile
    fun update(g: com.ordelees.app.data.GoalSettings) = settings.setGoals(g.copy(set = true))

    // Text fields keep what's typed; the settings get it once it's a valid number.
    val thisYear = LocalDate.now().year
    var age by rememberSaveable { mutableStateOf(if (goals.set) (thisYear - profile.birthYear).toString() else "") }
    var heightCm by rememberSaveable { mutableStateOf(if (goals.set) profile.heightCm.roundToInt().toString() else "") }
    val totalInches = profile.heightCm / 2.54
    var feet by rememberSaveable { mutableStateOf(if (goals.set) (totalInches / 12).toInt().toString() else "") }
    var inches by rememberSaveable { mutableStateOf(if (goals.set) (totalInches % 12).roundToInt().toString() else "") }
    var weightText by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(latest, unit) { if (weightText.isEmpty()) latest?.let { weightText = "%.1f".format(it.kg * unit.perKg) } }
    var goalText by rememberSaveable { mutableStateOf(goals.goalKg?.let { "%.1f".format(it * unit.perKg) } ?: "") }
    var manualText by rememberSaveable { mutableStateOf(goals.manualKcal?.toString() ?: "") }

    val kg = latest?.kg ?: parseAmount(weightText)?.let(unit::from)
    val goalKcal = goals.dailyKcal(kg)

    Column(modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Goals") })
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            // The result first, so changes below show their effect.
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Daily goal", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("%,d".format(goalKcal), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                        Text(" kcal", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    val (p, c, f) = goals.macros.grams(goalKcal)
                    Text("Protein $p g · Carbs $c g · Fat $f g", style = MaterialTheme.typography.bodyMedium)
                    if (kg != null && goals.set) {
                        val maintenance = Goals.maintenance(profile, kg)
                        Text(
                            "Maintenance is about ${"%,d".format(maintenance)} kcal",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        val goalKg = goals.goalKg
                        if (goalKg != null) {
                            val eta = Goals.eta(profile, kg, goalKg, goalKcal)
                            Text(
                                when {
                                    eta == null -> "At this goal you won't move towards ${unit.show(goalKg)}"
                                    eta == LocalDate.now() -> "You're at your goal weight"
                                    else -> "${unit.show(goalKg)} around ${eta.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (goals.manualKcal == null && goalKcal == Goals.floor(profile) &&
                            Goals.maintenance(profile, kg) + goals.effectiveRate(kg) * Goals.KCAL_PER_KG / 7 < Goals.floor(profile)
                        ) {
                            Text(
                                "Raised to ${Goals.floor(profile)} kcal, the least that's safe without a doctor's advice. A slower pace gets there too.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    } else if (goals.manualKcal == null) {
                        Text("Fill in the details below to work out your goal.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }

            SectionHeader("About you", Modifier.padding(start = 0.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Sex.entries.forEachIndexed { i, s ->
                    SegmentedButton(goals.set && profile.sex == s, { update(goals.copy(profile = profile.copy(sex = s))) }, SegmentedButtonDefaults.itemShape(i, Sex.entries.size)) {
                        Text(s.label)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumberField(age, { v ->
                    age = v
                    v.toIntOrNull()?.takeIf { it in 13..100 }?.let { update(goals.copy(profile = profile.copy(birthYear = thisYear - it))) }
                }, "Age", Modifier.weight(1f), decimal = false)
                if (heightUnit == HeightUnit.CM) {
                    NumberField(heightCm, { v ->
                        heightCm = v
                        parseAmount(v)?.takeIf { it in 100.0..250.0 }?.let { update(goals.copy(profile = profile.copy(heightCm = it))) }
                    }, "Height", Modifier.weight(1f), suffix = "cm", decimal = false)
                } else {
                    fun setFtIn(ft: String, inch: String) {
                        val f = ft.toIntOrNull() ?: return
                        val i = inch.toIntOrNull() ?: 0
                        val cm = (f * 12 + i) * 2.54
                        if (cm in 100.0..250.0) update(goals.copy(profile = profile.copy(heightCm = cm)))
                    }
                    NumberField(feet, { feet = it; setFtIn(it, inches) }, "Feet", Modifier.weight(0.55f), suffix = "ft", decimal = false)
                    NumberField(inches, { inches = it; setFtIn(feet, it) }, "Inches", Modifier.weight(0.55f), suffix = "in", decimal = false)
                }
            }
            NumberField(
                weightText,
                { v ->
                    weightText = v
                    val value = parseAmount(v)?.takeIf { it > 0 }?.let(unit::from)
                    // The first weight goes in the log; later ones are logged on the Weight tab.
                    if (value != null && value in 25.0..400.0) scope.launch { app.ordelees.logWeight(Weight(LocalDate.now().toEpochDay(), value)) }
                },
                "Weight today", Modifier.fillMaxWidth().padding(top = 4.dp), suffix = unit.label,
                supportingText = latest?.let { if (it.day != LocalDate.now().toEpochDay()) "Last logged ${dayLabel(it.day).lowercase()}" else null },
            )
            ActivityPicker(profile.activity) { update(goals.copy(profile = profile.copy(activity = it))) }

            SectionHeader("Your goal", Modifier.padding(start = 0.dp))
            NumberField(goalText, { v ->
                goalText = v
                val value = parseAmount(v)?.takeIf { it > 0 }?.let(unit::from)
                update(goals.copy(goalKg = value?.takeIf { it in 25.0..400.0 }))
            }, "Goal weight (optional)", Modifier.fillMaxWidth(), suffix = unit.label)
            Text("Pace", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Goals.rates.forEach { r ->
                    FilterChip(goals.rate == r, { update(goals.copy(rate = r)) }, label = { Text(rateLabel(r, unit)) })
                }
            }

            SectionHeader("Calories", Modifier.padding(start = 0.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Set my own goal", style = MaterialTheme.typography.bodyLarge)
                    Text("Instead of the one worked out", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(goals.manualKcal != null, { on ->
                    if (on) {
                        manualText = goalKcal.toString()
                        update(goals.copy(manualKcal = goalKcal))
                    } else {
                        update(goals.copy(manualKcal = null))
                    }
                })
            }
            if (goals.manualKcal != null) {
                NumberField(manualText, { v ->
                    manualText = v
                    v.toIntOrNull()?.takeIf { it in 500..10000 }?.let { update(goals.copy(manualKcal = it)) }
                }, "Calories a day", Modifier.fillMaxWidth(), suffix = "kcal", decimal = false)
            }
            Text("Exercise", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ExerciseCredit.entries.forEachIndexed { i, c ->
                    SegmentedButton(goals.exerciseCredit == c, { update(goals.copy(exerciseCredit = c)) }, SegmentedButtonDefaults.itemShape(i, ExerciseCredit.entries.size)) {
                        Text(c.label, maxLines = 1)
                    }
                }
            }
            Text(
                "How much of what you burn exercising is added to the day's calories. Half allows for trackers that overestimate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            SectionHeader("Macros", Modifier.padding(start = 0.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MacroSplit.presets.forEach { (name, split) ->
                    FilterChip(goals.macros == split, { update(goals.copy(macros = split)) }, label = { Text(name) })
                }
            }
            MacroEditor(goals.macros) { update(goals.copy(macros = it)) }
        }
    }
}

private fun rateLabel(r: Double, unit: WeightUnit): String {
    if (r == 0.0) return "Maintain"
    val amount = if (unit == WeightUnit.KG) "%s kg".format(trim(abs(r))) else "%s lb".format(trim(abs(r) * 2.2046226218, 1))
    return (if (r < 0) "Lose " else "Gain ") + amount + "/wk"
}

private fun trim(v: Double, decimals: Int = 2): String =
    "%.${decimals}f".format(v).trimEnd('0').trimEnd('.', ',')

@Composable
private fun ActivityPicker(selected: Activity, onSelect: (Activity) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, Modifier.padding(top = 4.dp)) {
        OutlinedTextField(
            selected.label, {}, readOnly = true, singleLine = true,
            label = { Text("Activity") },
            supportingText = { Text(selected.detail) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(open, { open = false }) {
            Activity.entries.forEach { a ->
                DropdownMenuItem(
                    text = { Column { Text(a.label); Text(a.detail, style = MaterialTheme.typography.bodySmall) } },
                    onClick = { onSelect(a); open = false },
                )
            }
        }
    }
}

/** Percentages for protein, carbs and fat; fat takes up the rest. */
@Composable
private fun MacroEditor(split: MacroSplit, onChange: (MacroSplit) -> Unit) {
    var p by rememberSaveable(split) { mutableStateOf(split.protein.toString()) }
    var c by rememberSaveable(split) { mutableStateOf(split.carbs.toString()) }
    val pi = p.toIntOrNull()
    val ci = c.toIntOrNull()
    val fat = if (pi != null && ci != null) 100 - pi - ci else null
    fun push(pp: Int?, cc: Int?) {
        if (pp == null || cc == null) return
        val s = MacroSplit(pp, cc, 100 - pp - cc)
        if (s.valid) onChange(s)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        NumberField(p, { p = it; push(it.toIntOrNull(), ci) }, "Protein", Modifier.weight(1f), suffix = "%", decimal = false)
        NumberField(c, { c = it; push(pi, it.toIntOrNull()) }, "Carbs", Modifier.weight(1f), suffix = "%", decimal = false)
        Column(Modifier.weight(1f).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Fat", style = MaterialTheme.typography.labelLarge, color = MacroColors.fat)
            Text(
                if (fat == null || fat < 0) "–" else "$fat %",
                style = MaterialTheme.typography.titleLarge,
                color = if (fat != null && fat < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
