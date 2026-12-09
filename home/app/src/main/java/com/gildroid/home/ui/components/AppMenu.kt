package com.gildroid.home.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gildroid.home.data.AppShortcut
import com.gildroid.home.data.Apps
import com.gildroid.home.data.Favourites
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
    /** For an app in a drawer favourites group: takes it out of the group. */
    onTakeOutOfGroup: (() -> Unit)? = null,
    /** For a Gildroid app in the row along the bottom: hide it from the row, or move the row. */
    rowActions: RowActions? = null,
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
    val docked = remember(dock) { Favourites.decode(dock.orEmpty()) }
    val onHome = Favourites.contains(docked, app.key)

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

        if (onHome) {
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
            if (onTakeOutOfGroup != null) {
                DropdownMenuItem(
                    text = { Text("Take out of group") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null) },
                    onClick = { onDismiss(); onTakeOutOfGroup() },
                )
            }
            if (!Favourites.contains(drawerFavourites, app.key)) {
                DropdownMenuItem(
                    text = { Text("Add to drawer favourites") },
                    leadingIcon = { Icon(Icons.Outlined.StarOutline, contentDescription = null) },
                    onClick = { settings.addDrawerFavourite(app.key); onDismiss() },
                )
            } else {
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
        if (rowActions != null) {
            DropdownMenuItem(
                text = { Text("Move the row") },
                leadingIcon = { Icon(Icons.Outlined.SwapVert, contentDescription = null) },
                onClick = { onDismiss(); rowActions.onMoveRow() },
            )
            rowActions.onRowBack?.let { back ->
                DropdownMenuItem(
                    text = { Text("Put the row back at the bottom") },
                    leadingIcon = { Icon(Icons.Outlined.VerticalAlignBottom, contentDescription = null) },
                    onClick = { onDismiss(); back() },
                )
            }
            DropdownMenuItem(
                text = { Text("Hide from the row") },
                leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                onClick = {
                    onDismiss()
                    rowActions.onHide()
                    Toast.makeText(context, "${app.label} is off the row. Bring it back in Settings.", Toast.LENGTH_SHORT).show()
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
