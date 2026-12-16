package com.floe.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.floe.app.FloeApp
import com.floe.app.MainActivity
import com.floe.app.R
import java.util.concurrent.TimeUnit

/** Once a day, with the setting on: looks for new releases and says what's come out. */
class ReleaseWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? FloeApp ?: return Result.success()
        if (!app.settings.releaseAlerts.value) return Result.success()
        val fresh = runCatching { app.newReleases.refresh() }.getOrElse { return Result.retry() }
        fresh.take(5).forEach { notify(app, it) }
        if (fresh.size > 5) notify(app, null, more = fresh.size)
        return Result.success()
    }

    companion object {
        private const val WORK = "new-releases"
        private const val CHANNEL = "new-releases"
        /** What MainActivity's intent carries to open What's New. */
        const val OPEN = "open-whats-new"

        /** Starts or stops the daily look, as the setting says. */
        fun schedule(context: Context, on: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!on) { work.cancelUniqueWork(WORK); return }
            val request = PeriodicWorkRequestBuilder<ReleaseWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        private fun notify(context: Context, release: NewRelease?, more: Int = 0) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            if (Build.VERSION.SDK_INT >= 26) {
                context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                    NotificationChannel(CHANNEL, "New releases", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "When an artist you follow puts something out"
                    },
                )
            }
            val open = PendingIntent.getActivity(
                context, 7,
                Intent(context, MainActivity::class.java).putExtra(OPEN, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_floe_mark)
                .setContentTitle(if (release != null) "New from ${release.artist}" else "More new releases")
                .setContentText(if (release != null) "${release.title} • ${release.type}" else "$more new releases from artists you follow")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(release?.key?.hashCode() ?: 7, n) }
        }
    }
}
