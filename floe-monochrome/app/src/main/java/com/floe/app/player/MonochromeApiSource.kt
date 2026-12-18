package com.floe.app.player

import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.floe.app.api.Monochrome
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.io.InterruptedIOException

/**
 * Streams Monochrome songs the way its official API asks, when Floe uses it
 * ([Monochrome.useApi]). The player is given each song's unresolved play address
 * ([Monochrome.unresolvedStreamUrl]); the link is asked for only when the song opens, since the
 * API's links are short-lived, and kept for seeks while it lasts.
 *
 * How each link went is reported to Monochrome ([Monochrome.report]). A link that fails is
 * reported and another source is asked for (`failed=`); an expired one (410) is swapped for a
 * new one. Three goes, then the song fails. Any other address goes straight through.
 */
@OptIn(UnstableApi::class)
class MonochromeApiSource(
    private val upstream: DataSource,
    private val onProblem: (String) -> Unit = {},
) : DataSource {

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        val wanted = if (Monochrome.useApi()) Monochrome.unresolvedOf(dataSpec.uri.toString()) else null
        if (wanted == null) return upstream.open(dataSpec)
        val (raw, quality) = wanted
        var url = runBlocking { Monochrome.apiStream(raw, quality) } ?: run {
            onProblem(Monochrome.cantStart("song"))
            throw IOException("Monochrome gave no stream for $raw")
        }
        var tries = 0
        while (true) {
            val started = SystemClock.elapsedRealtime()
            try {
                val length = upstream.open(dataSpec.buildUpon().setUri(Uri.parse(url)).build())
                Monochrome.report(url, ok = true, ms = SystemClock.elapsedRealtime() - started)
                return length
            } catch (e: InterruptedIOException) {
                throw e // the player stopped wanting it: not the source's fault
            } catch (e: IOException) {
                runCatching { upstream.close() }
                val ms = SystemClock.elapsedRealtime() - started
                val code = (e as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                if (++tries >= 3) {
                    Monochrome.report(url, ok = false, ms = ms)
                    throw e
                }
                url = runBlocking {
                    if (code == 410) Monochrome.apiStream(raw, quality, fresh = true)
                    else Monochrome.retryStream(raw, quality, url, ms)
                } ?: throw e
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = upstream.read(buffer, offset, length)

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()

    /** Wraps [upstream]'s sources. */
    class Factory(private val upstream: DataSource.Factory, private val onProblem: (String) -> Unit = {}) : DataSource.Factory {
        override fun createDataSource(): DataSource = MonochromeApiSource(upstream.createDataSource(), onProblem)
    }
}
