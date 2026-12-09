package com.floe.app.player

import android.content.Context
import android.content.Intent
import android.media.MediaRouter2
import android.os.Build

/**
 * Opens Android's own "play on" panel, for headphones, speakers and other devices.
 * Returns false where the phone has no such panel.
 */
fun showOutputSwitcher(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 34) {
        if (runCatching { MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false)) return true
    }
    if (Build.VERSION.SDK_INT in 31..33) {
        // System UI's media output dialog, as Android 12 and 13 open it for media apps.
        val sent = runCatching {
            context.sendBroadcast(
                Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                    .setPackage("com.android.systemui")
                    .putExtra("package_name", context.packageName),
            )
        }.isSuccess
        if (sent) return true
    }
    if (Build.VERSION.SDK_INT >= 29) {
        val opened = runCatching {
            context.startActivity(
                Intent("com.android.settings.panel.action.MEDIA_OUTPUT")
                    .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        if (opened) return true
    }
    return runCatching {
        context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
