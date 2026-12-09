package com.floe.app.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily

// Fallback palette (deep glacier blue, like the icon) for devices without Material You.
private val LightColors = lightColorScheme(
    primary = Color(0xFF23698C), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC6E7FF), onPrimaryContainer = Color(0xFF001E2E),
    secondary = Color(0xFF4F616E), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD2E5F5), onSecondaryContainer = Color(0xFF0B1D29),
    tertiary = Color(0xFF62597C), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE8DEFF), onTertiaryContainer = Color(0xFF1E1735),
    background = Color(0xFFF6FAFE), onBackground = Color(0xFF171C20),
    surface = Color(0xFFF6FAFE), onSurface = Color(0xFF171C20),
    surfaceVariant = Color(0xFFDDE3EA), onSurfaceVariant = Color(0xFF41484D),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF0F4F8),
    surfaceContainer = Color(0xFFEAEEF2), surfaceContainerHigh = Color(0xFFE4E9ED),
    surfaceContainerHighest = Color(0xFFDFE3E7),
    outline = Color(0xFF71787E), outlineVariant = Color(0xFFC1C7CE),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FCDF6), onPrimary = Color(0xFF00344C),
    primaryContainer = Color(0xFF004C6C), onPrimaryContainer = Color(0xFFC6E7FF),
    secondary = Color(0xFFB6C9D8), onSecondary = Color(0xFF21323E),
    secondaryContainer = Color(0xFF374955), onSecondaryContainer = Color(0xFFD2E5F5),
    tertiary = Color(0xFFCCC0E9), onTertiary = Color(0xFF342B4B),
    tertiaryContainer = Color(0xFF4A4163), onTertiaryContainer = Color(0xFFE8DEFF),
    background = Color(0xFF0F1418), onBackground = Color(0xFFDFE3E7),
    surface = Color(0xFF0F1418), onSurface = Color(0xFFDFE3E7),
    surfaceVariant = Color(0xFF41484D), onSurfaceVariant = Color(0xFFC1C7CE),
    surfaceContainerLowest = Color(0xFF0A0F13), surfaceContainerLow = Color(0xFF171C20),
    surfaceContainer = Color(0xFF1B2024), surfaceContainerHigh = Color(0xFF252B2F),
    surfaceContainerHighest = Color(0xFF30353A),
    outline = Color(0xFF8B9198), outlineVariant = Color(0xFF41484D),
)

/** Serif face for the title and big headings, like the other Gildroid apps. */
val TitleFont = FontFamily.Serif

/** Material 3 theme shared by the Gildroid apps. Uses Material You dynamic colour on Android 12+. */
@Composable
fun FloeTheme(
    darkTheme: Boolean,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = remember(darkTheme, useDynamic, context) {
        when {
            useDynamic && darkTheme -> dynamicDarkColorScheme(context)
            useDynamic -> dynamicLightColorScheme(context)
            darkTheme -> DarkColors
            else -> LightColors
        }
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
