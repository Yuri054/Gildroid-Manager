package com.scribidib.app

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher

/**
 * The app lock: fingerprint, face or the device's PIN/pattern/password, using the
 * platform's own prompt (no extra libraries). Android 8.x uses the device credential
 * screen, which is all it offers.
 */
class Lock(private val activity: ComponentActivity, private val onUnlocked: () -> Unit) {
    @Suppress("DEPRECATION")
    private val legacy: ActivityResultLauncher<Unit> = activity.registerForActivityResult(
        object : androidx.activity.result.contract.ActivityResultContract<Unit, Boolean>() {
            override fun createIntent(context: Context, input: Unit) =
                context.getSystemService(KeyguardManager::class.java)
                    .createConfirmDeviceCredentialIntent("Unlock Scribidib", null)
            override fun parseResult(resultCode: Int, intent: android.content.Intent?) =
                resultCode == android.app.Activity.RESULT_OK
        },
    ) { ok -> if (ok) onUnlocked() }

    private var signal: CancellationSignal? = null

    /** Shows the system unlock prompt. */
    fun prompt() {
        if (!isAvailable(activity)) {
            onUnlocked() // the screen lock was removed; nothing to check against
            return
        }
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> biometric()
            else -> legacy.launch(Unit)
        }
    }

    @Suppress("DEPRECATION")
    private fun biometric() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val builder = BiometricPrompt.Builder(activity)
            .setTitle("Unlock Scribidib")
            .setSubtitle("Your journal is locked")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        } else {
            builder.setDeviceCredentialAllowed(true)
        }
        signal?.cancel()
        val cancel = CancellationSignal().also { signal = it }
        builder.build().authenticate(
            cancel,
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onUnlocked()
                }
            },
        )
    }

    companion object {
        /** The lock needs a screen lock (PIN, pattern or password) on the device. */
        fun isAvailable(context: Context): Boolean =
            context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
    }
}
