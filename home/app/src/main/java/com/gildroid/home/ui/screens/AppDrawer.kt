package com.gildroid.home.ui.screens

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings
import com.gildroid.home.data.search
import com.gildroid.home.ui.DrawerState
import com.gildroid.home.ui.components.AppMenu
import com.gildroid.home.ui.components.AppTile
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Every app, A to Z, with search at the top. It follows your finger as you swipe it
 * up, and a swipe down from the top of the list closes it.
 */
@Composable
fun AppDrawer(
    drawer: DrawerState,
    apps: List<LaunchableApp>,
    settings: Settings,
    columns: Int,
    searchKeyboard: Boolean,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(apps, query) { search(apps, query) }
    val grid = rememberLazyGridState()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val wantKeyboard by rememberUpdatedState(searchKeyboard)

    // Fully open: show the keyboard if asked. Fully shut: start fresh next time.
    LaunchedEffect(drawer) {
        snapshotFlow { drawer.progress.value }
            .distinctUntilChanged { a, b -> (a == 1f) == (b == 1f) && (a == 0f) == (b == 0f) }
            .collect { p ->
                if (p == 1f && (drawer.wantsKeyboard || wantKeyboard)) {
                    focus.requestFocus()
                    keyboard?.show()
                } else if (p == 0f) {
                    drawer.wantsKeyboard = false
                    focusManager.clearFocus()
                    keyboard?.hide()
                    query = ""
                    grid.scrollToItem(0)
                }
            }
    }

    val connection = remember(drawer) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                keyboard?.hide()
                // Part-way open: the drawer moves with the finger before the list scrolls.
                if (drawer.progress.value < 1f) {
                    drawer.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Pulling down past the top of the list starts closing the drawer.
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    drawer.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drawer.progress.value < 1f) {
                    drawer.settle(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = scheme.onSurface)
    val dragState = rememberDraggableState { drawer.dragBy(it) }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.surface.copy(alpha = 0.97f))
            .draggable(dragState, Orientation.Vertical, onDragStopped = { drawer.settle(it) })
            .statusBarsPadding(),
    ) {
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .height(56.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 12.dp).size(24.dp),
                )
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = {
                        val first = results.firstOrNull()
                        if (first != null) onOpen(first, null) else if (query.isNotBlank()) webSearch(context, query)
                    }),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text("Search apps", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                            }
                            field()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focus),
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }, modifier = Modifier.padding(end = 4.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear")
                    }
                } else {
                    IconButton(onClick = onOpenSettings, modifier = Modifier.padding(end = 4.dp)) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Home settings", tint = scheme.onSurfaceVariant)
                    }
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = grid,
            contentPadding = PaddingValues(
                start = 8.dp,
                end = 8.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp,
            ),
            modifier = Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
                .nestedScroll(connection),
        ) {
            items(results, key = { it.key }, contentType = { "app" }) { app ->
                AppTile(
                    app,
                    iconSize = 52.dp,
                    labelStyle = labelStyle,
                    onOpen = onOpen,
                    modifier = Modifier.padding(vertical = 4.dp),
                    menu = { bounds, dismiss -> AppMenu(app, bounds, settings, inDrawer = true, onDismiss = dismiss) },
                )
            }
            if (query.isNotBlank()) {
                item(key = "web", span = { GridItemSpan(maxLineSpan) }, contentType = "web") {
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (results.isEmpty()) {
                            Text(
                                "No apps match “${query.trim()}”",
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        TextButton(onClick = { webSearch(context, query) }) {
                            Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Search the web for “${query.trim()}”", modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun webSearch(context: Context, query: String) {
    val q = query.trim()
    val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(search) }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
