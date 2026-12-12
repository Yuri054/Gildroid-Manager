package com.mule.app

import android.app.Application
import com.mule.app.audio.LowPitchDetector
import com.mule.app.audio.Metronome
import com.mule.app.audio.Mic
import com.mule.app.data.Riffs
import com.mule.app.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MuleApp : Application() {
    // Created on first use, so a process started for the progress provider stays cheap.
    val settings: Settings by lazy(LazyThreadSafetyMode.NONE) { Settings(this) }
    val riffs: Riffs by lazy(LazyThreadSafetyMode.NONE) { Riffs(this) }
    val mic: Mic by lazy(LazyThreadSafetyMode.NONE) {
        Mic(
            this,
            a4 = { settings.a4.value.toDouble() },
            deep = { LowPitchDetector.needed(settings.tuning.value.strings.minOrNull()) },
        )
    }
    val metronome: Metronome by lazy(LazyThreadSafetyMode.NONE) {
        Metronome().apply {
            bpm = settings.bpm.value
            beatsPerBar = settings.beatsPerBar.value
            onStopped = { ms -> scope.launch { riffs.practised(ms / 1000) } }
        }
    }

    /** For work that has to finish even if the screen that started it goes away, like saving a recording. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        // The daily reminder's alarm, in case it was lost (after a force stop, say).
        runCatching { com.mule.app.reminder.StreakReminder.sync(this) }
    }
}
