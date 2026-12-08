package com.gildroid.manager.ui.components

import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.gildroid.manager.R
import com.gildroid.manager.data.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decoded launcher icons of installed apps, keyed by package, version and size. */
private val iconCache = LruCache<String, ImageBitmap>(32)

/** Bundled icons for apps in the built-in catalog, shown until they are installed. */
private fun bundledIcon(appId: String): Int? = when (appId) {
    "word-nerd" -> R.drawable.app_word_nerd
    "buchmory" -> R.drawable.app_buchmory
    "scribidib" -> R.drawable.app_scribidib
    "lingwah" -> R.drawable.app_lingwah
    "gildroid-home" -> R.drawable.app_gildroid_home
    "ordelees" -> R.drawable.app_ordelees
    "gildroid-manager" -> R.drawable.ic_launcher_foreground
    else -> null
}

@Composable
fun AppIcon(entry: AppEntry, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val pkg = entry.app.packageName
    val key = entry.installed?.let { "$pkg:${it.versionCode}:$px" }
    val installedIcon by produceState(key?.let(iconCache::get), key) {
        value = key?.let(iconCache::get)
        if (key == null || value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                context.packageManager.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap()
                    .also { iconCache.put(key, it) }
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }

    val icon = installedIcon
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = modifier.size(size))
        return
    }
    // Same layout as an adaptive icon: the foreground's middle 72 of 108 units is visible.
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(entry.app.accent)),
        contentAlignment = Alignment.Center,
    ) {
        val res = bundledIcon(entry.app.id)
        if (res != null) {
            Image(
                painterResource(res),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f },
            )
        } else {
            Text(
                entry.app.name.take(1).uppercase(),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontSize = (size.value * 0.42f).sp,
            )
        }
    }
}

/** Placeholder with the icon's footprint, used while nothing is loaded. */
@Composable
fun IconPlaceholder(size: Dp = 56.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}
