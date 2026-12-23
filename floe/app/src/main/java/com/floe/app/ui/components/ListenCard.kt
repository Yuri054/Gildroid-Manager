package com.floe.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.floe.app.FloeApp
import com.floe.app.player.Listen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The card over everything while Floe listens for what to play (see [Listen]). */
@Composable
fun ListenCard(app: FloeApp) {
    val now by app.listen.state.collectAsStateWithLifecycle()
    val s = now ?: return
    val context = LocalContext.current
    val window = LocalWindowInfo.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) app.listen.start() else app.listen.noMicrophone()
    }
    LaunchedEffect(s.go) {
        if (s.phase != Listen.Phase.STARTING) return@LaunchedEffect
        if (s.byGoogle) {
            // Google's own panel goes first, and lets go of the microphone.
            withTimeoutOrNull(2_500) { snapshotFlow { window.isWindowFocused }.first { it } }
            delay(400)
        }
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (allowed) app.listen.start() else ask.launch(Manifest.permission.RECORD_AUDIO)
    }
    BackHandler { app.listen.close() }

    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = null, indication = null) { app.listen.close() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            color = colors.surfaceContainerHigh,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null) {},
        ) {
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("What do you want to hear?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text(
                    s.heard.ifEmpty { "“Yellow by Coldplay”, “shuffle my liked songs”" },
                    style = if (s.heard.isEmpty()) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                    color = if (s.heard.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                VoiceRing(app, s.phase)
                Spacer(Modifier.height(16.dp))
                Text(
                    when (s.phase) {
                        Listen.Phase.STARTING -> "One moment"
                        Listen.Phase.LISTENING -> "Listening"
                        Listen.Phase.FINDING -> "Looking for it"
                        Listen.Phase.FAILED -> s.problem
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                // Always there, so the card doesn't jump.
                TextButton(onClick = { app.listen.open() }, enabled = s.phase == Listen.Phase.FAILED, modifier = Modifier.graphicsLayer { alpha = if (s.phase == Listen.Phase.FAILED) 1f else 0f }) {
                    Text("Try again")
                }
            }
        }
    }
}

/** The microphone, in a ring that swells with your voice. */
@Composable
private fun VoiceRing(app: FloeApp, phase: Listen.Phase) {
    val level by app.listen.level.collectAsStateWithLifecycle()
    val swell by animateFloatAsState(if (phase == Listen.Phase.LISTENING) 1f + 0.5f * level else 0.8f, label = "voice")
    val on = phase == Listen.Phase.LISTENING
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(74.dp).graphicsLayer { scaleX = swell; scaleY = swell }.clip(CircleShape).background(colors.primary.copy(alpha = 0.25f)))
        Box(Modifier.size(64.dp).clip(CircleShape).background(if (on) colors.primary else colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = if (on) colors.onPrimary else colors.onSurfaceVariant, modifier = Modifier.size(30.dp))
        }
    }
}
