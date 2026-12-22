package com.floe.app.data

import android.content.Context
import com.floe.app.FloeApp
import com.floe.app.api.Audiobooks
import com.floe.app.api.ServerLinks
import com.floe.app.api.Song
import com.floe.app.api.Subsonic
import com.floe.app.connect.ThisDevice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pick up where you left off: what's playing here is kept on your server (its saved play queue,
 * `savePlayQueue`), and when Floe opens, what another device was playing since is offered to carry
 * on. The server keeps one queue for each person and says which app saved it, so each device
 * signs its own with a name ("Floe on Pixel 8") it can tell apart.
 *
 * Only your home server's own songs go in it: a queue with others in it is kept without them, and
 * audiobooks, podcasts and radio stations aren't kept.
 */
class HandOver(private val app: FloeApp) {
    /** Another device's queue, [songs] with the one at [index] on, [positionMs] into it. */
    class Offer(val from: String, val songs: List<Song>, val index: Int, val positionMs: Long, val changed: String) {
        val current get() = songs[index]
    }

    private val prefs = app.getSharedPreferences("hand-over", Context.MODE_PRIVATE)
    private val _offer = MutableStateFlow<Offer?>(null)
    /** What another device was playing, to carry on here; null when there's nothing newer. */
    val offer: StateFlow<Offer?> = _offer.asStateFlow()

    private val gate = Mutex()
    private var lookedAt = 0L
    private var saved: String? = null

    /** The name this device's queue is saved under. The end tells apart two phones of one kind. */
    private val signature: String by lazy {
        val name = ThisDevice.name(app).filter { it.code in 32..126 }.trim().take(40).ifEmpty { "Android" }
        "Floe on $name #${ThisDevice.id(app).take(4)}"
    }

    private fun server(): Subsonic? = app.settings.server.value?.let { Subsonic(it) }

    /** Keeps what's playing on the server: the songs around the one that's on. */
    fun save(queue: SavedQueue) {
        prefs.edit().putLong("played", System.currentTimeMillis()).apply()
        if (!app.settings.handOver.value || com.floe.app.api.Reach.offline.value) return
        val now = queue.songs.getOrNull(queue.index) ?: return
        if (!mine(now)) return
        val from = (queue.index - BEFORE).coerceAtLeast(0)
        val near = queue.songs.subList(from, minOf(queue.songs.size, queue.index + AFTER))
        val songs = near.filter(::mine)
        // Paused where it was already saved: nothing new to say.
        val what = songs.joinToString(",") { it.id } + "|" + now.id + "|" + queue.positionMs / 1000
        if (what == saved) return
        saved = what
        val api = server() ?: return
        app.scope.launch {
            gate.withLock {
                try {
                    api.post(
                        "savePlayQueue",
                        songs.map { "id" to it.id } + listOf("current" to now.id, "position" to queue.positionMs),
                        client = signature,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Not every server keeps one, and it's tried again at the next save.
                    saved = null
                }
            }
        }
    }

    private fun mine(s: Song) = ServerLinks.keyOf(s.id).isEmpty() && !Audiobooks.isSpoken(s.id) && !s.id.startsWith("mc:")

    /** Asks the server whether another device has played since this one; at most once a minute. */
    fun look() {
        if (!app.settings.handOver.value) { _offer.value = null; return }
        val now = System.currentTimeMillis()
        if (now - lookedAt < 60_000) return
        lookedAt = now
        val api = server() ?: return
        app.scope.launch {
            val q = try {
                api.call("getPlayQueue").optJSONObject("playQueue")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lookedAt = 0
                null
            } ?: return@launch
            val by = q.optString("changedBy")
            val changed = q.optString("changed")
            val at = runCatching { java.time.OffsetDateTime.parse(changed).toInstant().toEpochMilli() }.getOrNull() ?: return@launch
            val list = q.optJSONArray("entry") ?: return@launch
            // This device's own, one said no to, an old one, or from before the last thing played here.
            if (by == signature || changed == prefs.getString("dismissed", null) || now - at > KEEP_MS) return@launch
            if (at < prefs.getLong("played", 0L) || app.player.state.value.playing) return@launch
            val songs = (0 until list.length()).mapNotNull { i -> list.optJSONObject(i)?.let { runCatching { Song.from(it) }.getOrNull() } }
            if (songs.isEmpty()) return@launch
            val index = songs.indexOfFirst { it.id == q.optString("current") }.coerceAtLeast(0)
            // What's here already, in the same place.
            val here = app.player.state.value.current
            val position = q.optLong("position").coerceAtLeast(0)
            if (here?.id == songs[index].id && kotlin.math.abs(app.player.positionMs() - position) < 5_000) return@launch
            _offer.value = Offer(from(by), songs, index, position, changed)
        }
    }

    /** "Pixel 8" from "Floe on Pixel 8 #1a2b"; another app's own name as it is. */
    private fun from(client: String): String =
        client.removePrefix("Floe on ").replace(Regex(" #[0-9a-f]{4}$"), "").ifBlank { "another device" }

    /** Carries on with what the other device was playing. */
    fun accept() {
        val o = _offer.value ?: return
        forget(o)
        app.player.play(o.songs, o.index, startMs = o.positionMs)
    }

    fun dismiss() { _offer.value?.let(::forget) }

    /** Playing something else here answers the offer. */
    fun playedHere() { if (_offer.value != null) dismiss() }

    private fun forget(o: Offer) {
        prefs.edit().putString("dismissed", o.changed).apply()
        _offer.value = null
    }

    private companion object {
        const val BEFORE = 50
        const val AFTER = 150
        /** An older queue than this isn't worth offering. */
        const val KEEP_MS = 14 * 24 * 60 * 60_000L
    }
}
