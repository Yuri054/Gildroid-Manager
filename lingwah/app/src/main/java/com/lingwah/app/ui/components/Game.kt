package com.lingwah.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** The game colours: green for right, red for wrong, amber for XP and streaks. */
@Immutable
data class GameColors(
    val right: Color,
    val rightContainer: Color,
    val onRightContainer: Color,
    val wrong: Color,
    val wrongContainer: Color,
    val onWrongContainer: Color,
    val gold: Color,
    val goldContainer: Color,
    val onGold: Color,
    val locked: Color,
    val lockedLip: Color,
    val onLocked: Color,
)

private val LightGame = GameColors(
    right = Color(0xFF2E9E5B), rightContainer = Color(0xFFDCF5E4), onRightContainer = Color(0xFF13633A),
    wrong = Color(0xFFD6455D), wrongContainer = Color(0xFFFDE2E6), onWrongContainer = Color(0xFF9A2238),
    gold = Color(0xFFF6B93B), goldContainer = Color(0xFFFFF0CF), onGold = Color(0xFF4A2F00),
    locked = Color(0xFFE4E1E9), lockedLip = Color(0xFFC7C5D0), onLocked = Color(0xFF9A98A3),
)

private val DarkGame = GameColors(
    right = Color(0xFF4CC27C), rightContainer = Color(0xFF173A26), onRightContainer = Color(0xFF8FE3B0),
    wrong = Color(0xFFFF6F86), wrongContainer = Color(0xFF45161F), onWrongContainer = Color(0xFFFFB3BF),
    gold = Color(0xFFF6B93B), goldContainer = Color(0xFF3D2C08), onGold = Color(0xFF2E1D00),
    locked = Color(0xFF35343A), lockedLip = Color(0xFF26252B), onLocked = Color(0xFF7C7A85),
)

@Composable
@ReadOnlyComposable
fun gameColors(): GameColors {
    val s = MaterialTheme.colorScheme.surface
    return if (0.2126f * s.red + 0.7152f * s.green + 0.0722f * s.blue < 0.5f) DarkGame else LightGame
}

/** A darker shade, for the lip under a raised button. */
fun Color.lip(): Color = lerp(this, Color.Black, 0.25f)

/**
 * A raised button: a coloured face on a darker lip, that sinks onto the lip when
 * pressed, so tapping it feels physical.
 */
@Composable
fun ChunkyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    lip: Color = color.lip(),
    height: Dp = 52.dp,
) {
    val game = gameColors()
    val face = if (enabled) color else game.locked
    val under = if (enabled) lip else game.lockedLip
    val ink = if (enabled) contentColor else game.onLocked
    Raised(
        onClick = onClick,
        enabled = enabled,
        face = face,
        lip = under,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
        minHeight = height,
    ) {
        Text(
            text.uppercase(),
            color = ink,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = MaterialTheme.typography.titleSmall.letterSpacing * 2,
        )
    }
}

private val LipHeight = 4.dp

