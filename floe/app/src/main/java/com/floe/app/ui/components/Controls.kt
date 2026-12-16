package com.floe.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * An on/off switch drawn the way Spotify draws theirs: off is a dark track with a grey rim and a
 * big grey knob on the left; on fills the track with the accent and the knob turns dark, on the
 * right. The knob is the same size either way.
 */
@Composable
fun FloeSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val grey = scheme.onSurfaceVariant
    val track by animateColorAsState(if (checked) scheme.primary else scheme.surfaceContainerHighest, label = "track")
    val rim by animateColorAsState(if (checked) scheme.primary else grey.copy(alpha = 0.7f), label = "rim")
    val knob by animateColorAsState(if (checked) scheme.surface else grey, label = "knob")
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, spring(dampingRatio = 0.75f, stiffness = 700f), label = "knob")
    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    } else Modifier
    // 48dp tall to touch, as Material's switch is, around a 48×28 track.
    Box(modifier.then(toggle).defaultMinSize(minHeight = 48.dp).alpha(if (enabled) 1f else 0.38f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(48.dp, 28.dp).clip(CircleShape).background(track).border(1.5.dp, rim, CircleShape).padding(4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.offset(x = x).size(20.dp).clip(CircleShape).background(knob))
        }
    }
}

/**
 * A slim outlined pill with bold words, as Spotify's Remove, Clear and Follow buttons are:
 * a thin grey rim, 32dp tall.
 */
@Composable
fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
        modifier = modifier.height(32.dp),
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            LocalContentColor provides contentColor,
        ) { content() }
    }
}

/** [PillButton] with just words. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    PillButton(onClick = onClick, modifier = modifier, enabled = enabled) { androidx.compose.material3.Text(text) }
}
