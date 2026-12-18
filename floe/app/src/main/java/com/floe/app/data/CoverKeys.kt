package com.floe.app.data

import coil.decode.DataSource
import coil.disk.DiskCache
import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import coil.transition.CrossfadeTransition
import coil.transition.Transition
import coil.transition.TransitionTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.floe.app.api.coverCacheKey
import java.util.concurrent.ConcurrentHashMap

/** Keeps server covers under [coverCacheKey], moving over any saved under their full address before. */
class CoverKeys(private val disk: () -> DiskCache?) : Interceptor {
    private val checked: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String ?: return chain.proceed(request)
        val given = request.diskCacheKey
        val key = coverCacheKey(url)
        if (key == url || given != null) {
            // Kept under its address or a name of its own: only the other Floe app's copy to look for.
            val k = given ?: url
            if (checked.add(k)) withContext(Dispatchers.IO) { runCatching { fromSibling(k) } }
            return chain.proceed(request)
        }
        if (checked.add(key)) withContext(Dispatchers.IO) { runCatching { adopt(url, key); fromSibling(key) } }
        return chain.proceed(request.newBuilder().diskCacheKey(key).build())
    }

    /** Copies the other Floe app's cover kept under [key], if this app hasn't got one (see [SharedCache]). */
    private fun fromSibling(key: String) {
        val cache = disk() ?: return
        cache.openSnapshot(key)?.use { return }
        val name = SharedCache.coverFileName(key)
        val data = SharedCache.read("f/covers/$name.1")?.takeIf { it.isNotEmpty() } ?: return
        val metadata = SharedCache.read("f/covers/$name.0") ?: ByteArray(0)
        val editor = cache.openEditor(key) ?: return
        try {
            cache.fileSystem.write(editor.metadata) { write(metadata) }
            cache.fileSystem.write(editor.data) { write(data) }
            editor.commit()
        } catch (e: Exception) {
            editor.abort()
        }
    }

    /** Covers saved before were kept under their address: move one over, so it needn't be fetched again. */
    private fun adopt(url: String, key: String) {
        val cache = disk() ?: return
        cache.openSnapshot(key)?.use { return }
        val old = cache.openSnapshot(url) ?: return
        val copied = old.use {
            val editor = cache.openEditor(key) ?: return
            try {
                cache.fileSystem.copy(old.metadata, editor.metadata)
                cache.fileSystem.copy(old.data, editor.data)
                editor.commit()
                true
            } catch (e: Exception) {
                editor.abort()
                false
            }
        }
        if (copied) cache.remove(url)
    }
}

/** Fades in only what came over the network: a cover from the phone shows at once. */
class NetworkCrossfade(durationMillis: Int) : Transition.Factory {
    private val fade = CrossfadeTransition.Factory(durationMillis)

    override fun create(target: TransitionTarget, result: ImageResult): Transition =
        if (result is SuccessResult && result.dataSource != DataSource.NETWORK) Transition.Factory.NONE.create(target, result)
        else fade.create(target, result)
}

/** How many covers have shown since Floe started, by where they came from. */
data class CoverCounts(val memory: Int = 0, val phone: Int = 0, val downloaded: Int = 0)

/** Counts where each cover a screen shows comes from, so Settings can tell whether saved ones are used. */
object CoverSources : coil.EventListener {
    private val _counts = kotlinx.coroutines.flow.MutableStateFlow(CoverCounts())
    val counts: kotlinx.coroutines.flow.StateFlow<CoverCounts> = _counts

    override fun onSuccess(request: coil.request.ImageRequest, result: SuccessResult) {
        // Save all covers fetches without the memory cache; only count what screens show.
        if (!request.memoryCachePolicy.readEnabled) return
        _counts.value = _counts.value.let {
            when (result.dataSource) {
                DataSource.MEMORY_CACHE, DataSource.MEMORY -> it.copy(memory = it.memory + 1)
                DataSource.DISK -> it.copy(phone = it.phone + 1)
                DataSource.NETWORK -> it.copy(downloaded = it.downloaded + 1)
            }
        }
    }
}
