package com.ordelees.app.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily

// Fallback palette (berry, like the icon, with a warm amber) for devices without Material You.
private val LightColors = lightColorScheme(
    primary = Color(0xFFA23253), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9DF), onPrimaryContainer = Color(0xFF3F0018),
    secondary = Color(0xFF75565C), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD9DF), onSecondaryContainer = Color(0xFF2B1519),
    tertiary = Color(0xFF7B5733), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCBD), onTertiaryContainer = Color(0xFF2C1600),
    background = Color(0xFFFFF8F8), onBackground = Color(0xFF22191B),
    surface = Color(0xFFFFF8F8), onSurface = Color(0xFF22191B),
    surfaceVariant = Color(0xFFF3DDE0), onSurfaceVariant = Color(0xFF524345),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF0F2),
    surfaceContainer = Color(0xFFFBEAEC), surfaceContainerHigh = Color(0xFFF5E4E6),
    surfaceContainerHighest = Color(0xFFEFDEE1),
    outline = Color(0xFF847375), outlineVariant = Color(0xFFD6C2C4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB1C1), onPrimary = Color(0xFF640A2B),
    primaryContainer = Color(0xFF841D40), onPrimaryContainer = Color(0xFFFFD9DF),
    secondary = Color(0xFFE4BDC3), onSecondary = Color(0xFF43292E),
    secondaryContainer = Color(0xFF5B3F44), onSecondaryContainer = Color(0xFFFFD9DF),
    tertiary = Color(0xFFEDBE91), onTertiary = Color(0xFF462A08),
    tertiaryContainer = Color(0xFF60401D), onTertiaryContainer = Color(0xFFFFDCBD),
    background = Color(0xFF191113), onBackground = Color(0xFFEFDFE1),
    surface = Color(0xFF191113), onSurface = Color(0xFFEFDFE1),
    surfaceVariant = Color(0xFF524345), onSurfaceVariant = Color(0xFFD6C2C4),
    surfaceContainerLowest = Color(0xFF140C0E), surfaceContainerLow = Color(0xFF22191B),
    surfaceContainer = Color(0xFF261D1F), surfaceContainerHigh = Color(0xFF31282A),
    surfaceContainerHighest = Color(0xFF3C3234),
    outline = Color(0xFF9F8C8F), outlineVariant = Color(0xFF524345),
)

/** Serif face for the title, like the other Gildroid apps. */
val TitleFont = FontFamily.Serif

/** Fixed colours for the three macros, the same in every theme so they're learnt once. */
object MacroColors {
    @Composable @ReadOnlyComposable
    private fun dark() = MaterialTheme.colorScheme.surface.let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } < 0.5f

    val protein @Composable @ReadOnlyComposable get() = if (dark()) Color(0xFF8AB4FF) else Color(0xFF2F64C8)
    val carbs @Composable @ReadOnlyComposable get() = if (dark()) Color(0xFFFFC966) else Color(0xFFB87A00)
    val fat @Composable @ReadOnlyComposable get() = if (dark()) Color(0xFF7FD9A0) else Color(0xFF1F8050)
}

/** Material 3 theme shared by the Gildroid apps. Uses Material You dynamic colour on Android 12+ if chosen. */
@Composable
fun OrdeleesTheme(
    darkTheme: Boolean,
    dynamicColor: Boolean = false,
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
