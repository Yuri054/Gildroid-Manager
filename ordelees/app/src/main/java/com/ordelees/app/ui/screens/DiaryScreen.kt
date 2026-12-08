@file:OptIn(ExperimentalMaterial3Api::class)

package com.ordelees.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.Day
import com.ordelees.app.data.Entry
import com.ordelees.app.data.Exercise
import com.ordelees.app.data.Meal
import com.ordelees.app.data.dailyKcal
import com.ordelees.app.data.amountText
import com.ordelees.app.data.fmt
import com.ordelees.app.data.parseAmount
import com.ordelees.app.ui.components.FoodSheet
import com.ordelees.app.ui.components.MacroBar
import com.ordelees.app.ui.components.NumberField
import com.ordelees.app.ui.components.Ring
import com.ordelees.app.ui.theme.MacroColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun DiaryScreen(
    app: OrdeleesApp,
    day: Long,
    onDay: (Long) -> Unit,
    onAdd: (Long, Meal) -> Unit,
    snackbar: SnackbarHostState,
    onGoals: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ordelees = app.ordelees
    val version by ordelees.version.collectAsStateWithLifecycle()
    val goals by app.settings.goals.collectAsStateWithLifecycle()
    val strava by app.settings.strava.collectAsStateWithLifecycle()
    val data by produceState<Day?>(null, day, version) { value = ordelees.day(day) }
    val latestKg by produceState<Double?>(null, version) { value = ordelees.latest()?.kg }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Entry?>(null) }
    var exerciseDialog by remember { mutableStateOf<Exercise?>(null) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }

    // Start loading the food list now, so the first search is quick.
    LaunchedEffect(Unit) { runCatching { ordelees.ensureUsda() } }

    Column(modifier.fillMaxSize()) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    dayLabel(day),
                    modifier = Modifier.clickable { pickDate = true }.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            },
            navigationIcon = {
                IconButton(onClick = { onDay(day - 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day") }
            },
            actions = {
                IconButton(onClick = { onDay(day + 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day") }
            },
        )
        val d = data ?: return@Column
        val goal = goals.dailyKcal(latestKg)
        val eaten = d.eaten
        val credit = d.burned * goals.exerciseCredit.share
        val left = goal + credit - eaten.kcal
        val (pGoal, cGoal, fGoal) = goals.macros.grams(goal + credit.roundToInt())

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!goals.set && goals.manualKcal == null) {
                item("setup") {
                    Card(
                        onClick = onGoals,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                            leadingContent = { Icon(Icons.Outlined.Flag, null) },
                            headlineContent = { Text("Set your goal") },
                            supportingContent = { Text("Until then, the diary counts to 2,000 kcal a day") },
                        )
                    }
                }
            }
            item("summary") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Ring(
                                progress = if (goal + credit > 0) (eaten.kcal / (goal + credit)).toFloat() else 0f,
                                color = MaterialTheme.colorScheme.primary,
                                overColor = MaterialTheme.colorScheme.error,
                                size = 116.dp,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "%,d".format(abs(left).roundToInt()),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        if (left < 0) "kcal over" else "kcal left",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Sum("Goal", "%,d".format(goal))
                                Sum("Food", "%,d".format(eaten.kcal.roundToInt()))
                                Sum("Exercise", if (credit > 0) "+%,d".format(credit.roundToInt()) else "0")
                            }
                        }
                        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            MacroBar("Protein", eaten.protein ?: 0.0, pGoal, MacroColors.protein, Modifier.weight(1f))
                            MacroBar("Carbs", eaten.carbs ?: 0.0, cGoal, MacroColors.carbs, Modifier.weight(1f))
                            MacroBar("Fat", eaten.fat ?: 0.0, fGoal, MacroColors.fat, Modifier.weight(1f))
                        }
                    }
                }
            }
            items(Meal.entries, key = { it.name }) { meal ->
                MealCard(
                    meal = meal,
                    entries = d.meal(meal),
                    onAdd = { onAdd(day, meal) },
                    onEntry = { editing = it },
                    onCopyYesterday = {
                        scope.launch {
                            val n = ordelees.copyMeal(day - 1, day, meal)
                            snackbar.showSnackbar(if (n == 0) "Nothing to copy from the day before" else "Copied $n ${if (n == 1) "food" else "foods"}")
                        }
                    },
                )
            }
            item("exercise") {
                ExerciseCard(
                    d.exercise,
                    onAdd = { exerciseDialog = Exercise(0, day, "", 0.0, null) },
                    onOpen = { exerciseDialog = it },
                    stravaConnected = strava.connected,
                    syncing = syncing,
                    onSync = {
                        syncing = true
                        scope.launch {
                            val r = runCatching { ordelees.syncStrava() }
                            syncing = false
                            snackbar.showSnackbar(
                                r.fold(
                                    { n -> if (n == 0) "No new Strava activities" else "$n ${if (n == 1) "activity" else "activities"} added" },
                                    { e -> "Couldn't reach Strava (${e.message})" },
                                ),
                            )
                        }
                    },
                )
            }
        }
    }

    editing?.let { e ->
        FoodSheet(
            food = e.food,
            meal = e.meal,
            initialAmount = e.amount,
            initialUnit = e.unit,
            editing = true,
            onDismiss = { editing = null },
            onConfirm = { l ->
                editing = null
                scope.launch { ordelees.log(e.day, l.meal, e.food, l.amount, l.measure, id = e.id) }
            },
            onDelete = {
                editing = null
                scope.launch {
                    ordelees.deleteEntry(e.id)
                    val r = snackbar.showSnackbar("Removed ${e.food.name}", "Undo", duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) ordelees.restore(e)
                }
            },
        )
    }

    exerciseDialog?.let { ex ->
        ExerciseDialog(
            ex,
            onDismiss = { exerciseDialog = null },
            onSave = { exerciseDialog = null; scope.launch { ordelees.saveExercise(it) } },
            onDelete = {
                exerciseDialog = null
                scope.launch {
                    ordelees.deleteExercise(ex.id)
                    ex.stravaId?.let { ordelees.dismissStrava(it) }
                }
            },
        )
    }

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onDay(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()) }
                    pickDate = false
                }) { Text("Go") }
            },
            dismissButton = {
                TextButton(onClick = { onDay(LocalDate.now().toEpochDay()); pickDate = false }) { Text("Today") }
            },
        ) { DatePicker(state) }
    }
}

