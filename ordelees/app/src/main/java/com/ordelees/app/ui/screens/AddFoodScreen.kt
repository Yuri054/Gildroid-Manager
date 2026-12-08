@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ordelees.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.Entry
import com.ordelees.app.data.Food
import com.ordelees.app.data.Meal
import com.ordelees.app.data.Nutrients
import com.ordelees.app.data.OpenFoodFacts
import com.ordelees.app.data.Results
import com.ordelees.app.data.Source
import com.ordelees.app.data.amountText
import com.ordelees.app.data.fmt
import com.ordelees.app.data.parseAmount
import com.ordelees.app.ui.components.FoodSheet
import com.ordelees.app.ui.components.NumberField
import com.ordelees.app.ui.components.SectionHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Online results: not asked yet, loading, found, or failed. */
private sealed interface Online {
    data object Idle : Online
    data object Loading : Online
    data class Found(val foods: List<Food>) : Online
    data class Failed(val message: String) : Online
}

/** A food picked to add, with the amount to start from. */
private data class Picked(val food: Food, val amount: Double? = null, val unit: String? = null)

@Composable
fun AddFoodScreen(
    app: OrdeleesApp,
    day: Long,
    meal: Meal,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onNewFood: (barcode: String?) -> Unit,
    onEditFood: (Food) -> Unit,
    onDescribe: () -> Unit,
) {
    val ordelees = app.ordelees
    val online by app.settings.online.collectAsStateWithLifecycle()
    val version by ordelees.version.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf<Picked?>(null) }
    var quickAdd by rememberSaveable { mutableStateOf(false) }
    var lookingUp by remember { mutableStateOf<String?>(null) }
    var notFound by remember { mutableStateOf<String?>(null) }
    var added by rememberSaveable { mutableStateOf(0) }

    val recent by produceState(emptyList<Entry>(), version) { value = ordelees.recent() }
    val mine by produceState(emptyList<Food>(), version) { value = ordelees.myFoods() }
    val results by produceState<Results?>(null, query, version) {
        value = if (query.isBlank()) null else { delay(150); ordelees.search(query) }
    }
    var offline by remember { mutableStateOf<Online>(Online.Idle) }
    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(query, online, retry) {
        offline = Online.Idle
        val q = query.trim()
        if (!online || q.length < 3) return@LaunchedEffect
        delay(600) // wait for typing to pause
        offline = Online.Loading
        offline = runCatching { withContext(Dispatchers.IO) { OpenFoodFacts.search(q) } }
            .fold({ Online.Found(it) }, { Online.Failed(it.message ?: "Couldn't search online") })
    }

    // Back from the scanner, or from making a food.
    LaunchedEffect(Unit) {
        app.madeFood?.let { picked = Picked(it); app.madeFood = null }
        val code = app.scannedBarcode ?: return@LaunchedEffect
        app.scannedBarcode = null
        lookingUp = code
        val food = runCatching { ordelees.byBarcode(code) }
        lookingUp = null
        food.onSuccess { f -> if (f != null) picked = Picked(f) else notFound = code }
            .onFailure { snackbar.showSnackbar("Couldn't look up $code (${it.message})") }
    }

    fun add(food: Food, l: com.ordelees.app.ui.components.Logged) {
        scope.launch {
            ordelees.log(day, l.meal, food, l.amount, l.measure)
            added++
            snackbar.showSnackbar("Added ${food.name} to ${l.meal.label.lowercase()}")
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Add to ${meal.label.lowercase()}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { if (added > 0) TextButton(onClick = onBack) { Text("Done") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search foods") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear") }
                    } else {
                        IconButton(onClick = onScan) { Icon(Icons.Filled.QrCodeScanner, "Scan a barcode") }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            FlowRow(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(onClick = onDescribe, label = { Text("Describe") }, leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)) })
                AssistChip(onClick = onScan, label = { Text("Scan") }, leadingIcon = { Icon(Icons.Filled.QrCodeScanner, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { onNewFood(null) }, label = { Text("Create food") }, leadingIcon = { Icon(Icons.Outlined.EditNote, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { quickAdd = true }, label = { Text("Quick add") }, leadingIcon = { Icon(Icons.Outlined.Bolt, null, Modifier.size(18.dp)) })
            }

            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                val r = results
                if (query.isBlank()) {
                    if (recent.isEmpty() && mine.isEmpty()) {
                        item {
                            Text(
                                "Search over 13,000 common foods, or millions of products online. Foods you add show up here for next time.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                    if (recent.isNotEmpty()) {
                        item { SectionHeader("Recent") }
                        items(recent, key = { "r" + it.id }) { e ->
                            FoodRow(e.food, detail = "${amountText(e.amount, e.unit)} · ${e.nutrients.kcal.roundToInt()} kcal",
                                onClick = { picked = Picked(e.food, e.amount, e.unit) },
                                onQuickAdd = { add(e.food, com.ordelees.app.ui.components.Logged(meal, e.amount, e.food.measures().firstOrNull { it.label == e.unit } ?: e.food.defaultAmount().first)) })
                        }
                    }
                    if (mine.isNotEmpty()) {
                        item { SectionHeader("My foods") }
                        items(mine, key = { "m" + it.localId }) { f -> FoodRow(f, onClick = { picked = Picked(f) }) }
                    }
                } else {
                    if (r != null && r.mine.isNotEmpty()) {
                        item { SectionHeader("My foods") }
                        items(r.mine, key = { "sm" + it.localId }) { f -> FoodRow(f, onClick = { picked = Picked(f) }) }
                    }
                    if (r != null && r.common.isNotEmpty()) {
                        item { SectionHeader("Common foods") }
                        items(r.common, key = { "su" + it.ref }) { f -> FoodRow(f, onClick = { picked = Picked(f) }) }
                    }
                    onlineSection(offline, online, onRetry = { retry++ }, onPick = { picked = Picked(it) })
                    if (r != null && r.mine.isEmpty() && r.common.isEmpty() && offline !is Online.Loading &&
                        (offline as? Online.Found)?.foods.isNullOrEmpty()
                    ) {
                        item {
                            Column(Modifier.padding(16.dp)) {
                                Text("No foods match “${query.trim()}”.", style = MaterialTheme.typography.bodyLarge)
                                TextButton(onClick = { onNewFood(null) }, contentPadding = PaddingValues(0.dp)) { Text("Create it as your own food") }
                            }
                        }
                    }
                }
            }
        }
    }

    picked?.let { p ->
        FoodSheet(
            food = p.food,
            meal = meal,
            initialAmount = p.amount,
            initialUnit = p.unit,
            onDismiss = { picked = null },
            onConfirm = { l -> picked = null; add(p.food, l) },
            onEditFood = if (p.food.source == Source.QUICK) null else ({ picked = null; onEditFood(p.food) }),
        )
    }

    if (quickAdd) {
        QuickAddDialog(
            onDismiss = { quickAdd = false },
            onAdd = { food ->
                quickAdd = false
                add(food, com.ordelees.app.ui.components.Logged(meal, 1.0, food.measures().first()))
            },
        )
    }

    lookingUp?.let { code ->
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text("Looking up $code") },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } },
        )
    }

    notFound?.let { code ->
        AlertDialog(
            onDismissRequest = { notFound = null },
            title = { Text("Product not found") },
            text = { Text("No product with barcode $code yet. Add it from its label, and it'll be found next time you scan it.") },
            confirmButton = { TextButton(onClick = { notFound = null; onNewFood(code) }) { Text("Create food") } },
            dismissButton = { TextButton(onClick = { notFound = null }) { Text("Cancel") } },
        )
    }
}

