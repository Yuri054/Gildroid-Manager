package com.gildroid.manager

import android.app.Application
import com.gildroid.manager.data.AppRepository
import com.gildroid.manager.data.Settings

class GildroidApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }

    // Created on first use, so a process started for a broadcast or job stays cheap.
    val settings: Settings by lazy(LazyThreadSafetyMode.NONE) { Settings(this) }
    val repository: AppRepository by lazy(LazyThreadSafetyMode.NONE) { AppRepository(this, settings) }
}
