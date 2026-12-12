package com.gildroid.manager.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gildroid.manager.data.AppEntry
import com.gildroid.manager.data.Task
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the app's main button does right now. */
enum class PrimaryAction { INSTALL, UPDATE, OPEN, NONE }

val AppEntry.primaryAction: PrimaryAction
    get() = when {
        hasUpdate -> PrimaryAction.UPDATE
        installed != null -> if (isSelf) PrimaryAction.NONE else PrimaryAction.OPEN
        installable -> PrimaryAction.INSTALL
        else -> PrimaryAction.NONE
    }

/** One-line status under the app's name. */
fun AppEntry.statusLine(): String {
    val inst = installed
    val rel = release
    return when (val t = task) {
        is Task.Queued -> "Waiting to download…"
        is Task.Downloading -> t.progress?.let { "Downloading… ${(it * 100).toInt()}%" } ?: "Downloading…"
        is Task.Installing -> "Installing…"
        is Task.AwaitingConfirmation -> "Waiting for you to confirm"
        is Task.Failed -> t.message
        null -> when {
            hasUpdate && inst != null && rel != null -> "Update ${inst.versionName} → ${rel.version}"
            inst != null -> "Installed · ${inst.versionName.ifEmpty { "unknown version" }}"
            rel == null -> "No release yet"
            !installable -> "Version ${rel.version} · no APK attached"
            else -> "Version ${rel.version}"
        }
    }
}

fun formatSize(context: Context, bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

fun formatDate(iso: String): String? = runCatching {
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .format(Instant.parse(iso).atZone(ZoneId.systemDefault()))
}.getOrNull()

/** Install / Update / Open, or progress with a cancel button while busy. */
@Composable
fun ActionButton(
    entry: AppEntry,
    onInstall: () -> Unit,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val t = entry.task) {
        is Task.Queued, is Task.Downloading -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                val p = (t as? Task.Downloading)?.progress
                if (p != null) {
                    CircularProgressIndicator(progress = { p }, modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                }
            }
            IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Cancel") }
        }
        // A cancel button here too, in case Android never says how the install went.
        is Task.Installing -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
            }
            IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Cancel") }
        }
        is Task.AwaitingConfirmation -> Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Cancel") }
            Button(onClick = onConfirm) { Text("Confirm") }
        }
        else -> when (entry.primaryAction) {
            PrimaryAction.UPDATE -> Button(onClick = onInstall, modifier = modifier) { Text("Update") }
            PrimaryAction.INSTALL -> FilledTonalButton(onClick = onInstall, modifier = modifier) {
                Text(if (t is Task.Failed) "Retry" else "Install")
            }
            PrimaryAction.OPEN -> OutlinedButton(onClick = onOpen, modifier = modifier) { Text("Open") }
            PrimaryAction.NONE -> Unit
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** Launch helpers that never crash if nothing can handle the intent. */
object Launch {
    fun app(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return start(context, intent)
    }

    fun uninstall(context: Context, packageName: String) =
        start(context, Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))

    fun url(context: Context, url: String) = start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    fun installPermissionSettings(context: Context) = start(
        context,
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
    )

    fun appDetails(context: Context, packageName: String) = start(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
    )

    fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
