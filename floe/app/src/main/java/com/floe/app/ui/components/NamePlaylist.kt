package com.floe.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.floe.app.api.Playlist

/** "My playlist #n": one past the most playlists you have, or past the highest such name already used. */
fun nextPlaylistName(playlists: List<Playlist>): String {
    val used = playlists.mapNotNull { Regex("""My playlist #(\d+)""").matchEntire(it.name.trim())?.groupValues?.get(1)?.toIntOrNull() }
    return "My playlist #${maxOf(playlists.size + 1, (used.maxOrNull() ?: 0) + 1)}"
}

/**
 * Naming a new playlist, over the whole screen: a grey wash, "Give your playlist a name", the
 * [suggested] name big and bold over a line, already selected so typing replaces it, and Cancel
 * and Create. [suggested] can arrive late (while your playlists load); it fills the field unless
 * you've started typing.
 */
@Composable
fun NamePlaylistPage(suggested: String?, onCancel: () -> Unit, onCreate: (String) -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    var field by remember { mutableStateOf(TextFieldValue("")) }
    var typed by remember { mutableStateOf(false) }
    LaunchedEffect(suggested) {
        if (suggested != null && !typed) field = TextFieldValue(suggested, TextRange(0, suggested.length))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun create() {
        val name = field.text.trim().ifEmpty { suggested ?: "My playlist" }
        onCreate(name)
    }
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onCancel)
        val scheme = MaterialTheme.colorScheme
        AnimatedVisibility(shown, enter = fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.96f), exit = fadeOut(tween(150))) {
            Box(
                Modifier
                    .fillMaxSize()
                    // Lighter grey at the top fading into the page's own dark.
                    .background(Brush.verticalGradient(listOf(lerp(scheme.surface, Color.White, 0.28f), lerp(scheme.surface, Color.White, 0.12f), scheme.surface))),
            ) {
                // Centred in what the keyboard leaves: high up while typing, back in the middle
                // of the screen once the keyboard goes away.
                Column(
                    Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "Give your playlist a name",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(36.dp))
                    BasicTextField(
                        field,
                        { field = it; typed = true },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.headlineMedium.copy(color = scheme.onSurface, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                        cursorBrush = SolidColor(scheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { create() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(scheme.onSurface.copy(alpha = 0.7f)))
                    Spacer(Modifier.height(40.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, scheme.onSurface.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface),
                        ) { Text("Cancel", fontWeight = FontWeight.Bold) }
                        Button(
                            onClick = ::create,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                        ) { Text("Create", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
