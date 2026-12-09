package com.mule.app.audio

/** Works out a tempo from taps: the average gap between the last few taps. */
class TapTempo(
    private val maxGapMs: Long = 2000,
    private val keep: Int = 6,
    private val min: Int = 30,
    private val max: Int = 300,
) {
    private val taps = ArrayDeque<Long>()

    /** Records a tap at [nowMs]; returns the tempo once there are two taps, else null. */
    fun tap(nowMs: Long): Int? {
        if (taps.isNotEmpty() && nowMs - taps.last() > maxGapMs) taps.clear()
        taps.addLast(nowMs)
        while (taps.size > keep) taps.removeFirst()
        if (taps.size < 2) return null
        val gap = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
        return (60_000 / gap).toInt().coerceIn(min, max)
    }
}