/** The face-on-lip shape that [ChunkyButton], option tiles and lesson nodes share. */
@Composable
fun Raised(
    onClick: () -> Unit,
    face: Color,
    lip: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    border: Color? = null,
    minHeight: Dp = 0.dp,
    role: Role = Role.Button,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val sink by animateDpAsState(if (pressed && enabled) LipHeight else 0.dp, tween(60), label = "sink")
    Box(
        modifier
            .clickable(interaction, indication = null, enabled = enabled, role = role, onClick = onClick)
            .padding(bottom = LipHeight),
    ) {
        // The lip: the same shape, showing below the face. Pressing slides the face
        // down over it, without changing the layout.
        Box(
            Modifier
                .matchParentSize()
                .offset(y = LipHeight)
                .clip(shape)
                .background(lip),
        )
        Box(
            Modifier
                .matchParentSize()
                .offset { IntOffset(0, sink.roundToPx()) }
                .clip(shape)
                .background(border ?: face)
                .padding(if (border != null) 2.dp else 0.dp)
                .clip(shape)
                .background(face),
        )
        Box(
            Modifier
                .offset { IntOffset(0, sink.roundToPx()) }
                .heightIn(min = minHeight)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.Center),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

enum class TileState { IDLE, SELECTED, RIGHT, WRONG, DONE }

/** An answer to tap: outlined while idle, indigo when chosen, green or red once checked. */
@Composable
fun OptionTile(
    state: TileState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val game = gameColors()
    val colors = MaterialTheme.colorScheme
    val outline = colors.outlineVariant
    val (face, border) = when (state) {
        TileState.IDLE -> colors.surface to outline
        TileState.SELECTED -> colors.primaryContainer to colors.primary
        TileState.RIGHT -> game.rightContainer to game.right
        TileState.WRONG -> game.wrongContainer to game.wrong
        TileState.DONE -> colors.surface to outline.copy(alpha = 0.5f)
    }
    Raised(
        onClick = onClick,
        enabled = enabled && state != TileState.DONE,
        face = face,
        lip = border,
        border = border,
        shape = RoundedCornerShape(14.dp),
        role = Role.RadioButton,
        minHeight = 52.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (state == TileState.DONE) 0.45f else 1f },
        content = content,
    )
}

/** The thick rounded progress bar along the top of a lesson, with a highlight on its fill. */
@Composable
fun LessonProgress(progress: Float, modifier: Modifier = Modifier) {
    val game = gameColors()
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), spring(dampingRatio = 0.7f, stiffness = 120f), label = "progress")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        if (shown > 0f) {
            val w = (size.width * shown).coerceAtLeast(size.height)
            drawRoundRect(game.right, size = Size(w, size.height), cornerRadius = r)
            // The shine along the top.
            val inset = size.height * 0.25f
            if (w > size.height) {
                drawRoundRect(
                    Color.White.copy(alpha = 0.3f),
                    topLeft = Offset(inset * 2, inset * 0.8f),
                    size = Size(w - inset * 4, size.height * 0.22f),
                    cornerRadius = CornerRadius(size.height * 0.11f),
                )
            }
        }
    }
}

/** The streak: a flame, lit if today's done, and the number of days. */
@Composable
fun StreakBadge(days: Int, lit: Boolean, modifier: Modifier = Modifier) {
    val game = gameColors()
    val tint = if (lit) Color(0xFFF08A24) else game.onLocked
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        Text(
            "$days",
            color = if (lit) tint else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Today's XP as a ring filling towards the daily goal, with a bolt in the middle. */
@Composable
fun GoalRing(xp: Int, goal: Int, modifier: Modifier = Modifier) {
    val game = gameColors()
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val fraction by animateFloatAsState((xp.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f), tween(600), label = "goal")
    val met = xp >= goal
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(30.dp)) {
            Canvas(Modifier.size(30.dp)) {
                val stroke = 4.dp.toPx()
                val inset = stroke / 2
                val arc = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                drawArc(game.gold, -90f, 360f * fraction, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = if (met || xp > 0) game.gold else game.onLocked, modifier = Modifier.size(18.dp))
        }
        Text(
            "$xp",
            color = if (xp > 0) game.gold.lip() else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Whether the phone asks for no animations (Remove animations, in accessibility
 * settings). Endless decorations stay still then.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** A gentle, endless pulse, for the lesson to do next (0.3 and still, if motion is reduced). */
@Composable
fun rememberPulse(): Float {
    if (rememberReduceMotion()) return 0.3f
    val transition = rememberInfiniteTransition(label = "pulse")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "t")
    return t
}

/** A small bubble with a tail pointing down, as over the next lesson. */
@Composable
fun Bubble(text: String, color: Color, contentColor: Color, modifier: Modifier = Modifier) {
    val bob = remember { Animatable(0f) }
    val still = rememberReduceMotion()
    LaunchedEffect(still) {
        while (!still) {
            bob.animateTo(-4f, tween(700))
            bob.animateTo(0f, tween(700))
        }
    }
    Column(modifier.graphicsLayer { translationY = bob.value * density }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text.uppercase(),
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(color)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
        Canvas(Modifier.size(14.dp, 7.dp)) {
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2, size.height)
                close()
            }
            drawPath(path, color)
        }
    }
}

/** A round raised button, for lessons on the path. */
@Composable
fun RoundNode(
    face: Color,
    lip: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Raised(
        onClick = onClick,
        face = face,
        lip = lip,
        shape = CircleShape,
        modifier = modifier.size(size, size + LipHeight),
        content = content,
    )
}

/** One figure on a results card: a coloured heading and a big number. */
@Composable
fun ResultTile(label: String, value: String, color: Color, icon: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(color)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label.uppercase(),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Text(
                value,
                color = color,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}
