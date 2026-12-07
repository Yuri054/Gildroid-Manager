package com.gildroid.home.data

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Whether text drawn straight on the wallpaper (the clock, icon labels) should be
 * dark, because the wallpaper is light. Follows wallpaper changes.
 */
class WallpaperText(context: Context) {
    private val manager = WallpaperManager.getInstance(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _dark = MutableStateFlow(false)
    val dark: StateFlow<Boolean> = _dark.asStateFlow()

    init {
        // Wallpaper colours arrived in Android 8.1; on 8.0 text stays light, with its shadow.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) listen()
    }

    private fun listen() {
        scope.launch {
            update(runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull())
        }
        runCatching {
            manager.addOnColorsChangedListener({ colors, which ->
                if (which and WallpaperManager.FLAG_SYSTEM != 0) update(colors)
            }, Handler(Looper.getMainLooper()))
        }
    }

    private fun update(colors: WallpaperColors?) {
        _dark.value = colors != null && supportsDarkText(colors)
    }

    private fun supportsDarkText(colors: WallpaperColors): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
        } else {
            colors.primaryColor.luminance() > 0.6f
        }
}
