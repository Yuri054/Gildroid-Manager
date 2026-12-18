package com.floe.app.ui.theme

import com.floe.app.R
import androidx.compose.ui.graphics.luminance
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.data.ThemeStore

// Floe Classic's palette (deep glacier blue, like the icon), also in assets/themes/floe-classic.json.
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

/** How the theme in use lays things out, and its title face; read by the parts that change with it. */
data class FloeStyle(
    val spec: ThemeSpec,
    val dark: Boolean,
    val titleFont: FontFamily,
    val titleWeight: FontWeight,
) {
    val layout: ThemeSpec.Layout get() = spec.layout
    val groupShape: Shape get() = RoundedCornerShape(spec.corners.group.dp)
}

val LocalFloeStyle = staticCompositionLocalOf {
    FloeStyle(ThemeStore.FALLBACK, dark = false, titleFont = FontFamily.Serif, titleWeight = FontWeight.Bold)
}

/** The theme's face for the title and big headings (serif in Floe Classic). */
val TitleFont: FontFamily
    @Composable @ReadOnlyComposable get() = LocalFloeStyle.current.titleFont

/** The weight for [TitleFont]. */
val TitleWeight: FontWeight
    @Composable @ReadOnlyComposable get() = LocalFloeStyle.current.titleWeight

private fun ThemeSpec.Font.family(): FontFamily? = when (this) {
    ThemeSpec.Font.DEFAULT -> null
    ThemeSpec.Font.SANS -> FontFamily.SansSerif
    ThemeSpec.Font.SERIF -> FontFamily.Serif
    ThemeSpec.Font.MONO -> FontFamily.Monospace
    ThemeSpec.Font.FIGTREE -> Figtree
}

/** Figtree (SIL Open Font License), bundled: a rounded geometric sans for Encore. */
private val Figtree = FontFamily(
    Font(R.font.figtree_400, FontWeight.Normal),
    Font(R.font.figtree_500, FontWeight.Medium),
    Font(R.font.figtree_600, FontWeight.SemiBold),
    Font(R.font.figtree_700, FontWeight.Bold),
    Font(R.font.figtree_800, FontWeight.ExtraBold),
)

/** Floe's blues: the Snow logo's disc, and the Polar night logo's floes. */
const val FLOE_BLUE = 0xFF3FA9F5
const val POLAR_BLUE = 0xFF7FDBFF

/**
 * The blue a green theme's greens are turned to (Accent colour in Settings), or null when they
 * stay green; for greens drawn outside the colour scheme, like the verified badge's mint.
 */
val LocalAccentBlue = androidx.compose.runtime.staticCompositionLocalOf<Long?> { null }

/** [argb] as it shows under [LocalAccentBlue]: a green turned to its hue, anything else as it is. */
fun icedColour(argb: Long, blue: Long?): Long = if (blue == null) argb else iced(mapOf("c" to argb), blue).getValue("c")

/** The blue an accent setting ("snow", "polar") stands for, or null for the theme's own. */
fun accentBlue(id: String): Long? = when (id) { "snow" -> FLOE_BLUE; "polar" -> POLAR_BLUE; else -> null }

/** Whether [argb] is a green (Encore's accent, its pale mint and its deep green), not a grey. */
fun isGreen(argb: Long): Boolean {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb.toInt(), hsv)
    return hsv[0] in 85f..170f && hsv[1] > 0.1f && hsv[2] > 0.15f
}

/**
 * A theme's colours with its greens turned to Floe's ice blue: each green keeps how light and
 * how strong it is, only its hue moves to the logo's, and a bright green accent becomes the
 * logo's blue exactly. Greys and other colours stay as they are.
 */
fun iced(roles: Map<String, Long>, target: Long = FLOE_BLUE): Map<String, Long> {
    val blue = FloatArray(3).also { android.graphics.Color.colorToHSV(target.toInt(), it) }
    return roles.mapValues { (role, argb) ->
        if (!isGreen(argb)) return@mapValues argb
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(argb.toInt(), hsv)
        if (role == "primary" && hsv[2] > 0.7f) return@mapValues target
        hsv[0] = blue[0]
        (android.graphics.Color.HSVToColor((argb ushr 24).toInt(), hsv).toLong() and 0xFFFFFFFFL)
    }
}

/** A colour scheme from Material's defaults with the theme's colours on top. */
private fun scheme(roles: Map<String, Long>, dark: Boolean): ColorScheme =
    roles.entries.fold(if (dark) darkColorScheme() else lightColorScheme()) { s, (role, argb) -> s.with(role, Color(argb)) }