private fun LazyListScope.onlineSection(state: Online, enabled: Boolean, onRetry: () -> Unit, onPick: (Food) -> Unit) {
    if (!enabled) return
    when (state) {
        Online.Idle -> Unit
        Online.Loading -> item("online-loading") {
            SectionHeader("Products · Open Food Facts")
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
        }
        is Online.Failed -> item("online-failed") {
            SectionHeader("Products · Open Food Facts")
            ListItem(
                leadingContent = { Icon(Icons.Outlined.CloudOff, null) },
                headlineContent = { Text("Couldn't search online") },
                supportingContent = { Text("Check your connection") },
                trailingContent = { TextButton(onClick = onRetry) { Text("Retry") } },
            )
        }
        is Online.Found -> if (state.foods.isNotEmpty()) {
            item("online-header") { SectionHeader("Products · Open Food Facts") }
            items(state.foods, key = { "o" + it.ref }) { f -> FoodRow(f, onClick = { onPick(f) }) }
        }
    }
}

/** A food in a list: name, brand and energy, with an optional one-tap add. */
@Composable
private fun FoodRow(food: Food, detail: String? = null, onClick: () -> Unit, onQuickAdd: (() -> Unit)? = null) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(food.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                listOfNotNull(food.brand, detail ?: energyLine(food)).joinToString(" · "),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = onQuickAdd?.let { { IconButton(onClick = it) { Icon(Icons.Filled.AddCircleOutline, "Add again") } } },
    )
}

private fun energyLine(food: Food): String {
    val (m, amount) = food.defaultAmount()
    val kcal = (food.nutrients.kcal * amount * m.factor).roundToInt()
    return "$kcal kcal · ${amountText(amount, m.label)}"
}

@Composable
private fun QuickAddDialog(onDismiss: () -> Unit, onAdd: (Food) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    val p = parseAmount(protein); val c = parseAmount(carbs); val f = parseAmount(fat)
    val k = parseAmount(kcal) ?: Nutrients.kcalFromMacros(p, c, f)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick add") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true)
                NumberField(kcal, { kcal = it }, "Calories", suffix = "kcal",
                    supportingText = if (kcal.isBlank() && k != null) "${k.roundToInt()} kcal from the macros" else null)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(protein, { protein = it }, "Protein", Modifier.weight(1f), suffix = "g")
                    NumberField(carbs, { carbs = it }, "Carbs", Modifier.weight(1f), suffix = "g")
                    NumberField(fat, { fat = it }, "Fat", Modifier.weight(1f), suffix = "g", imeAction = ImeAction.Done)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = k != null && k > 0,
                onClick = {
                    onAdd(
                        Food(
                            source = Source.QUICK, ref = System.currentTimeMillis().toString(),
                            name = name.trim().ifEmpty { "Quick add" },
                            nutrients = Nutrients(k ?: 0.0, p, c, f), perServing = "serving",
                        ),
                    )
                },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        modifier = Modifier.navigationBarsPadding(),
    )
}
