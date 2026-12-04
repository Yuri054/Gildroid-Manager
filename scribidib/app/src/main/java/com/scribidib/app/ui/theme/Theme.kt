package com.scribidib.app.ui.theme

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

// Fallback palette (deep green, like the icon) for devices without Material You.
private val LightColors = lightColorScheme(
    primary = Color(0xFF2E6B4F), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB2F1CE), onPrimaryContainer = Color(0xFF002113),
    secondary = Color(0xFF4D6356), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFE9D8), onSecondaryContainer = Color(0xFF0A1F15),
    tertiary = Color(0xFF9C4234), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD4), onTertiaryContainer = Color(0xFF3E0500),
    background = Color(0xFFF6FBF5), onBackground = Color(0xFF171D19),
    surface = Color(0xFFF6FBF5), onSurface = Color(0xFF171D19),
    surfaceVariant = Color(0xFFDCE5DC), onSurfaceVariant = Color(0xFF404943),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF0F5EF),
    surfaceContainer = Color(0xFFEAEFE9), surfaceContainerHigh = Color(0xFFE5EAE4),
    surfaceContainerHighest = Color(0xFFDFE4DE),
    outline = Color(0xFF717972), outlineVariant = Color(0xFFC0C9C1),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF96D5B2), onPrimary = Color(0xFF003823),
    primaryContainer = Color(0xFF125138), onPrimaryContainer = Color(0xFFB2F1CE),
    secondary = Color(0xFFB4CCBD), onSecondary = Color(0xFF1F352A),
    secondaryContainer = Color(0xFF354B3F), onSecondaryContainer = Color(0xFFCFE9D8),
    tertiary = Color(0xFFFFB4A7), onTertiary = Color(0xFF5F1509),
    tertiaryContainer = Color(0xFF7D2B1F), onTertiaryContainer = Color(0xFFFFDAD4),
    background = Color(0xFF0F1511), onBackground = Color(0xFFDFE4DE),
    surface = Color(0xFF0F1511), onSurface = Color(0xFFDFE4DE),
    surfaceVariant = Color(0xFF404943), onSurfaceVariant = Color(0xFFC0C9C1),
    surfaceContainerLowest = Color(0xFF0A0F0C), surfaceContainerLow = Color(0xFF171D19),
    surfaceContainer = Color(0xFF1B211D), surfaceContainerHigh = Color(0xFF252B27),
    surfaceContainerHighest = Color(0xFF303632),
    outline = Color(0xFF8A938B), outlineVariant = Color(0xFF404943),
)

/** Serif face for the title and for what you write, for a notebook feel. */
val WritingFont = FontFamily.Serif

/** Material 3 theme shared by the Gildroid apps. Uses Material You dynamic colour on Android 12+. */
@Composable
fun ScribidibTheme(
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
