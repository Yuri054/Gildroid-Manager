package com.lingwah.app.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lingwah.app.MainActivity
import com.lingwah.app.R
import com.lingwah.app.LingwahApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * The daily "time to study" notification. It uses an inexact alarm (a 10-minute
 * window), which needs no special permission and is kind to the battery, and is
 * rescheduled after it fires, after a reboot and when the clock or time zone changes.
 */
object Reminder {
    private const val CHANNEL_ID = "reminder"
    private const val NOTIFICATION_ID = 1
    private const val WINDOW_MS = 10 * 60 * 1000L

    fun sync(context: Context, settings: Settings) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        alarms.cancel(pending)
        if (!settings.reminder.value) return
        val at = nextTime(LocalDateTime.now(), settings.reminderTime.value)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setWindow(AlarmManager.RTC_WAKEUP, millis, WINDOW_MS, pending)
    }

    /** The next moment at [time] after [now]: today if it's still ahead, otherwise tomorrow. */
    fun nextTime(now: LocalDateTime, time: LocalTime): LocalDateTime {
        val today = now.toLocalDate().atTime(time)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun cancelNotification(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun show(context: Context, text: String) {
        if (!canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A nudge to study, with how many cards are waiting"
            },
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Time to study")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked in the meantime.
        }
    }
}

/** Fires at the reminder time. Stays quiet if you've already studied today. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as LingwahApp
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (app.settings.reminder.value) {
                    val now = System.currentTimeMillis()
                    val lingwah = app.lingwah
                    val counts = Courses.all.map { lingwah.queue(it.code, now).counts(now) }
                    val reviews = counts.sumOf { it.review + it.learning }
                    val streak = lingwah.today.value.streak
                    if (!lingwah.studiedToday(now)) {
                        Reminder.show(
                            context,
                            when {
                                reviews == 1 -> "1 word to review, and a new lesson waiting."
                                reviews > 1 -> "$reviews words to review, and a new lesson waiting."
                                streak > 0 -> "Keep your $streak-day streak going with a quick lesson."
                                else -> "A quick lesson is waiting for you."
                            },
                        )
                    }
                }
                Reminder.sync(context, app.settings)
            } finally {
                result.finish()
            }
        }
    }
}

/** Puts the reminder back after a reboot, an app update or a clock change. */
class ReminderRescheduler : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            -> Reminder.sync(context, (context.applicationContext as LingwahApp).settings)
        }
    }
}