private fun ColorScheme.with(role: String, c: Color): ColorScheme = when (role) {
    "primary" -> copy(primary = c)
    "onPrimary" -> copy(onPrimary = c)
    "primaryContainer" -> copy(primaryContainer = c)
    "onPrimaryContainer" -> copy(onPrimaryContainer = c)
    "inversePrimary" -> copy(inversePrimary = c)
    "secondary" -> copy(secondary = c)
    "onSecondary" -> copy(onSecondary = c)
    "secondaryContainer" -> copy(secondaryContainer = c)
    "onSecondaryContainer" -> copy(onSecondaryContainer = c)
    "tertiary" -> copy(tertiary = c)
    "onTertiary" -> copy(onTertiary = c)
    "tertiaryContainer" -> copy(tertiaryContainer = c)
    "onTertiaryContainer" -> copy(onTertiaryContainer = c)
    "background" -> copy(background = c)
    "onBackground" -> copy(onBackground = c)
    "surface" -> copy(surface = c)
    "onSurface" -> copy(onSurface = c)
    "surfaceVariant" -> copy(surfaceVariant = c)
    "onSurfaceVariant" -> copy(onSurfaceVariant = c)
    "surfaceTint" -> copy(surfaceTint = c)
    "inverseSurface" -> copy(inverseSurface = c)
    "inverseOnSurface" -> copy(inverseOnSurface = c)
    "error" -> copy(error = c)
    "onError" -> copy(onError = c)
    "errorContainer" -> copy(errorContainer = c)
    "onErrorContainer" -> copy(onErrorContainer = c)
    "outline" -> copy(outline = c)
    "outlineVariant" -> copy(outlineVariant = c)
    "scrim" -> copy(scrim = c)
    "surfaceBright" -> copy(surfaceBright = c)
    "surfaceDim" -> copy(surfaceDim = c)
    "surfaceContainerLowest" -> copy(surfaceContainerLowest = c)
    "surfaceContainerLow" -> copy(surfaceContainerLow = c)
    "surfaceContainer" -> copy(surfaceContainer = c)
    "surfaceContainerHigh" -> copy(surfaceContainerHigh = c)
    "surfaceContainerHighest" -> copy(surfaceContainerHighest = c)
    else -> this
}

private fun Typography.withFont(f: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f), displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f), headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f), titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f), bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f), labelSmall = labelSmall.copy(fontFamily = f),
)

/** Letters set closer: no extra tracking on titles, body text or labels. */
private fun Typography.tight() = copy(
    titleLarge = titleLarge.copy(letterSpacing = 0.sp), titleMedium = titleMedium.copy(letterSpacing = 0.sp), titleSmall = titleSmall.copy(letterSpacing = 0.sp),
    bodyLarge = bodyLarge.copy(letterSpacing = 0.sp), bodyMedium = bodyMedium.copy(letterSpacing = 0.sp), bodySmall = bodySmall.copy(letterSpacing = 0.sp),
    labelLarge = labelLarge.copy(letterSpacing = 0.sp), labelMedium = labelMedium.copy(letterSpacing = 0.sp), labelSmall = labelSmall.copy(letterSpacing = 0.sp),
)

/**
 * The app in [spec]'s look: dark when [wantDark] (if the theme has both looks), Material You
 * colours when [dynamicColor] is on and the theme allows it (Android 12+).
 */
@Composable
fun FloeTheme(
    spec: ThemeSpec,
    wantDark: Boolean,
    dynamicColor: Boolean = true,
    /** With a green theme, the blue its greens turn to (Floe's logo's); null keeps the green. */
    floeBlue: Long? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dark = spec.isDark(wantDark)
    val useDynamic = spec.dynamicColor && dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = remember(spec, dark, useDynamic, context, floeBlue) {
        when {
            useDynamic && dark -> dynamicDarkColorScheme(context)
            useDynamic -> dynamicLightColorScheme(context)
            else -> scheme(spec.look(dark).let { if (floeBlue != null) iced(it, floeBlue) else it }, dark)
        }
    }
    val c = spec.corners
    val shapes = remember(c) {
        Shapes(
            extraSmall = RoundedCornerShape(c.extraSmall.dp), small = RoundedCornerShape(c.small.dp), medium = RoundedCornerShape(c.medium.dp),
            large = RoundedCornerShape(c.large.dp), extraLarge = RoundedCornerShape(c.extraLarge.dp),
        )
    }
    val typography = remember(spec.bodyFont, spec.layout.text) {
        val base = spec.bodyFont.family()?.let { Typography().withFont(it) } ?: Typography()
        if (spec.layout.tightText) base.tight() else base
    }
    val style = remember(spec, dark) {
        FloeStyle(spec, dark, spec.titleFont.family() ?: FontFamily.Default, FontWeight(spec.titleWeight))
    }
    val accentBlue = remember(spec, dark, floeBlue) { floeBlue?.takeIf { spec.look(dark)["primary"]?.let(::isGreen) == true } }
    CompositionLocalProvider(LocalFloeStyle provides style, LocalAccentBlue provides accentBlue) {
        MaterialTheme(colorScheme = colorScheme, shapes = shapes, typography = typography, content = content)
    }
}

/** Floe Classic's own colours, for the crash screen (which doesn't read theme files). */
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

/** The theme's accent gradient, or [fallback] when it has none (Floe Classic). */
@Composable
@ReadOnlyComposable
fun accentColors(fallback: List<Color>): List<Color> =
    LocalFloeStyle.current.spec.gradient.takeIf { it.size >= 2 }?.map { Color(it) } ?: fallback

/** Whether the theme has an accent gradient. */
val hasGradient: Boolean
    @Composable @ReadOnlyComposable get() = LocalFloeStyle.current.spec.gradient.size >= 2

/** Black or white, whichever reads better on [colors] (the theme's gradient, say). */
fun contentOnColours(colors: List<Color>): Color =
    if (colors.isNotEmpty() && colors.map { it.luminance() }.average() > 0.5) Color.Black else Color.White
