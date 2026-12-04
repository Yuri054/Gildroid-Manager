package com.scribidib.app

import android.app.Application
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Settings

class ScribidibApp : Application() {
    // Created on first use, so a process started for the reminder stays cheap.
    val settings: Settings by lazy(LazyThreadSafetyMode.NONE) { Settings(this) }
    val journal: Journal by lazy(LazyThreadSafetyMode.NONE) { Journal(this) }

    /**
     * Until when (elapsedRealtime) leaving the app doesn't lock it, because we sent
     * the user to the camera or the photo picker and they're coming straight back.
     */
    var awayUntil = 0L

    fun leavingForAMoment() {
        awayUntil = android.os.SystemClock.elapsedRealtime() + 10 * 60 * 1000L
    }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
