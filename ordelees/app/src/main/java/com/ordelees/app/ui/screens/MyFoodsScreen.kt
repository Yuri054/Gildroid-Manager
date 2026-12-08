@file:OptIn(ExperimentalMaterial3Api::class)

package com.ordelees.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.Food
import com.ordelees.app.data.fmt
import kotlin.math.roundToInt

/** The foods you made, to change or delete. */
@Composable
fun MyFoodsScreen(app: OrdeleesApp, onBack: () -> Unit, onNew: () -> Unit, onEdit: (Food) -> Unit) {
    val version by app.ordelees.version.collectAsStateWithLifecycle()
    val foods by produceState<List<Food>?>(null, version) { value = app.ordelees.myFoods() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My foods") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onNew, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("New food") })
        },
    ) { padding ->
        val list = foods ?: return@Scaffold
        if (list.isEmpty()) {
            Text(
                "Foods you make show up here. Make one for anything you eat often, like a family recipe or a product you can't find.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(padding).padding(24.dp),
            )
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            items(list, key = { it.localId }) { f ->
                ListItem(
                    modifier = Modifier.clickable { onEdit(f) },
                    headlineContent = { Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            listOfNotNull(f.brand, "${f.nutrients.kcal.roundToInt()} kcal per ${f.perServing ?: "100 g"}").joinToString(" · "),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = f.nutrients.protein?.let { { Text("${fmt(it)} g protein", style = MaterialTheme.typography.labelMedium) } },
                )
            }
        }
    }
}
