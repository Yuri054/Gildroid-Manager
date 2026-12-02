package com.gildroid.manager.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gildroid.manager.GildroidApp
import com.gildroid.manager.MainActivity
import com.gildroid.manager.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Checks for updates about twice a day and posts a notification when there are any. */
class UpdateCheckJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as GildroidApp
        if (!app.settings.backgroundChecks.value) return false
        job = scope.launch {
            val ok = runCatching {
                val updates = app.repository.checkForUpdates()
                notifyUpdates(this@UpdateCheckJob, app.settings, updates)
            }.isSuccess
            jobFinished(params, !ok)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        return true
    }

    companion object {
        private const val JOB_ID = 1001
        private const val CHANNEL_ID = "updates"
        private const val NOTIFICATION_ID = 1
        private const val INTERVAL_MS = 12 * 60 * 60 * 1000L

        /**
         * Schedules or cancels the periodic check to match the user's setting.
         * Never throws: a missed background check must not take the app down.
         */
        fun sync(context: Context, enabled: Boolean) {
            runCatching { schedule(context, enabled) }
                .onFailure { Log.w("UpdateCheckJob", "Couldn't schedule the update check", it) }
        }

        private fun schedule(context: Context, enabled: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!enabled) {
                scheduler.cancel(JOB_ID)
                return
            }
            if (scheduler.getPendingJob(JOB_ID) != null) return
            val info = JobInfo.Builder(JOB_ID, ComponentName(context, UpdateCheckJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPeriodic(INTERVAL_MS, INTERVAL_MS / 4)
                .setPersisted(true)
                .build()
            scheduler.schedule(info)
        }

        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

        fun clearNotification(context: Context) {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }

        internal fun notifyUpdates(context: Context, settings: Settings, updates: List<AppEntry>) {
            val keys = updates.mapNotNull { e -> e.release?.let { "${e.app.id}@${it.version}" } }.toSet()
            val fresh = keys - settings.notifiedUpdates
            // Forget versions that are no longer pending, so the set stays small.
            settings.notifiedUpdates = keys
            if (fresh.isEmpty() || !canNotify(context)) return

            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "When new versions of your Gildroid apps are available"
                },
            )
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val title = if (updates.size == 1) "Update available" else "${updates.size} updates available"
            val text = updates.joinToString { "${it.app.name} ${it.release?.version}" }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Permission revoked in the meantime.
            }
        }
    }
}
