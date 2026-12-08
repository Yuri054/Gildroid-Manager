package com.gildroid.home.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.gildroid.home.data.Apps
import com.gildroid.home.data.Gildroid
import com.gildroid.home.ui.theme.TitleFont
import com.gildroid.home.data.LaunchableApp

val LocalApps = staticCompositionLocalOf<Apps> { error("No Apps provided") }

/** Bumped when changed apps' icons were dropped, so they're drawn again. */
val LocalIconVersion = compositionLocalOf { 0 }

/** Icons are drawn once at this size and scaled down where they're shown smaller. */
val IconRenderSize = 56.dp

/** Where something is on screen, without recomposing when it moves. */
class ScreenBounds {
    var coordinates: LayoutCoordinates? = null

    fun rect(): android.graphics.Rect? {
        val c = coordinates?.takeIf { it.isAttached } ?: return null
        val b = c.boundsInWindow()
        return android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
    }
}

@Composable
fun AppIconImage(app: LaunchableApp, size: Dp, modifier: Modifier = Modifier) {
    val apps = LocalApps.current
    val version = LocalIconVersion.current
    val px = with(LocalDensity.current) { IconRenderSize.roundToPx() }
    val icon = remember(app.key, version) { mutableStateOf(apps.icons.peek(app, px)) }
    if (icon.value == null) {
        LaunchedEffect(app.key, version) { icon.value = apps.icons.load(app, px) }
    }
    val bitmap = icon.value
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = modifier.size(size), filterQuality = FilterQuality.Medium)
    } else {
        Box(modifier.size(size))
    }
}

/**
 * A Gildroid app as a flat glyph in [tint] (white on dark wallpapers): its own glyph,
 * or for a family app this version doesn't know yet, its initial.
 */
@Composable
fun SimpleIcon(app: LaunchableApp, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    val glyph = Gildroid.glyph(app.packageName)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (glyph != null) {
            Icon(painterResource(glyph), contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.8f))
        } else {
            Text(
                app.label.take(1).uppercase(),
                color = tint,
                fontFamily = TitleFont,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.6f).sp,
            )
        }
    }
}

/** Text drawn straight on the wallpaper: white with a soft shadow, or dark on light wallpapers. */
fun wallpaperTextStyle(base: TextStyle, darkText: Boolean): TextStyle =
    if (darkText) {
        base.copy(color = Color(0xDE000000))
    } else {
        base.copy(color = Color.White, shadow = Shadow(Color(0x66000000), Offset(0f, 1.5f), 6f))
    }

/**
 * An app's icon and name. Tapping opens it, growing out of the icon; a long press
 * opens [menu], which is placed under the icon.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: LaunchableApp,
    iconSize: Dp,
    labelStyle: TextStyle?,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    modifier: Modifier = Modifier,
    /** Draw it as a flat glyph in this colour, instead of its icon. */
    simpleTint: Color? = null,
    menu: (@Composable (bounds: ScreenBounds, onDismiss: () -> Unit) -> Unit)? = null,
) {
    val bounds = remember { ScreenBounds() }
    var showMenu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClickLabel = "Open",
                    onLongClickLabel = if (menu != null) "Options" else null,
                    onLongClick = if (menu != null) {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            showMenu = true
                        }
                    } else {
                        null
                    },
                    onClick = { onOpen(app, bounds.rect()) },
                )
                .then(if (labelStyle == null) Modifier.semantics { contentDescription = app.label } else Modifier)
                .padding(vertical = 6.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
        ) {
            if (simpleTint != null) {
                SimpleIcon(app, iconSize, simpleTint, Modifier.onPlaced { bounds.coordinates = it })
            } else {
                AppIconImage(app, iconSize, Modifier.onPlaced { bounds.coordinates = it })
            }
            if (labelStyle != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    app.label,
                    style = labelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (showMenu && menu != null) menu(bounds) { showMenu = false }
    }
}

/**
 * An app as one line, its icon then its name: the home screen's favourites. With no
 * [iconSize], just the name.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRow(
    app: LaunchableApp,
    iconSize: Dp?,
    labelStyle: TextStyle,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    menu: @Composable (bounds: ScreenBounds, onDismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bounds = remember { ScreenBounds() }
    var showMenu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box(modifier) {
        Row(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClickLabel = "Open",
                    onLongClickLabel = "Options",
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        showMenu = true
                    },
                    onClick = { onOpen(app, bounds.rect()) },
                )
                .then(
                    if (iconSize != null) {
                        Modifier.padding(start = 4.dp, end = 12.dp, top = 7.dp, bottom = 7.dp)
                    } else {
                        Modifier.onPlaced { bounds.coordinates = it }.padding(horizontal = 16.dp, vertical = 8.dp)
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconSize != null) AppIconImage(app, iconSize, Modifier.onPlaced { bounds.coordinates = it })
            Text(
                app.label,
                style = labelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (iconSize != null) Modifier.padding(start = 16.dp) else Modifier,
            )
        }
        if (showMenu) menu(bounds) { showMenu = false }
    }
}

/** Label style for icons in the drawer and on cards (theme colours). */
@Composable
fun cardLabelStyle(): TextStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface)
