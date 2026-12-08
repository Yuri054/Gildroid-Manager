@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ordelees.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.ordelees.app.data.Food
import com.ordelees.app.data.Meal
import com.ordelees.app.data.Measure
import com.ordelees.app.data.Source
import com.ordelees.app.data.fmt
import com.ordelees.app.data.parseAmount

/** What to do with the food in the sheet. */
data class Logged(val meal: Meal, val amount: Double, val measure: Measure)

/**
 * A food, how much of it, and what that comes to. Used for adding a food and for
 * changing an entry ([editing]: shows Delete, and Save instead of Add).
 */
@Composable
fun FoodSheet(
    food: Food,
    meal: Meal,
    onDismiss: () -> Unit,
    onConfirm: (Logged) -> Unit,
    initialAmount: Double? = null,
    initialUnit: String? = null,
    editing: Boolean = false,
    onDelete: (() -> Unit)? = null,
    onEditFood: (() -> Unit)? = null,
) {
    val measures = remember(food) { food.measures() }
    val default = remember(food) { food.defaultAmount() }
    var measureLabel by rememberSaveable(food.key) {
        mutableStateOf(measures.firstOrNull { it.label == initialUnit }?.label ?: default.first.label)
    }
    val measure = measures.firstOrNull { it.label == measureLabel } ?: default.first
    var amountText by rememberSaveable(food.key) { mutableStateOf(fmt(initialAmount ?: default.second)) }
    var chosenMeal by rememberSaveable(food.key) { mutableStateOf(meal) }
    val amount = parseAmount(amountText)
    val n = food.nutrients * ((amount ?: 0.0) * measure.factor)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Text(food.name, style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(food.brand, food.source.label).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                NumberField(
                    amountText, { amountText = it }, "Amount",
                    modifier = Modifier.width(110.dp),
                    isError = amount == null,
                    imeAction = ImeAction.Done,
                )
                Spacer(Modifier.width(12.dp))
                MeasurePicker(measures, measure) { m ->
                    // Keep roughly the same quantity when switching between grams and portions.
                    val a = amount
                    if (a != null && a > 0) {
                        val bases = a * measure.factor
                        val converted = bases / m.factor
                        amountText = fmt(if (m.label in setOf("g", "ml")) Math.round(converted).toDouble() else Math.round(converted * 4) / 4.0)
                    }
                    measureLabel = m.label
                }
            }

            Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    "${n.kcal.toInt()}",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(" kcal", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            MacroLine(n.protein, n.carbs, n.fat, Modifier.padding(top = 12.dp))
            val extras = listOfNotNull(
                n.fiber?.let { "Fibre ${fmt(it)} g" },
                n.sugar?.let { "Sugars ${fmt(it)} g" },
                n.sodium?.let { "Sodium ${it.toInt()} mg" },
            )
            if (extras.isNotEmpty()) {
                Text(
                    extras.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Meal.entries.forEach { m ->
                    FilterChip(selected = chosenMeal == m, onClick = { chosenMeal = m }, label = { Text(m.label) })
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onEditFood != null) {
                    TextButton(onClick = onEditFood) { Text(if (food.source == Source.CUSTOM) "Edit food" else "Copy to my foods") }
                }
                Spacer(Modifier.weight(1f))
                if (editing && onDelete != null) OutlinedButton(onClick = onDelete) { Text("Delete") }
                Button(
                    onClick = { amount?.let { onConfirm(Logged(chosenMeal, it, measure)) } },
                    enabled = amount != null && amount > 0,
                ) { Text(if (editing) "Save" else "Add") }
            }
        }
    }
}

@Composable
private fun MeasurePicker(measures: List<Measure>, selected: Measure, onSelect: (Measure) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = selected.label,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Unit") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            measures.forEach { m ->
                DropdownMenuItem(text = { Text(m.label) }, onClick = { onSelect(m); open = false })
            }
        }
    }
}
