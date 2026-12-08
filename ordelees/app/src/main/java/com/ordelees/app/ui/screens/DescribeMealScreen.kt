@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ordelees.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.Gemini
import com.ordelees.app.data.GeminiAccount
import com.ordelees.app.data.GuessItem
import com.ordelees.app.data.Meal
import com.ordelees.app.data.MealPhoto
import com.ordelees.app.data.Nutrients
import com.ordelees.app.data.fmt
import com.ordelees.app.data.parseAmount
import com.ordelees.app.ui.components.NumberField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

/** One food from Gemini's answer, as the user is editing it. Numbers are text so any of them can be cleared. */
data class Draft(
    val name: String,
    val portion: String,
    val grams: String,
    val kcal: String,
    val protein: String,
    val carbs: String,
    val fat: String,
    /** Kept from Gemini's answer, scaled along with the calories when those change. */
    val fiber: Double? = null,
    val sugar: Double? = null,
    val sodium: Double? = null,
    /** The calories [fiber], [sugar] and [sodium] belong to. */
    val baseKcal: Double? = null,
) {
    val kcalValue: Double? get() = parseAmount(kcal) ?: Nutrients.kcalFromMacros(parseAmount(protein), parseAmount(carbs), parseAmount(fat))
    val valid: Boolean get() = name.isNotBlank() && (kcalValue ?: -1.0) >= 0

    fun toItem(): GuessItem {
        val k = kcalValue ?: 0.0
        val ratio = if (baseKcal != null && baseKcal > 0) k / baseKcal else 1.0
        return GuessItem(
            name = name.trim(),
            portion = portion.trim().ifEmpty { "serving" },
            grams = parseAmount(grams),
            nutrients = Nutrients(
                kcal = k,
                protein = parseAmount(protein), carbs = parseAmount(carbs), fat = parseAmount(fat),
                fiber = fiber?.times(ratio), sugar = sugar?.times(ratio), sodium = sodium?.times(ratio),
            ),
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name); put("portion", portion); put("grams", grams); put("kcal", kcal)
        put("protein", protein); put("carbs", carbs); put("fat", fat)
        fiber?.let { put("fiber", it) }; sugar?.let { put("sugar", it) }
        sodium?.let { put("sodium", it) }; baseKcal?.let { put("baseKcal", it) }
    }

    companion object {
        val EMPTY = Draft("", "1 serving", "", "", "", "", "")

        fun of(item: GuessItem) = Draft(
            name = item.name,
            portion = item.portion,
            grams = item.grams?.roundToInt()?.toString() ?: "",
            kcal = item.nutrients.kcal.roundToInt().toString(),
            protein = item.nutrients.protein?.let { fmt(it) } ?: "",
            carbs = item.nutrients.carbs?.let { fmt(it) } ?: "",
            fat = item.nutrients.fat?.let { fmt(it) } ?: "",
            fiber = item.nutrients.fiber, sugar = item.nutrients.sugar, sodium = item.nutrients.sodium,
            baseKcal = item.nutrients.kcal,
        )

        fun fromJson(o: JSONObject) = Draft(
            o.optString("name"), o.optString("portion"), o.optString("grams"), o.optString("kcal"),
            o.optString("protein"), o.optString("carbs"), o.optString("fat"),
            o.optDouble("fiber").takeIf { !it.isNaN() }, o.optDouble("sugar").takeIf { !it.isNaN() },
            o.optDouble("sodium").takeIf { !it.isNaN() }, o.optDouble("baseKcal").takeIf { !it.isNaN() },
        )
    }
}

private val DraftsSaver = listSaver<MutableList<Draft>, String>(
    save = { list -> listOf(JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()) },
    restore = { saved ->
        val arr = JSONArray(saved.first())
        mutableStateListOf<Draft>().apply { for (i in 0 until arr.length()) add(Draft.fromJson(arr.getJSONObject(i))) }
    },
)

/**
 * Describe a meal or take a photo of it; Gemini lists the foods with their energy and
 * macros, and the user checks and edits them before they go in the diary.
 */
