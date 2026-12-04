@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.scribidib.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.scribidib.app.data.Photos

/** A photo from the journal, decoded off the main thread at about [maxSize] pixels. */
@Composable
fun PhotoImage(
    photos: Photos,
    name: String,
    maxSize: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val state by produceState<Any?>(initialValue = null, photos, name, maxSize) {
        value = photos.load(name, maxSize)?.asImageBitmap() ?: false
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        when (val s = state) {
            null -> Unit
            false -> Icon(Icons.Outlined.BrokenImage, contentDescription = "Photo missing", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            is androidx.compose.ui.graphics.ImageBitmap -> Image(
                s,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The photos full screen, one at a time: swipe between them, pinch or double-tap
 * to zoom into the handwriting. [onDelete] is offered when it isn't null.
 */
@Composable
fun PhotoViewer(
    photos: Photos,
    names: List<String>,
    start: Int,
    onDismiss: () -> Unit,
    onDelete: ((String) -> Unit)?,
) {
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (names.size - 1).coerceAtLeast(0))) { names.size }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, modifier = Modifier.fillMaxSize(), key = { names[it] }) { page ->
                ZoomablePhoto(photos, names[page])
            }
            Row(
                Modifier.fillMaxWidth().systemBarsPadding().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val iconColors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)
                IconButton(onClick = onDismiss, colors = iconColors) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                Text(
                    if (names.size > 1) "${pager.currentPage + 1} of ${names.size}" else "",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                if (onDelete != null && names.isNotEmpty()) {
                    IconButton(onClick = { confirmDelete = names[pager.currentPage] }, colors = iconColors) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Remove photo")
                    }
                }
            }
        }
        confirmDelete?.let { name ->
            AlertDialog(
                onDismissRequest = { confirmDelete = null },
                title = { Text("Remove this photo?") },
                text = { Text("It will be deleted from your journal.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = null
                        onDelete?.invoke(name)
                        if (names.size <= 1) onDismiss()
                    }) { Text("Remove") }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun ZoomablePhoto(photos: Photos, name: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    val state by produceState<Any?>(initialValue = null, name) {
        value = photos.load(name, Photos.MAX_SIZE)?.asImageBitmap() ?: false
    }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(name) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                })
            }
            // Only take over drags while zoomed in, so swiping still changes page.
            .transformable(transform, canPan = { scale > 1f }),
        contentAlignment = Alignment.Center,
    ) {
        when (val s = state) {
            null -> CircularProgressIndicator(color = Color.White)
            false -> Icon(Icons.Outlined.BrokenImage, contentDescription = "Photo missing", tint = Color.White, modifier = Modifier.size(48.dp))
            is androidx.compose.ui.graphics.ImageBitmap -> Image(
                s,
                contentDescription = "Photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}