fun dayLabel(day: Long): String {
    val today = LocalDate.now().toEpochDay()
    return when (day) {
        today -> "Today"
        today - 1 -> "Yesterday"
        today + 1 -> "Tomorrow"
        else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE, d MMM" + if (LocalDate.ofEpochDay(day).year != LocalDate.now().year) " yyyy" else ""))
    }
}

@Composable
private fun Sum(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun MealCard(
    meal: Meal,
    entries: List<Entry>,
    onAdd: () -> Unit,
    onEntry: (Entry) -> Unit,
    onCopyYesterday: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(meal.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (entries.isNotEmpty()) {
                Text(
                    "${entries.sumOf { it.nutrients.kcal }.roundToInt()} kcal",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "${meal.label} options") }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Copy from the day before") }, onClick = { menu = false; onCopyYesterday() })
                }
            }
        }
        entries.forEach { e ->
            ListItem(
                modifier = Modifier.clickable { onEntry(e) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                headlineContent = { Text(e.food.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Text(
                        listOfNotNull(amountText(e.amount, e.unit), e.food.brand).joinToString(" · "),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingContent = { Text("${e.nutrients.kcal.roundToInt()}", style = MaterialTheme.typography.titleSmall) },
            )
        }
        TextButton(onClick = onAdd, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
            Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add to ${meal.label.lowercase()}")
        }
    }
}

@Composable
private fun ExerciseCard(
    exercise: List<Exercise>,
    onAdd: () -> Unit,
    onOpen: (Exercise) -> Unit,
    stravaConnected: Boolean,
    syncing: Boolean,
    onSync: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp).fillMaxWidth().padding(end = if (stravaConnected) 0.dp else 16.dp, bottom = if (stravaConnected) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Exercise", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = if (stravaConnected) 0.dp else 12.dp))
            if (exercise.isNotEmpty()) {
                Text("${exercise.sumOf { it.kcal }.roundToInt()} kcal", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (stravaConnected) {
                IconButton(onClick = onSync, enabled = !syncing) { Icon(Icons.Filled.Sync, "Sync with Strava") }
            }
        }
        exercise.forEach { e ->
            ListItem(
                modifier = Modifier.clickable { onOpen(e) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.DirectionsRun, null) },
                headlineContent = { Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Text(listOfNotNull(e.minutes?.let { "$it min" }, if (e.stravaId != null) "Strava" else null).joinToString(" · ").ifEmpty { "Exercise" })
                },
                trailingContent = { Text("${e.kcal.roundToInt()}", style = MaterialTheme.typography.titleSmall) },
            )
        }
        TextButton(onClick = onAdd, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
            Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add exercise")
        }
    }
}

@Composable
private fun ExerciseDialog(ex: Exercise, onDismiss: () -> Unit, onSave: (Exercise) -> Unit, onDelete: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(ex.name) }
    var minutes by rememberSaveable { mutableStateOf(ex.minutes?.toString() ?: "") }
    var kcal by rememberSaveable { mutableStateOf(if (ex.id == 0L) "" else ex.kcal.roundToInt().toString()) }
    val k = parseAmount(kcal)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ex.id == 0L) "Add exercise" else "Exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("What") }, singleLine = true, placeholder = { Text("Walk, run, swim…") })
                NumberField(minutes, { minutes = it }, "Minutes", decimal = false)
                NumberField(kcal, { kcal = it }, "Calories burned", suffix = "kcal", decimal = false)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(ex.copy(name = name.trim().ifEmpty { "Exercise" }, kcal = k ?: 0.0, minutes = minutes.toIntOrNull())) },
                enabled = k != null,
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (ex.id != 0L) TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** A short date, for lists. */
fun shortDate(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
