package com.gildroid.home

import android.app.Application
import android.content.ComponentCallbacks2
import com.gildroid.home.data.Apps
import com.gildroid.home.data.DailyWord
import com.gildroid.home.data.Settings
import com.gildroid.home.data.WallpaperText
import com.gildroid.home.data.Weather
import com.gildroid.home.data.Widgets

class HomeApp : Application() {
    val settings: Settings by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Settings(this) }
    val apps: Apps by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Apps(this) }
    val wallpaperText: WallpaperText by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { WallpaperText(this) }
    val dailyWord: DailyWord by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { DailyWord(this) }
    val weather: Weather by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Weather(this, settings) }

    val widgets: Widgets by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Widgets(this, settings) }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        // Start reading the app list now, while the activity is still being created.
        apps
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Not on UI_HIDDEN: that happens every time an app opens, and icons are what
        // make coming home instant. Only when the system is really short of memory.
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> apps.icons.trim(0f)
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> apps.icons.trim(0.5f)
        }
    }
}
