package com.gildroid.home.ui.screens

import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets as WidgetsIcon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Screen
import com.gildroid.home.data.Widgets
import com.gildroid.home.ui.DrawerState
import com.gildroid.home.ui.components.AppTile
import com.gildroid.home.ui.components.HomeWidget
import com.gildroid.home.ui.components.wallpaperTextStyle
import com.gildroid.home.ui.theme.TitleFont
import kotlin.math.roundToInt

/** A screen you've added: its widget, filling the room there is, above its apps. */
@Composable
fun ExtraScreen(
    screen: Screen,
    apps: List<LaunchableApp>,
    widgets: Widgets,
    widgetInfo: AppWidgetProviderInfo?,
    drawer: DrawerState,
    darkText: Boolean,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    onAddApp: () -> Unit,
    onRemoveApp: (String) -> Unit,
    onChooseWidget: () -> Unit,
    onRemoveWidget: () -> Unit,
    onRemoveScreen: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuAt by remember { mutableStateOf<Offset?>(null) }
    val spot = remember { WidgetSpot() }
    val label = wallpaperTextStyle(MaterialTheme.typography.labelMedium.copy(fontFamily = TitleFont), darkText)

    Box(
        modifier
            .fillMaxSize()
            .onPlaced { spot.screen = it }
            .homeGestures(drawer, blocked = { false }, ignore = spot::scrollsAt, onPullDown = { expandNotifications(context) })
            .pointerInput(Unit) { detectTapGestures(onLongPress = { menuAt = it }) },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            if (screen.widget != null && widgetInfo != null) {
                HomeWidget(
                    widgets,
                    screen.widget,
                    widgetInfo,
                    onView = { spot.view = it },
                    onHold = { x, y ->
                        val outer = spot.screen
                        val inner = spot.widget
                        if (outer != null && inner != null && inner.isAttached) menuAt = outer.localPositionOf(inner, Offset(x, y))
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f).onPlaced { spot.widget = it },
                )
                Spacer(Modifier.height(16.dp))
            } else {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    if (apps.isEmpty()) {
                        Text(
                            "Long-press to add apps or a widget.",
                            style = wallpaperTextStyle(MaterialTheme.typography.bodyLarge.copy(fontFamily = TitleFont), darkText),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            apps.chunked(COLUMNS).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { app ->
                        AppTile(
                            app,
                            iconSize = 48.dp,
                            labelStyle = label,
                            onOpen = onOpen,
                            modifier = Modifier.weight(1f),
                            menu = { _, dismiss ->
                                DropdownMenu(expanded = true, onDismissRequest = dismiss, shape = RoundedCornerShape(20.dp)) {
                                    DropdownMenuItem(
                                        text = { Text("Remove from this screen") },
                                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                        onClick = { dismiss(); onRemoveApp(app.key) },
                                    )
                                }
                            },
                        )
                    }
                    repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        val at = menuAt
        if (at != null) {
            BackHandler { menuAt = null }
            Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }) {
                DropdownMenu(expanded = true, onDismissRequest = { menuAt = null }, shape = RoundedCornerShape(20.dp)) {
                    @Composable
                    fun item(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, action: () -> Unit) {
                        DropdownMenuItem(
                            text = { Text(text) },
                            leadingIcon = { Icon(icon, contentDescription = null) },
                            onClick = { menuAt = null; action() },
                        )
                    }
                    val shown = screen.widget != null && widgetInfo != null
                    if (screen.apps.size < Screen.MAX_APPS) item("Add an app", Icons.Outlined.Add, onAddApp)
                    item(if (shown) "Change widget" else "Add a widget", Icons.Outlined.WidgetsIcon, onChooseWidget)
                    if (shown) item("Remove widget", Icons.Outlined.Delete, onRemoveWidget)
                    item("Remove this screen", Icons.Outlined.Delete, onRemoveScreen)
                    item("Home settings", Icons.Outlined.Settings, onOpenSettings)
                }
            }
        }
    }
}

private const val COLUMNS = 4