@Composable
fun DescribeMealScreen(app: OrdeleesApp, day: Long, meal: Meal, onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val gemini by app.settings.gemini.collectAsStateWithLifecycle()

    var description by rememberSaveable { mutableStateOf("") }
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var preparing by rememberSaveable { mutableStateOf(false) }
    var estimating by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    var estimated by rememberSaveable { mutableStateOf(false) }
    val drafts = rememberSaveable(saver = DraftsSaver) { mutableStateListOf() }
    var chosenMeal by rememberSaveable { mutableStateOf(meal) }
    var setup by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun usePhoto(uri: Uri) {
        preparing = true
        error = null
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { MealPhoto.prepare(context, uri) } }
            preparing = false
            r.onSuccess { photoPath = it.absolutePath }.onFailure { error = "Couldn't use that photo (${it.message})" }
        }
    }

    val captureUri = remember {
        FileProvider.getUriForFile(context, context.packageName + ".files", MealPhoto.captureFile(context))
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) usePhoto(captureUri)
    }
    fun launchCamera() {
        runCatching { takePicture.launch(captureUri) }.onFailure { error = "No camera app to take a photo with" }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else error = "Ordelees needs the camera to take a photo. You can choose one from your gallery instead."
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) usePhoto(uri)
    }

    fun estimate() {
        if (!gemini.configured) { setup = true; return }
        focus.clearFocus()
        estimating = true
        error = null
        scope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val jpeg = photoPath?.let { File(it).takeIf(File::exists)?.readBytes() }
                    Gemini.estimate(gemini.apiKey, gemini.model, description, jpeg)
                }
            }
            estimating = false
            r.onSuccess { guess ->
                drafts.clear()
                drafts.addAll(guess.items.map(Draft::of))
                note = guess.note
                estimated = true
                if (guess.items.isEmpty() && guess.note == null) error = "Gemini didn't find any food. Try describing it."
            }.onFailure { error = Gemini.errorMessage(it) }
        }
    }

    val canEstimate = (description.isNotBlank() || photoPath != null) && !estimating && !preparing
    val ready = drafts.isNotEmpty() && drafts.all { it.valid }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Describe a meal") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        bottomBar = {
            if (drafts.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        val items = drafts.map { it.toItem() }
                        val total = items.fold(Nutrients.ZERO) { a, b -> a + b.nutrients }
                        Text(
                            "${total.kcal.roundToInt()} kcal · P ${fmt(total.protein ?: 0.0)} g · C ${fmt(total.carbs ?: 0.0)} g · F ${fmt(total.fat ?: 0.0)} g",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Meal.entries.forEach { m ->
                                FilterChip(selected = chosenMeal == m, onClick = { chosenMeal = m }, label = { Text(m.label) })
                            }
                        }
                        Button(
                            enabled = ready && !saving,
                            onClick = {
                                saving = true
                                scope.launch {
                                    val stamp = System.currentTimeMillis()
                                    drafts.map { it.toItem() }.forEachIndexed { i, item ->
                                        val food = item.toFood(stamp, i)
                                        app.ordelees.log(day, chosenMeal, food, 1.0, food.measures().first())
                                    }
                                    val n = drafts.size
                                    app.message.value = "Added ${if (n == 1) "1 food" else "$n foods"} to ${chosenMeal.label.lowercase()}"
                                    photoPath?.let { File(it).delete() }
                                    onDone()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Add to diary" },
                        ) { Text("Add ${if (drafts.size == 1) "1 food" else "${drafts.size} foods"} to ${chosenMeal.label.lowercase()}") }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!gemini.configured) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Add a Gemini API key", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Ordelees asks Google's Gemini to work out what's in your meal, using an API key of your own. Google gives keys away free, with a daily limit.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(onClick = { setup = true }) { Text("Set up Gemini") }
                    }
                }
            }

            // The photo, or buttons to get one.
            val path = photoPath
            if (path != null) {
                val bitmap by produceState<android.graphics.Bitmap?>(null, path) {
                    value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
                }
                Box(Modifier.fillMaxWidth()) {
                    bitmap?.let {
                        Image(
                            it.asImageBitmap(), "Meal photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)),
                        )
                    }
                    FilledIconButton(
                        onClick = { File(path).delete(); photoPath = null },
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), contentColor = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    ) { Icon(Icons.Filled.Close, "Remove photo") }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !preparing,
                        onClick = {
                            error = null
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera()
                            else cameraPermission.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Take photo")
                    }
                    OutlinedButton(
                        enabled = !preparing,
                        onClick = { error = null; pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Gallery")
                    }
                }
                if (preparing) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(if (photoPath != null) "Anything to add? (optional)" else "What did you eat?") },
                placeholder = { Text("Two scrambled eggs, a slice of buttered toast and a latte") },
                minLines = 2,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = ::estimate,
                enabled = canEstimate,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Estimate" },
            ) {
                if (estimating) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.size(8.dp))
                    Text("Estimating…")
                } else {
                    Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp))
                    Text(if (estimated) "Estimate again" else "Estimate")
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

            if (estimated || drafts.isNotEmpty()) {
                HorizontalDivider()
                note?.let {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (drafts.isNotEmpty()) {
                    Text(
                        "Estimates by Gemini. Check them and change anything that's off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                drafts.forEachIndexed { i, d ->
                    DraftCard(d, onChange = { drafts[i] = it }, onDelete = { drafts.removeAt(i) })
                }
                TextButton(onClick = { drafts.add(Draft.EMPTY) }) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Add a food")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (setup) {
        GeminiSetupDialog(gemini, onDismiss = { setup = false }) { g ->
            setup = false
            app.settings.setGemini(g)
        }
    }
}

@Composable
private fun DraftCard(d: Draft, onChange: (Draft) -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    d.name, { onChange(d.copy(name = it)) }, label = { Text("Food") }, singleLine = true,
                    isError = d.name.isBlank(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Remove ${d.name}") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(d.portion, { onChange(d.copy(portion = it)) }, label = { Text("Portion") }, singleLine = true, modifier = Modifier.weight(1.4f))
                NumberField(d.grams, { onChange(d.copy(grams = it)) }, "Weight", Modifier.weight(1f), suffix = "g")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    d.kcal, { onChange(d.copy(kcal = it)) }, "Calories", Modifier.weight(1f), suffix = "kcal",
                    isError = d.kcalValue == null,
                )
                NumberField(d.protein, { onChange(d.copy(protein = it)) }, "Protein", Modifier.weight(1f), suffix = "g")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(d.carbs, { onChange(d.copy(carbs = it)) }, "Carbs", Modifier.weight(1f), suffix = "g")
                NumberField(d.fat, { onChange(d.copy(fat = it)) }, "Fat", Modifier.weight(1f), suffix = "g")
            }
        }
    }
}

