package com.mule.app.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mule.app.MainActivity
import com.mule.app.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The optional daily streak reminder: a notification at a time you pick, unless you've
 * already practised today. It uses an inexact alarm (a 10-minute window), which needs no
 * special permission and is kind to the battery, and it's set again after it fires, after a
 * reboot or an update and when the clock or time zone changes. Whether today is done and how
 * long the streak is come from this app's own progress provider, the one Gildroid Home reads.
 */
object StreakReminder {
    private const val PREFS = "streak_reminder"
    private const val CHANNEL_ID = "streak_reminder"
    private const val NOTIFICATION_ID = 7301
    private const val WINDOW_MS = 10 * 60 * 1000L
    private val DEFAULT_TIME: LocalTime = LocalTime.of(18, 0)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean("on", false)

    fun time(context: Context): LocalTime =
        LocalTime.ofSecondOfDay(prefs(context).getInt("time", DEFAULT_TIME.toSecondOfDay()).toLong().coerceIn(0, 86_399))

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("on", on).apply()
        sync(context)
    }

    fun setTime(context: Context, time: LocalTime) {
        prefs(context).edit().putInt("time", time.toSecondOfDay()).apply()
        sync(context)
    }

    /** Sets (or clears) the next alarm to match the settings. */
    fun sync(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        alarms.cancel(pending)
        if (!enabled(context)) return
        val at = nextTime(LocalDateTime.now(), time(context))
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setWindow(AlarmManager.RTC_WAKEUP, millis, WINDOW_MS, pending)
    }

    /** The next moment at [time] after [now]: today if it's still ahead, otherwise tomorrow. */
    fun nextTime(now: LocalDateTime, time: LocalTime): LocalDateTime {
        val today = now.toLocalDate().atTime(time)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /** The reminder's words, for a streak of [streak] days (0 for none). */
    fun message(streak: Int): String =
        if (streak > 0) "Keep your $streak-day practice streak going. A minute of playing is all it takes." else "A minute of playing is all it takes."

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, NOTIFICATION_ID,
        Intent(context, StreakReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Today's streak and whether today is done, from the progress provider; null if it can't say. */
    internal fun progress(context: Context): Pair<Int, Boolean>? = runCatching {
        context.contentResolver.query(Uri.parse("content://${context.packageName}.progress/today"), null, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            val streak = c.getColumnIndex("streak").takeIf { it >= 0 }?.let { c.getInt(it) } ?: 0
            val done = c.getColumnIndex("done_today").takeIf { it >= 0 }?.let { c.getInt(it) == 1 } ?: false
            streak to done
        }
    }.getOrNull()

    internal fun show(context: Context, streak: Int) {
        if (!canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A nudge to keep your streak going"
            },
        )
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = message(streak)
        // Gone by midnight: it's only about today.
        val untilMidnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - System.currentTimeMillis()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Time to practise")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(untilMidnight.coerceAtLeast(60_000L))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notifications were turned off in the meantime.
        }
    }
}

/** Fires at the reminder time. Stays quiet if today is already done. */
class StreakReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        Thread {
            try {
                if (StreakReminder.enabled(context)) {
                    val (streak, done) = StreakReminder.progress(context) ?: (0 to false)
                    if (!done) StreakReminder.show(context, streak)
                }
                StreakReminder.sync(context)
            } finally {
                result.finish()
            }
        }.start()
    }
}

/** Puts the reminder back after a reboot, an app update or a clock change. */
class StreakReminderRescheduler : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            -> StreakReminder.sync(context)
        }
    }
}

/** The reminder's rows for a Settings screen: the switch, the time, and a note if notifications are off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreakReminderSettings() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(StreakReminder.enabled(context)) }
    var time by remember { mutableStateOf(StreakReminder.time(context)) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(StreakReminder.canNotify(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canNotify = StreakReminder.canNotify(context) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }
    fun set(enabled: Boolean) {
        on = enabled
        StreakReminder.setEnabled(context, enabled)
        if (enabled && !canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val format = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }

    ListItem(
        modifier = Modifier.clickable { set(!on) },
        leadingContent = { Icon(Icons.Outlined.Notifications, contentDescription = null) },
        headlineContent = { Text("Remind me to practise") },
        supportingContent = { Text("Once a day, unless you've already practised. Missing a day or two in a week won't end your streak.") },
        trailingContent = { Switch(checked = on, onCheckedChange = ::set) },
    )
    if (on) {
        ListItem(
            modifier = Modifier.clickable { picking = true },
            leadingContent = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
            headlineContent = { Text("Time") },
            supportingContent = { Text(format.format(time)) },
        )
        if (!canNotify) {
            ListItem(
                modifier = Modifier.clickable {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                leadingContent = { Icon(Icons.Outlined.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                headlineContent = { Text("Notifications are off") },
                supportingContent = { Text("Tap to allow them in App info, so the reminder can show") },
            )
        }
    }

    if (picking) {
        val state = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context),
        )
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Reminder time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    time = LocalTime.of(state.hour, state.minute)
                    StreakReminder.setTime(context, time)
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        )
    }
}
