@file:OptIn(ExperimentalMaterial3Api::class)

package com.ordelees.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.Food
import com.ordelees.app.data.Nutrients
import com.ordelees.app.data.Source
import com.ordelees.app.data.fmt
import com.ordelees.app.data.parseAmount
import com.ordelees.app.ui.components.NumberField
import com.ordelees.app.ui.components.SectionHeader
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Makes or changes one of your foods. Opened with a food that isn't yours, it starts
 * from a copy of it. Values can be per 100 g or per serving, as printed on the label.
 */
@Composable
fun FoodEditorScreen(app: OrdeleesApp, existing: Food?, barcode: String?, onDone: (Food) -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val mine = existing?.source == Source.CUSTOM
    val n = existing?.nutrients
    fun num(v: Double?) = v?.let(::fmt) ?: ""

    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var brand by rememberSaveable { mutableStateOf(existing?.brand ?: "") }
    var code by rememberSaveable { mutableStateOf(existing?.barcode ?: barcode ?: "") }
    var perServing by rememberSaveable { mutableStateOf(existing?.perServing != null || (existing == null)) }
    var servingName by rememberSaveable { mutableStateOf(existing?.perServing ?: existing?.portions?.firstOrNull()?.first ?: "1 serving") }
    var servingGrams by rememberSaveable { mutableStateOf(num(existing?.servingGrams ?: existing?.portions?.firstOrNull()?.second)) }
    var kcal by rememberSaveable { mutableStateOf(n?.kcal?.let { it.roundToInt().toString() } ?: "") }
    var protein by rememberSaveable { mutableStateOf(num(n?.protein)) }
    var carbs by rememberSaveable { mutableStateOf(num(n?.carbs)) }
    var fat by rememberSaveable { mutableStateOf(num(n?.fat)) }
    var fiber by rememberSaveable { mutableStateOf(num(n?.fiber)) }
    var sugar by rememberSaveable { mutableStateOf(num(n?.sugar)) }
    var sodium by rememberSaveable { mutableStateOf(n?.sodium?.roundToInt()?.toString() ?: "") }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }

    val k = parseAmount(kcal)
    val fromMacros = Nutrients.kcalFromMacros(parseAmount(protein), parseAmount(carbs), parseAmount(fat))
    val grams = parseAmount(servingGrams)
    val valid = name.isNotBlank() && k != null && (!perServing || servingName.isNotBlank())

    fun build(): Food {
        val nutrients = Nutrients(
            kcal = k ?: 0.0, protein = parseAmount(protein), carbs = parseAmount(carbs), fat = parseAmount(fat),
            fiber = parseAmount(fiber), sugar = parseAmount(sugar), sodium = parseAmount(sodium),
        )
        val extraPortions = existing?.portions?.drop(1).orEmpty()
        return Food(
            source = Source.CUSTOM,
            ref = if (mine) existing!!.ref else "",
            name = name.trim(),
            brand = brand.trim().ifEmpty { null },
            barcode = code.trim().ifEmpty { null },
            nutrients = nutrients,
            perServing = if (perServing) servingName.trim() else null,
            servingGrams = if (perServing) grams?.takeIf { it > 0 } else null,
            portions = if (perServing) emptyList() else {
                val first = if (servingName.isNotBlank() && grams != null && grams > 0) listOf(servingName.trim() to grams) else emptyList()
                first + extraPortions
            },
            localId = if (mine) existing!!.localId else 0,
        )
    }

    fun save() {
        tried = true
        if (!valid) return
        scope.launch { onDone(app.ordelees.saveFood(build())) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (mine) "Edit food" else "New food") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { TextButton(onClick = ::save) { Text("Save") } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OutlinedTextField(
                name, { name = it }, label = { Text("Name") }, singleLine = true,
                isError = tried && name.isBlank(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                brand, { brand = it }, label = { Text("Brand (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                code, { v -> code = v.filter(Char::isDigit).take(14) }, label = { Text("Barcode (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader("Nutrition facts", Modifier.padding(start = 0.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(perServing, { perServing = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Per serving") }
                SegmentedButton(!perServing, { perServing = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Per 100 g") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedTextField(
                    servingName, { servingName = it },
                    label = { Text(if (perServing) "Serving" else "Portion (optional)") },
                    placeholder = { Text("1 slice") },
                    singleLine = true,
                    isError = tried && perServing && servingName.isBlank(),
                    modifier = Modifier.weight(1.4f),
                )
                NumberField(servingGrams, { servingGrams = it }, if (perServing) "Weight (optional)" else "Weight", Modifier.weight(1f), suffix = "g")
            }
            Text(
                if (perServing) "Type the values for one serving, as on the label."
                else "Type the values for 100 g. A portion lets you log it as “1 slice” too.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NumberField(
                kcal, { kcal = it }, "Calories", Modifier.fillMaxWidth(), suffix = "kcal",
                isError = tried && k == null,
                supportingText = when {
                    k == null && fromMacros != null -> "About ${fromMacros.roundToInt()} kcal from the macros"
                    k != null && fromMacros != null && fromMacros > 20 && abs(fromMacros - k) / k > 0.25 ->
                        "The macros add up to about ${fromMacros.roundToInt()} kcal. Check the numbers"
                    else -> null
                },
            )
            if (k == null && fromMacros != null) {
                TextButton(onClick = { kcal = fromMacros.roundToInt().toString() }) { Text("Use ${fromMacros.roundToInt()} kcal") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(protein, { protein = it }, "Protein", Modifier.weight(1f), suffix = "g")
                NumberField(carbs, { carbs = it }, "Carbs", Modifier.weight(1f), suffix = "g")
                NumberField(fat, { fat = it }, "Fat", Modifier.weight(1f), suffix = "g")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(fiber, { fiber = it }, "Fibre", Modifier.weight(1f), suffix = "g")
                NumberField(sugar, { sugar = it }, "Sugars", Modifier.weight(1f), suffix = "g")
                NumberField(sodium, { sodium = it }, "Sodium", Modifier.weight(1f), suffix = "mg", decimal = false, imeAction = ImeAction.Done)
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End),
            ) {
                if (mine) OutlinedButton(onClick = { confirmDelete = true }) { Text("Delete") }
                Button(onClick = ::save) { Text("Save") }
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${existing.name}?") },
            text = { Text("It's removed from your foods. Days you've already logged it keep it.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { app.ordelees.deleteFood(existing); onBack() }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