/** Asks for the user's Gemini API key, and the model if they want another. */
@Composable
fun GeminiSetupDialog(account: GeminiAccount, onDismiss: () -> Unit, onSave: (GeminiAccount) -> Unit) {
    val context = LocalContext.current
    var key by rememberSaveable { mutableStateOf(account.apiKey) }
    var model by rememberSaveable { mutableStateOf(account.model) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gemini") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "To estimate meals from a photo or a description, Ordelees uses Google's Gemini with an API key of your own:\n\n" +
                        "1. Open Google AI Studio and sign in.\n" +
                        "2. Create an API key and copy it here.\n\n" +
                        "Photos and descriptions you send go to Google with your key. Nothing else does.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Gemini.KEY_PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("Open Google AI Studio") }
                OutlinedTextField(
                    key, { key = it.trim() }, label = { Text("API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    model, { model = it.trim() }, label = { Text("Model") }, singleLine = true,
                    supportingText = { Text("Leave as $DEFAULT for Google's current Flash model") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = key.length >= 20,
                onClick = { onSave(GeminiAccount(key, model.ifBlank { Gemini.DEFAULT_MODEL })) },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (account.configured) TextButton(onClick = { onSave(GeminiAccount(model = account.model)) }) { Text("Remove key") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private const val DEFAULT = Gemini.DEFAULT_MODEL
