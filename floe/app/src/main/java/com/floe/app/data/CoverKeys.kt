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
        val key = coverCacheKey(url)
        if (key == url || request.diskCacheKey != null) return chain.proceed(request)
        if (checked.add(key)) withContext(Dispatchers.IO) { runCatching { adopt(url, key) } }
        return chain.proceed(request.newBuilder().diskCacheKey(key).build())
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
