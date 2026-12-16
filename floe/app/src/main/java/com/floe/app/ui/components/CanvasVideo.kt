package com.floe.app.ui.components

import android.net.Uri
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.floe.app.data.Canvases
import kotlinx.coroutines.launch
import java.io.File

/**
 * A background video, looping without sound and filling [modifier]'s box, cropped to it as
 * Spotify's Canvas is. It fades in once its first frame is up, and rests while Floe is away.
 */
@Composable
fun CanvasVideo(file: File, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var ready by remember(file) { mutableStateOf(false) }
    var aspect by remember(file) { mutableFloatStateOf(9f / 16f) }
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            // Silent, and never taking the music's audio focus.
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { ready = true }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_START -> player.play()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val shown by animateFloatAsState(if (ready) 1f else 0f, tween(500), label = "canvas")
    BoxWithConstraints(modifier.clipToBounds().graphicsLayer { alpha = shown }, contentAlignment = androidx.compose.ui.Alignment.Center) {
        // Cover the box: as wide as it and as tall as the video's shape asks, or the other way round.
        val boxAspect = maxWidth / maxHeight
        val (w, h) = if (aspect > boxAspect) (maxHeight * aspect) to maxHeight else maxWidth to (maxWidth / aspect)
        AndroidView(
            factory = { TextureView(it).also { v -> player.setVideoTextureView(v) } },
            modifier = Modifier.requiredSize(w, h),
        )
    }
}

/**
 * Opens the phone's video picker whenever something asks for a background video (see
 * [Canvases.request]), and keeps what's picked. Lives in the activity, so it outlives the menu
 * that asked.
 */
@Composable
fun CanvasPicker() {
    val app = LocalFloe.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val asked by Canvases.request.collectAsState()
    var forKey by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val key = forKey
        forKey = null
        if (uri == null || key == null) return@rememberLauncherForActivityResult
        scope.launch {
            if (Canvases.set(context, key, uri)) app.say("Background video added")
            else app.say("Couldn't use that video. It may be over ${Canvases.MAX_BYTES / (1024 * 1024)} MB.")
        }
    }
    LaunchedEffect(asked) {
        val key = asked ?: return@LaunchedEffect
        Canvases.request.value = null
        forKey = key
        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }
}
