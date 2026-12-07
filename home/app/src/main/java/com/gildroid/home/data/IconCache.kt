package com.gildroid.home.data

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * App icons, drawn once at the size they're shown and kept in memory, so scrolling
 * the drawer never draws an icon twice. Sized to a share of the app's memory and
 * trimmed when the system runs low.
 */
class IconCache(
    private val context: Context,
    private val infoFor: (LaunchableApp) -> LauncherActivityInfo?,
) {
    private val maxBytes = (Runtime.getRuntime().maxMemory() / 6).coerceAtMost(64L * 1024 * 1024).toInt()

    private val cache = object : LruCache<String, ImageBitmap>(maxBytes) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    private val _version = MutableStateFlow(0)
    /** Goes up when icons were dropped because their app changed, so they're drawn again. */
    val version: StateFlow<Int> = _version.asStateFlow()

    fun peek(app: LaunchableApp, px: Int): ImageBitmap? = cache.get(cacheKey(app, px))

    suspend fun load(app: LaunchableApp, px: Int): ImageBitmap? {
        cache.get(cacheKey(app, px))?.let { return it }
        return withContext(iconDispatcher) {
            cache.get(cacheKey(app, px)) ?: runCatching {
                val info = infoFor(app) ?: return@runCatching null
                render(info.getBadgedIcon(context.resources.displayMetrics.densityDpi), px)
            }.getOrNull()?.also { cache.put(cacheKey(app, px), it) }
        }
    }

    /** Draws icons ahead of time, for what's about to be on screen. */
    suspend fun preload(apps: List<LaunchableApp>, px: Int) {
        for (app in apps) load(app, px)
    }

    fun evict(packageName: String) {
        val prefix = "$packageName/"
        val gone = cache.snapshot().keys.filter { it.startsWith(prefix) }
        if (gone.isEmpty()) return
        gone.forEach(cache::remove)
        _version.value++
    }

    fun trim(fraction: Float) {
        cache.trimToSize((cache.size() * fraction).toInt())
    }

    private fun cacheKey(app: LaunchableApp, px: Int) = "${app.key}@$px"

    companion object {
        /** A few threads: icon loading is mostly binder calls and decoding. */
        @OptIn(ExperimentalCoroutinesApi::class)
        private val iconDispatcher = Dispatchers.IO.limitedParallelism(4)

        fun render(drawable: Drawable, px: Int): ImageBitmap {
            val bitmap = drawable.toBitmap(px, px, Bitmap.Config.ARGB_8888)
            bitmap.prepareToDraw()
            return bitmap.asImageBitmap()
        }
    }
}
