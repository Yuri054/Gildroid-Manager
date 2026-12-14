package com.floe.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * A little pill that drops in at the top when the server goes out of reach ("You're offline")
 * and when it comes back ("Back online"), then slips away again after a few seconds.
 */
@Composable
fun ConnectionPill() {
    val offline by com.floe.app.api.Reach.offline.collectAsState()
    // What the pill says while it shows: true for offline, false for back online, null when hidden.
    var showing by remember { mutableStateOf<Boolean?>(null) }
    var said by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(offline) {
        if (first) { first = false; if (!offline) return@LaunchedEffect }
        said = offline
        showing = offline
        delay(if (offline) 3_500 else 2_500)
        showing = null
    }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = showing != null,
            enter = slideInVertically(spring(dampingRatio = 0.6f, stiffness = 500f, visibilityThreshold = IntOffset.VisibilityThreshold)) { -it * 2 } + fadeIn(tween(150)),
            exit = slideOutVertically(tween(250)) { -it * 2 } + fadeOut(tween(250)),
        ) {
            val off = said
            Row(
                Modifier
                    .shadow(8.dp, CircleShape)
                    .background(if (off) Color(0xFF3E3E3E) else MaterialTheme.colorScheme.primary, CircleShape)
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = if (off) Color.White else MaterialTheme.colorScheme.onPrimary
                Icon(if (off) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (off) "You're offline" else "Back online", color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
