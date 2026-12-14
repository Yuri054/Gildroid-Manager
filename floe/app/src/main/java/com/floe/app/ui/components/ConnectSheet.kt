@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.components

import androidx.compose.material.icons.outlined.Headphones
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.connect.ConnectBrowser
import com.floe.app.connect.ConnectProtocol
import com.floe.app.connect.ThisDevice
import com.floe.app.connect.playOn
import com.floe.app.player.showOutputSwitcher
import kotlinx.coroutines.launch

/** The icon for a kind of Floe device. */
fun connectIcon(kind: String): ImageVector = when (kind) {
    "computer" -> Icons.Outlined.Computer
    "tv" -> Icons.Outlined.Tv
    "tablet" -> Icons.Outlined.TabletAndroid
    "speaker" -> Icons.Outlined.Speaker
    else -> Icons.Outlined.PhoneAndroid
}

/**
 * Where it plays, as Spotify's Connect: this phone (and what's playing on it) at the top, then
 * the other Floe devices on the Wi-Fi to hand the music to, then Bluetooth and other speakers.
 */
@Composable
fun ConnectSheet(onDismiss: () -> Unit) {
    val app = LocalFloe.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val browser = remember { ConnectBrowser(context, ThisDevice.id(context)) }
    DisposableEffect(browser) {
        browser.start()
        onDispose { browser.stop() }
    }
    val devices by browser.devices.collectAsState()
    val state by app.player.state.collectAsState()
    val output = com.floe.app.player.rememberOutputDevice()
    var sending by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = colors.surfaceContainerHigh) {
        SheetUnderNavBar()
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Text("Connect", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // This phone: what's playing, in the accent.
            Row(
                Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainerHighest)
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("This ${ThisDevice.kind(context).let { if (it == "phone") "phone" else it }}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (!output.isPhone) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                output.name, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(colors.surfaceContainerHigh).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    state.current?.let { song ->
                        Text(
                            "${song.title} – ${song.artist}", style = MaterialTheme.typography.bodyMedium, color = colors.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Icon(connectIcon(ThisDevice.kind(context)), contentDescription = null, tint = colors.primary, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.height(8.dp))

            devices.forEach { d ->
                DeviceRow(connectIcon(d.kind), d.name, busy = sending == d.id) {
                    if (sending != null) return@DeviceRow
                    sending = d.id
                    scope.launch {
                        val problem = app.playOn(d)
                        sending = null
                        if (problem == null) { app.say("Playing on ${d.name}"); onDismiss() } else app.say(problem)
                    }
                }
            }
            // Until there are others: where they'd come from.
            if (devices.isEmpty()) {
                Row(Modifier.fillMaxWidth().alpha(0.5f).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Tv, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Your computer or TV", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Open Floe on it, on this Wi-Fi, with \"Let other devices play here\" on in its settings",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            // Bluetooth and the phone's other outputs: Android's own panel.
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainerHighest)
                    .clickable {
                        if (!showOutputSwitcher(context)) {
                            runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
                        }
                    }
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Bluetooth, contentDescription = null, modifier = Modifier.size(20.dp))
                Text("Find Bluetooth devices", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun DeviceRow(icon: ImageVector, name: String, busy: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    }
}

/** The button that opens [ConnectSheet]: Floe's devices glyph, in the accent when it's playing elsewhere. */
@Composable
fun ConnectButton(
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 24.dp,
    /** As on Spotify's mini player: playing elsewhere, that device's own icon (headphones, a car…). */
    showDevice: Boolean = false,
) {
    val app = LocalFloe.current
    val output = com.floe.app.player.rememberOutputDevice()
    androidx.compose.material3.IconButton(onClick = { app.showConnect() }, modifier = modifier) {
        Icon(
            if (showDevice && !output.isPhone) {
                if (output.kind == com.floe.app.player.OutputDevice.Kind.HEADPHONES) androidx.compose.material.icons.Icons.Outlined.Headphones
                else com.floe.app.ui.screens.outputIcon(output)
            } else FloeIcons.Devices,
            contentDescription = "Connect to a device",
            tint = if (output.isPhone) androidx.compose.material3.LocalContentColor.current else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(size),
        )
    }
}
