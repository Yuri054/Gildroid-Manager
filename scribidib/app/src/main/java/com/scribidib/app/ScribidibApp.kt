package com.scribidib.app

import android.app.Application
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Settings

class ScribidibApp : Application() {
    // Created on first use, so a process started for the reminder stays cheap.
    val settings: Settings by lazy(LazyThreadSafetyMode.NONE) { Settings(this) }
    val journal: Journal by lazy(LazyThreadSafetyMode.NONE) { Journal(this) }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
