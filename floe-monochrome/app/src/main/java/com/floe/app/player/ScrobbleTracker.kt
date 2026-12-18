package com.floe.app.player

/**
 * Decides when a song counts as listened to: once it has played for 40% of its length or
 * four minutes, whichever is first, so a song skipped after that still counts. Only songs
 * longer than 30 seconds are sent to the server. Time only counts while it's actually playing, so pausing or seeking
 * ahead doesn't count. [clock] is in milliseconds.
 */
class ScrobbleTracker(private val clock: () -> Long) {
    var songId: String? = null
        private set
    /** When the current song started, for the scrobble's timestamp (whatever clock [start] was given). */
    var startedAt: Long = 0
        private set
    private var durationMs = 0L
    private var playedMs = 0L
    private var playingSince: Long? = null
    private var submitted = false

    fun start(id: String, durationSec: Int, wallClockMs: Long, playing: Boolean) {
        songId = id
        startedAt = wallClockMs
        durationMs = durationSec * 1000L
        playedMs = 0
        submitted = false
        playingSince = if (playing) clock() else null
    }

    fun setPlaying(playing: Boolean) {
        val since = playingSince
        if (playing && since == null) playingSince = clock()
        if (!playing && since != null) {
            playedMs += clock() - since
            playingSince = null
        }
    }

    fun playedMs(): Long = playedMs + (playingSince?.let { clock() - it } ?: 0)

    fun threshold(): Long = if (durationMs <= 0) 4 * 60_000L else minOf(durationMs * 2 / 5, 4 * 60_000L)

    /** Whether what's played so far counts as a listen (for stats): the mark, which is 40% for a very short song too. */
    fun counts(): Boolean = playedMs() >= threshold()

    /** The song to submit, the first time it passes the mark; otherwise null. */
    fun due(): String? {
        val id = songId ?: return null
        if (submitted) return null
        if (durationMs in 1..30_000) return null
        if (playedMs() < threshold()) return null
        submitted = true
        return id
    }
}
