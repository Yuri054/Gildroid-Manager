package com.floe.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The odder, more personal numbers a Rewind tells, on top of [StatsResult]. */
data class RewindFacts(
    /** The song played most times in one day, that day, and how many times (3 or more). */
    val onRepeat: Repeat?,
    /** The longest stretch of listening without a break of more than 15 minutes. */
    val session: Session?,
    /** Of everything that started, the share that was skipped, 0 to 1. */
    val skipRate: Float,
    /** The song skipped most (3 or more skips), with how many. */
    val mostSkipped: Pair<Ranked, Int>?,
    /** The artist with the most different songs heard, and how many. */
    val deepDive: Pair<Ranked, Int>?,
    /** The latest listen past midnight (midnight to 5 am), if there was one. */
    val lateNight: Play?,
    /** Share of the listening that fell on a Saturday or Sunday, 0 to 1. */
    val weekendShare: Float,
    /** Different songs per play, 0 to 1: high is an explorer, low is loyal. */
    val variety: Float,
    /** Minutes in the period before this one (last month, last year); null when there was none. */
    val previousMinutes: Int?,
    /** Minutes a day, on the days there was any listening. */
    val minutesPerActiveDay: Int,
    /** Days with any listening. */
    val activeDays: Int,
) {
    data class Repeat(val song: Play, val date: LocalDate, val times: Int)
    data class Session(val date: LocalDate, val startHour: Int, val minutes: Int, val songs: Int)

    /** A name for how someone listens, and a line about it. */
    val listenerStyle: Pair<String, String>
        get() = when {
            variety >= 0.6f -> "Explorer" to "You rarely played the same song twice. Always on to the next thing."
            variety <= 0.3f -> "Loyalist" to "When you find a song you love, you stay with it."
            else -> "All-rounder" to "Half old favourites, half something new."
        }
}

object Rewinds {
    fun facts(all: List<Play>, period: Period, s: StatsResult, zone: ZoneId = ZoneId.systemDefault()): RewindFacts {
        val inside = all.filter { it.startedAt >= period.start && it.startedAt < period.end }
        val counted = inside.filter { it.counted }
        fun date(p: Play): LocalDate = Instant.ofEpochMilli(p.startedAt).atZone(zone).toLocalDate()

        val onRepeat = counted.groupBy { date(it) to it.songId }
            .maxByOrNull { (_, v) -> v.size }
            ?.takeIf { (_, v) -> v.size >= 3 }
            ?.let { (k, v) -> RewindFacts.Repeat(v.last(), k.first, v.size) }

        // Sessions: plays that follow one another with under 15 minutes between.
        var best: RewindFacts.Session? = null
        var startAt = 0L
        var ms = 0L
        var count = 0
        var lastEnd = Long.MIN_VALUE
        fun close() {
            val minutes = (ms / 60_000).toInt()
            if (count > 0 && minutes > (best?.minutes ?: 0)) {
                val t = Instant.ofEpochMilli(startAt).atZone(zone)
                best = RewindFacts.Session(t.toLocalDate(), t.hour, minutes, count)
            }
        }
        inside.sortedBy { it.startedAt }.forEach { p ->
            if (lastEnd == Long.MIN_VALUE || p.startedAt - lastEnd > 15 * 60_000L) {
                close()
                startAt = p.startedAt; ms = 0L; count = 0
            }
            ms += p.listenedMs
            if (p.counted) count++
            lastEnd = maxOf(lastEnd, p.startedAt + p.listenedMs)
        }
        close()

        val skipped = inside.filter { !it.counted }
        val mostSkipped = skipped.groupBy { it.songId }.maxByOrNull { it.value.size }
            ?.takeIf { it.value.size >= 3 }
            ?.let { (_, v) ->
                val p = v.last()
                Ranked(p.songId, p.title, p.artist, p.coverArt, 0, 0, p.songId) to v.size
            }

        val deep = counted.groupBy { it.artist.lowercase() }
            .mapValues { (_, v) -> v.map { it.songId }.distinct().size }
            .maxByOrNull { it.value }
            ?.takeIf { it.value >= 3 }
            ?.let { (key, n) -> (s.topArtists.firstOrNull { it.key == key } ?: return@let null) to n }

        val lateNight = inside.filter { Instant.ofEpochMilli(it.startedAt).atZone(zone).hour in 0..4 }
            .maxByOrNull { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalTime() }

        val total = s.byWeekday.sum()
        val weekend = if (total > 0) (s.byWeekday[5] + s.byWeekday[6]).toFloat() / total else 0f
        val variety = if (s.plays > 0) s.songCount.toFloat() / s.plays else 0f

        val before = when (period.kind) {
            Period.Kind.MONTH -> Period.month(YearMonth.from(Instant.ofEpochMilli(period.start).atZone(zone)).minusMonths(1), zone)
            Period.Kind.YEAR -> Period.year(Instant.ofEpochMilli(period.start).atZone(zone).year - 1, zone)
            else -> null
        }
        val previous = before?.let { b ->
            all.filter { it.startedAt >= b.start && it.startedAt < b.end }.sumOf { it.listenedMs }
        }?.let { (it / 60_000).toInt() }?.takeIf { it > 0 }

        val days = inside.map(::date).distinct().size

        return RewindFacts(
            onRepeat = onRepeat,
            session = best?.takeIf { it.minutes >= 30 },
            skipRate = if (inside.isNotEmpty()) skipped.size.toFloat() / inside.size else 0f,
            mostSkipped = mostSkipped,
            deepDive = deep,
            lateNight = lateNight,
            weekendShare = weekend,
            variety = variety,
            previousMinutes = previous,
            minutesPerActiveDay = if (days > 0) s.minutes / days else 0,
            activeDays = days,
        )
    }
}
