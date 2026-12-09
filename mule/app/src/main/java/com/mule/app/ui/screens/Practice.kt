package com.mule.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mule.app.audio.Mic
import com.mule.app.data.Riffs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Counts the time you spend playing into the mic on this screen as practice: each
 * ten-second stretch in which it heard a note.
 */
@Composable
fun PracticeTimer(riffs: Riffs, mic: Mic) {
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(mic) {
        val heard = AtomicBoolean(false)
        val watch = scope.launch { mic.reading.collect { if (it?.pitch != null) heard.set(true) } }
        val tick = scope.launch {
            while (true) {
                delay(10_000)
                if (heard.getAndSet(false)) riffs.practised(10)
            }
        }
        onPauseOrDispose {
            watch.cancel()
            tick.cancel()
        }
    }
}
