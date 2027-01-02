package com.gildroid.home

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gildroid.home.data.ThemeMode
import com.gildroid.home.ui.HomeUi
import com.gildroid.home.ui.Reset
import com.gildroid.home.ui.theme.HomeTheme
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : ComponentActivity() {
    private val resets = MutableSharedFlow<Reset>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Fully transparent bars over the wallpaper; their icons follow it (see HomeUi).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        val app = application as HomeApp
        val settings = app.settings

        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            HomeTheme(darkTheme = dark, dynamicColor = dynamicColor) {
                HomeUi(app, dark, resets)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The home button: close the drawer or settings. Animated if you're already
        // looking at them, at once if you're coming back from an app.
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            val alreadyHere = hasWindowFocus()
            resets.tryEmit(if (alreadyHere) Reset.ANIMATED else Reset.INSTANT)
        }
    }

    override fun onStart() {
        super.onStart()
        // The widget's updates come only while home is in sight. Fails on a few phones
        // when a widget's app is mid-update; the widget then catches up next time.
        runCatching { (application as HomeApp).widgets.host.startListening() }
    }

    @Deprecated("The widget setup screen can only be started for a result this way.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        (application as HomeApp).widgets.onResult(this, requestCode, resultCode)
    }

    override fun onStop() {
        super.onStop()
        runCatching { (application as HomeApp).widgets.host.stopListening() }
        // Opened an app from the drawer: come back to the home screen, not the drawer.
        if (!isChangingConfigurations) resets.tryEmit(Reset.INSTANT)
    }
}
