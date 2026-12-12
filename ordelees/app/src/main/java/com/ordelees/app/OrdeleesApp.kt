package com.ordelees.app

import android.app.Application
import com.ordelees.app.data.Food
import com.ordelees.app.data.Ordelees
import com.ordelees.app.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

class OrdeleesApp : Application() {
    val settings: Settings by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Settings(this) }
    val ordelees: Ordelees by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Ordelees(this, settings) }

    /** Work that outlives a screen, like finishing the Strava sign-in. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Handed between screens: a barcode just scanned, a food just made, a food to copy into the editor. */
    var scannedBarcode: String? = null
    var madeFood: Food? = null
    var foodToEdit: Food? = null

    /** A message for the next screen to show, like the Strava sign-in's result. */
    val message = MutableStateFlow<String?>(null)

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        // The daily reminder's alarm, in case it was lost (after a force stop, say).
        runCatching { com.ordelees.app.reminder.StreakReminder.sync(this) }
    }
}
