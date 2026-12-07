package com.gildroid.home.ui.theme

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

// Fallback palette (gold, after the "gild" in Gildroid) for devices without Material You.
private val LightColors = lightColorScheme(
    primary = Color(0xFF745B00), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDF90), onPrimaryContainer = Color(0xFF241A00),
    secondary = Color(0xFF695D3F), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2E1BB), onSecondaryContainer = Color(0xFF231B04),
    tertiary = Color(0xFF47664A), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC8ECC9), onTertiaryContainer = Color(0xFF042109),
    background = Color(0xFFFFF8F1), onBackground = Color(0xFF1F1B13),
    surface = Color(0xFFFFF8F1), onSurface = Color(0xFF1F1B13),
    surfaceVariant = Color(0xFFEBE1CF), onSurfaceVariant = Color(0xFF4C4639),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFBF3E6),
    surfaceContainer = Color(0xFFF5EDE0), surfaceContainerHigh = Color(0xFFEFE7DB),
    surfaceContainerHighest = Color(0xFFE9E2D5),
    outline = Color(0xFF7D7667), outlineVariant = Color(0xFFCFC6B4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE9C349), onPrimary = Color(0xFF3D2E00),
    primaryContainer = Color(0xFF584400), onPrimaryContainer = Color(0xFFFFDF90),
    secondary = Color(0xFFD5C5A1), onSecondary = Color(0xFF393017),
    secondaryContainer = Color(0xFF50462A), onSecondaryContainer = Color(0xFFF2E1BB),
    tertiary = Color(0xFFACD0AE), onTertiary = Color(0xFF19361E),
    tertiaryContainer = Color(0xFF2F4D33), onTertiaryContainer = Color(0xFFC8ECC9),
    background = Color(0xFF17130B), onBackground = Color(0xFFEBE1D4),
    surface = Color(0xFF17130B), onSurface = Color(0xFFEBE1D4),
    surfaceVariant = Color(0xFF4C4639), onSurfaceVariant = Color(0xFFCFC6B4),
    surfaceContainerLowest = Color(0xFF110E07), surfaceContainerLow = Color(0xFF1F1B13),
    surfaceContainer = Color(0xFF231F17), surfaceContainerHigh = Color(0xFF2E2921),
    surfaceContainerHighest = Color(0xFF39342B),
    outline = Color(0xFF989080), outlineVariant = Color(0xFF4C4639),
)

/** The family's bold serif, for titles and the clock. */
val TitleFont = FontFamily.Serif

/** Material 3 theme shared by the Gildroid apps. Uses Material You dynamic colour on Android 12+. */
@Composable
fun HomeTheme(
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
