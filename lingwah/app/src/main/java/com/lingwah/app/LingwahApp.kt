package com.lingwah.app

import android.app.Application
import com.lingwah.app.data.Lingwah
import com.lingwah.app.data.Settings

class LingwahApp : Application() {
    // Created on first use, so a process started for the reminder stays cheap.
    val settings: Settings by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Settings(this) }
    val lingwah: Lingwah by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Lingwah(this, settings) }
    val speaker: Speaker by lazy(LazyThreadSafetyMode.NONE) { Speaker(this) }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
