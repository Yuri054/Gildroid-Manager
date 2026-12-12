package com.gildroid.manager.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.IntentCompat
import com.gildroid.manager.GildroidApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Installs APKs with Android's PackageInstaller. The download is streamed straight
 * into the install session, so no copy of the APK is kept on disk. On Android 12+,
 * updates to apps that this manager installed don't need the user to confirm.
 */
class Installer(private val context: Context, private val userAgent: String) {
    private val packageInstaller: PackageInstaller get() = context.packageManager.packageInstaller

    /** Whether the user allowed this app to install apps ("Install unknown apps"). */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Downloads [release] into a new session and commits it. The result arrives at
     * [InstallResultReceiver]. Returns the session id. Cancelling the coroutine
     * abandons the session.
     */
    suspend fun downloadAndCommit(
        app: CatalogApp,
        release: Release,
        onProgress: (Float?) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val url = release.apkUrl ?: throw IOException("This release has no APK to install")
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            if (release.apkSize > 0) setSize(release.apkSize)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
            }
        }
        val sessionId = packageInstaller.createSession(params)
        try {
            packageInstaller.openSession(sessionId).use { session ->
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    useCaches = false
                    setRequestProperty("User-Agent", userAgent)
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) throw IOException("The download failed (HTTP $code)")
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize.takeIf { it > 0 }
                    onProgress(if (total != null) 0f else null)
                    var done = 0L
                    session.openWrite("base.apk", 0, total ?: -1).use { out ->
                        conn.inputStream.use { input ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            var lastPercent = -1
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                done += n
                                if (total != null) {
                                    // Report whole percents only, so the UI recomposes at most 100 times.
                                    val percent = (done * 100 / total).toInt()
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        onProgress(done.toFloat() / total)
                                        session.setStagingProgress(done.toFloat() / total)
                                    }
                                }
                            }
                        }
                        session.fsync(out)
                    }
                    if (total != null && done != total) throw IOException("The download didn't finish. Please try again.")
                } finally {
                    conn.disconnect()
                }
                ensureActive()
                session.commit(resultSender(app.id, sessionId))
            }
            sessionId
        } catch (e: Throwable) {
            runCatching { packageInstaller.abandonSession(sessionId) }
            throw e
        }
    }

    /** Gives up on a committed session that is still waiting for the user. */
    fun abandon(sessionId: Int) {
        runCatching { packageInstaller.abandonSession(sessionId) }
    }

    /** Calls [finished] whenever one of this app's install sessions ends, on the main thread. */
    fun watchSessions(finished: (sessionId: Int, success: Boolean) -> Unit) {
        packageInstaller.registerSessionCallback(
            object : PackageInstaller.SessionCallback() {
                override fun onCreated(sessionId: Int) = Unit
                override fun onBadgingChanged(sessionId: Int) = Unit
                override fun onActiveChanged(sessionId: Int, active: Boolean) = Unit
                override fun onProgressChanged(sessionId: Int, progress: Float) = Unit
                override fun onFinished(sessionId: Int, success: Boolean) = finished(sessionId, success)
            },
            android.os.Handler(android.os.Looper.getMainLooper()),
        )
    }

    /** Drops sessions left over from an earlier run of the app. */
    fun abandonStaleSessions() {
        runCatching { packageInstaller.mySessions.forEach { abandon(it.sessionId) } }
    }

    private fun resultSender(appId: String, sessionId: Int): IntentSender {
        val intent = Intent(context, InstallResultReceiver::class.java)
            .setAction(ACTION_INSTALL_RESULT)
            .putExtra(EXTRA_APP_ID, appId)
        // The system adds the result to the intent, so it must be mutable.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(context, sessionId, intent, flags).intentSender
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.gildroid.manager.INSTALL_RESULT"
        const val EXTRA_APP_ID = "app_id"
        private const val BUFFER_SIZE = 128 * 1024

        fun describeFailure(status: Int, message: String?): String = when {
            status == PackageInstaller.STATUS_FAILURE_ABORTED -> "Installation cancelled"
            status == PackageInstaller.STATUS_FAILURE_CONFLICT ||
                message?.contains("UPDATE_INCOMPATIBLE") == true ->
                "This version is signed with a different key than the installed app. " +
                    "Uninstall the app, then install it again."
            status == PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space to install"
            status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This app isn't compatible with your device"
            status == PackageInstaller.STATUS_FAILURE_INVALID -> "The downloaded file isn't a valid app"
            status == PackageInstaller.STATUS_FAILURE_BLOCKED -> "Installation was blocked on this device"
            else -> "Installation failed" + (message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
        }
    }
}

/** Receives install results and confirmation requests from PackageInstaller. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Installer.ACTION_INSTALL_RESULT) return
        val appId = intent.getStringExtra(Installer.EXTRA_APP_ID) ?: return
        val repository = (context.applicationContext as GildroidApp).repository
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm != null) repository.onConfirmationNeeded(appId, sessionId, confirm)
                else repository.onInstallResult(appId, PackageInstaller.STATUS_FAILURE, null)
            }
            else -> repository.onInstallResult(appId, status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}
