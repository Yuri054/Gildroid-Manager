package com.floe.app.player

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/** Where the music is coming out: the phone itself, headphones, a car, or another speaker. */
data class OutputDevice(val kind: Kind, val name: String, val bluetooth: Boolean = false) {
    enum class Kind { PHONE, HEADPHONES, CAR, SPEAKER }

    val isPhone get() = kind == Kind.PHONE

    companion object {
        val PHONE = OutputDevice(Kind.PHONE, "This phone")

        // Names car stereos give themselves over Bluetooth. A guess, since Android only says
        // "Bluetooth" (telling a car apart needs a permission Floe doesn't ask for).
        private val carWords = listOf(
            "car", "vehicle", "sync", "uconnect", "mylink", "entune", "intellilink", "mbux", "comand",
            "idrive", "mmi", "carplay", "infotainment", "head unit",
            "toyota", "lexus", "honda", "acura", "ford", "lincoln", "chevrolet", "chevy", "gmc", "buick", "cadillac",
            "dodge", "jeep", "chrysler", "nissan", "infiniti", "mazda", "subaru", "kia", "hyundai", "genesis",
            "volkswagen", "vw", "audi", "bmw", "mercedes", "porsche", "volvo", "tesla", "mitsubishi", "skoda",
            "peugeot", "renault", "citroen", "fiat", "opel", "vauxhall", "suzuki", "polestar", "rivian",
        )

        fun looksLikeCar(name: String): Boolean {
            val n = " ${name.lowercase()} "
            return carWords.any { w -> if (w.length <= 4) Regex("\\b${Regex.escape(w.trim())}\\b").containsMatchIn(n) else n.contains(w) }
        }

        /** Where media plays right now, as best Android can tell. */
        fun current(context: Context): OutputDevice {
            val audio = context.getSystemService(AudioManager::class.java) ?: return PHONE
            val inCar = context.getSystemService(UiModeManager::class.java)?.currentModeType == Configuration.UI_MODE_TYPE_CAR
            val routed: List<AudioDeviceInfo> = if (Build.VERSION.SDK_INT >= 33) {
                runCatching {
                    audio.getAudioDevicesForAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                    )
                }.getOrDefault(emptyList())
            } else emptyList()
            // Without the routed device (before Android 13), the one Android would pick: Bluetooth, then wired, then the speaker.
            val device = routed.firstOrNull() ?: audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).maxByOrNull { rank(it.type) }
            val out = device?.let { describe(it) } ?: PHONE
            return if (inCar && !out.isPhone) out.copy(kind = Kind.CAR) else out
        }

        private fun rank(type: Int): Int = when (type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE headset */, 27 /* BLE speaker */ -> 4
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET -> 3
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_AUX_LINE, AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL -> 2
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 1
            else -> 0
        }

        private fun describe(d: AudioDeviceInfo): OutputDevice {
            val name = d.productName?.toString()?.trim().orEmpty()
            return when (d.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_TELEPHONY -> PHONE
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> OutputDevice(Kind.HEADPHONES, "Headphones")
                AudioDeviceInfo.TYPE_USB_HEADSET -> OutputDevice(Kind.HEADPHONES, name.ifEmpty { "USB headphones" })
                AudioDeviceInfo.TYPE_BUS -> OutputDevice(Kind.CAR, name.ifEmpty { "Car" })
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, 26 /* BLE headset */ -> when {
                    looksLikeCar(name) -> OutputDevice(Kind.CAR, name, bluetooth = true)
                    else -> OutputDevice(Kind.HEADPHONES, name.ifEmpty { "Bluetooth" }, bluetooth = true)
                }
                27 /* BLE speaker */ ->
                    OutputDevice(if (looksLikeCar(name)) Kind.CAR else Kind.SPEAKER, name.ifEmpty { "Speaker" }, bluetooth = true)
                AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_DOCK ->
                    if (looksLikeCar(name)) OutputDevice(Kind.CAR, name) else OutputDevice(Kind.SPEAKER, name.ifEmpty { "Speaker" })
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_AUX_LINE, AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL ->
                    if (looksLikeCar(name)) OutputDevice(Kind.CAR, name) else OutputDevice(Kind.SPEAKER, name.ifEmpty { "Speaker" })
                else -> PHONE
            }
        }
    }
}

/** Where the music is coming out, kept up to date as headphones, cars and speakers come and go. */
@Composable
fun rememberOutputDevice(): OutputDevice {
    val context = LocalContext.current
    var device by remember { mutableStateOf(OutputDevice.current(context)) }
    DisposableEffect(context) {
        val audio = context.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) { device = OutputDevice.current(context) }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) { device = OutputDevice.current(context) }
        }
        audio?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { audio?.unregisterAudioDeviceCallback(callback) }
    }
    // Switching between devices that are both connected doesn't add or remove one, so look again now and then.
    LaunchedEffect(context) {
        while (true) {
            delay(3_000)
            device = OutputDevice.current(context)
        }
    }
    return device
}
