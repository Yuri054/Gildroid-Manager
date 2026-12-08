package com.gildroid.home.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gildroid.home.data.AppShortcut
import com.gildroid.home.data.Apps
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
private class MenuDetails(val shortcuts: List<AppShortcut>, val canUninstall: Boolean)

/**
 * An app's long-press menu: its shortcuts (when this is the default home app),
 * then home screen, hide, app info and uninstall.
 */
@Composable
fun AppMenu(
    app: LaunchableApp,
    bounds: ScreenBounds,
    settings: Settings,
    inDrawer: Boolean,
    onDismiss: () -> Unit,
) {
    val apps = LocalApps.current
    val context = LocalContext.current
    val view = LocalView.current
    val dock by settings.dock.collectAsStateWithLifecycle()
    val iconPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    val details by produceState<MenuDetails?>(null, app.key) {
        value = withContext(Dispatchers.IO) { MenuDetails(apps.shortcuts(app, iconPx), apps.canUninstall(app)) }
    }
    val drawerFavourites by settings.drawerFavourites.collectAsStateWithLifecycle()
    val docked = dock.orEmpty()
    val index = docked.indexOf(app.key)

    // Back closes just the menu (on Android 13+ the menu doesn't get the key itself).
    BackHandler(onBack = onDismiss)
    DropdownMenu(expanded = true, onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp)) {
        val shortcuts = details?.shortcuts.orEmpty()
        for (shortcut in shortcuts) {
            DropdownMenuItem(
                text = { Text(shortcut.label) },
                leadingIcon = {
                    val icon = shortcut.icon
                    if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                },
                onClick = {
                    onDismiss()
                    val rect = bounds.rect()
                    apps.startShortcut(shortcut, rect, Apps.revealOptions(view, rect))
                },
            )
        }
        if (shortcuts.isNotEmpty()) HorizontalDivider()

        if (index >= 0) {
            if (index > 0) {
                DropdownMenuItem(
                    text = { Text("Move up") },
                    leadingIcon = { Icon(Icons.Outlined.ArrowUpward, contentDescription = null) },
                    onClick = { settings.moveInDock(app.key, -1); onDismiss() },
                )
            }
            if (index < docked.lastIndex) {
                DropdownMenuItem(
                    text = { Text("Move down") },
                    leadingIcon = { Icon(Icons.Outlined.ArrowDownward, contentDescription = null) },
                    onClick = { settings.moveInDock(app.key, 1); onDismiss() },
                )
            }
            DropdownMenuItem(
                text = { Text("Remove from home screen") },
                leadingIcon = { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = null) },
                onClick = { settings.removeFromDock(app.key); onDismiss() },
            )
        } else {
            val full = docked.size >= Settings.MAX_DOCK
            DropdownMenuItem(
                text = { Text(if (full) "Home screen is full" else "Add to home screen") },
                leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                enabled = !full,
                onClick = { settings.addToDock(app.key); onDismiss() },
            )
        }
        if (inDrawer) {
            val favAt = drawerFavourites.indexOf(app.key)
            if (favAt < 0) {
                DropdownMenuItem(
                    text = { Text("Add to drawer favourites") },
                    leadingIcon = { Icon(Icons.Outlined.StarOutline, contentDescription = null) },
                    onClick = { settings.addDrawerFavourite(app.key); onDismiss() },
                )
            } else {
                if (favAt > 0) {
                    DropdownMenuItem(
                        text = { Text("Move earlier in favourites") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null) },
                        onClick = { settings.moveDrawerFavourite(app.key, -1); onDismiss() },
                    )
                }
                if (favAt < drawerFavourites.lastIndex) {
                    DropdownMenuItem(
                        text = { Text("Move later in favourites") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null) },
                        onClick = { settings.moveDrawerFavourite(app.key, 1); onDismiss() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Remove from drawer favourites") },
                    leadingIcon = { Icon(Icons.Outlined.Star, contentDescription = null) },
                    onClick = { settings.removeDrawerFavourite(app.key); onDismiss() },
                )
            }
            DropdownMenuItem(
                text = { Text("Hide") },
                leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                onClick = {
                    settings.setHidden(app.key, true)
                    settings.removeFromDock(app.key)
                    settings.removeDrawerFavourite(app.key)
                    Toast.makeText(context, "${app.label} is hidden. Show it again in Settings.", Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
            )
        }
        DropdownMenuItem(
            text = { Text("App info") },
            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
            onClick = { onDismiss(); apps.openAppInfo(app, bounds.rect()) },
        )
        if (details?.canUninstall == true) {
            DropdownMenuItem(
                text = { Text("Uninstall") },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                onClick = { onDismiss(); apps.uninstall(app) },
            )
        }
    }
}
