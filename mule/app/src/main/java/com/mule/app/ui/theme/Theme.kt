package com.mule.app.ui.theme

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

// Fallback palette (warm tobacco brown, like the icon) for devices without Material You.
private val LightColors = lightColorScheme(
    primary = Color(0xFF8C4A1F), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBC9), onPrimaryContainer = Color(0xFF341000),
    secondary = Color(0xFF765749), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCD), onSecondaryContainer = Color(0xFF2B160B),
    tertiary = Color(0xFF635F30), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEAE3A9), onTertiaryContainer = Color(0xFF1E1C00),
    background = Color(0xFFFFF8F5), onBackground = Color(0xFF221A15),
    surface = Color(0xFFFFF8F5), onSurface = Color(0xFF221A15),
    surfaceVariant = Color(0xFFF4DED4), onSurfaceVariant = Color(0xFF52443C),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFEF1EA),
    surfaceContainer = Color(0xFFF8EBE4), surfaceContainerHigh = Color(0xFFF3E5DE),
    surfaceContainerHighest = Color(0xFFEDE0D9),
    outline = Color(0xFF85746B), outlineVariant = Color(0xFFD7C2B8),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB68D), onPrimary = Color(0xFF532200),
    primaryContainer = Color(0xFF6F3409), onPrimaryContainer = Color(0xFFFFDBC9),
    secondary = Color(0xFFE6BEAD), onSecondary = Color(0xFF442A1E),
    secondaryContainer = Color(0xFF5C4033), onSecondaryContainer = Color(0xFFFFDBCD),
    tertiary = Color(0xFFCEC78F), onTertiary = Color(0xFF343106),
    tertiaryContainer = Color(0xFF4B471B), onTertiaryContainer = Color(0xFFEAE3A9),
    background = Color(0xFF1A120D), onBackground = Color(0xFFF0DFD7),
    surface = Color(0xFF1A120D), onSurface = Color(0xFFF0DFD7),
    surfaceVariant = Color(0xFF52443C), onSurfaceVariant = Color(0xFFD7C2B8),
    surfaceContainerLowest = Color(0xFF140C08), surfaceContainerLow = Color(0xFF221A15),
    surfaceContainer = Color(0xFF271E19), surfaceContainerHigh = Color(0xFF322823),
    surfaceContainerHighest = Color(0xFF3D332D),
    outline = Color(0xFFA08D84), outlineVariant = Color(0xFF52443C),
)

/** Serif face for the title and the big note names, like the other Gildroid apps. */
val TitleFont = FontFamily.Serif

/** "In tune" green, the same in light and dark. */
val InTune = Color(0xFF4CAF50)

/** Material 3 theme shared by the Gildroid apps. Uses Material You dynamic colour on Android 12+. */
@Composable
fun MuleTheme(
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
