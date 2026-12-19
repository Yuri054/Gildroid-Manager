package com.floe.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * One time a song was on. [listenedMs] is how long it actually played; [counted] is whether
 * that was enough to count as a listen (40% of the song or four minutes, as scrobbles count);
 * the rest are skips.
 */
data class Play(
    val songId: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String,
    val albumId: String?,
    val coverArt: String?,
    val genre: String?,
    val durationSec: Int,
    val startedAt: Long,
    val listenedMs: Long,
    val counted: Boolean,
    /** The genre the song's tag gave when it was played, whatever [genre] shows now (see [com.floe.app.api.FloeGenres]). */
    val tagGenre: String? = genre,
    /**
     * Who chose it: "yours" (your own album, playlist, likes or search), "radio" (a radio or mix
     * Floe made), "autoplay" (added by autoplay or Smart Shuffle), or null for listens from
     * before this was kept. A skip means more when Floe chose the song (see [Taste]).
     */
    val context: String? = null,
)

/** A stretch of time to look at, from [start] (inclusive) to [end] (exclusive), in epoch ms. */
data class Period(val key: String, val label: String, val start: Long, val end: Long, val kind: Kind) {
    enum class Kind { WEEK, MONTH, YEAR, ALL }

    companion object {
        fun month(ym: YearMonth, zone: ZoneId = ZoneId.systemDefault()) = Period(
            ym.toString(),
            ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + ym.year,
            ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            Kind.MONTH,
        )

        fun year(year: Int, zone: ZoneId = ZoneId.systemDefault()) = Period(
            year.toString(),
            year.toString(),
            LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(),
            LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(),
            Kind.YEAR,
        )

        /** The last seven days, today included. */
        fun week(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()) = Period(
            "week",
            "Last 7 days",
            today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli(),
            today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            Kind.WEEK,
        )

        val ALL = Period("all", "All time", Long.MIN_VALUE, Long.MAX_VALUE, Kind.ALL)

        /** "2026" or "2026-11", as the Rewind route names them. */
        fun parse(key: String, zone: ZoneId = ZoneId.systemDefault()): Period? = when {
            Regex("""\d{4}""").matches(key) -> year(key.toInt(), zone)
            Regex("""\d{4}-\d{2}""").matches(key) -> runCatching { month(YearMonth.parse(key), zone) }.getOrNull()
            else -> null
        }
    }
}

/** A song, artist, album or genre with how much it was played. */
data class Ranked(
    val key: String,
    val title: String,
    val subtitle: String,
    val coverArt: String?,
    val plays: Int,
    val minutes: Int,
    /** For songs: the song's id; for artists and albums: theirs, to open them. */
    val id: String?,
)

data class StatsResult(
    val period: Period,
    val minutes: Int,
    val plays: Int,
    val skips: Int,
    val songCount: Int,
    val artistCount: Int,
    val topSongs: List<Ranked>,
    val topArtists: List<Ranked>,
    val topAlbums: List<Ranked>,
    val topGenres: List<Ranked>,
    /** Minutes in each hour of the day, 0 to 23. */
    val byHour: List<Int>,
    /** Minutes on each day of the week, Monday first. */
    val byWeekday: List<Int>,
    /** Minutes in each month (for a year) or each day (for a month); empty otherwise. */
    val byPart: List<Int>,
    /** Most days in a row with a listen. */
    val longestStreak: Int,
    /** Artists first heard in this period. */
    val newArtists: List<Ranked>,
    /** The first song played in the period. */
    val first: Play?,
) {
    val isEmpty: Boolean get() = plays == 0
    val peakHour: Int get() = byHour.indices.maxByOrNull { byHour[it] } ?: 0
}

object Stats {
    fun of(all: List<Play>, period: Period, zone: ZoneId = ZoneId.systemDefault(), top: Int = 50): StatsResult {
        val inside = all.filter { it.startedAt >= period.start && it.startedAt < period.end }
        val counted = inside.filter { it.counted }
        fun minutes(ps: List<Play>) = (ps.sumOf { it.listenedMs } / 60_000).toInt()
        fun date(p: Play): LocalDate = Instant.ofEpochMilli(p.startedAt).atZone(zone).toLocalDate()

        fun rank(key: (Play) -> String?, describe: (List<Play>) -> Ranked): List<Ranked> =
            inside.groupBy(key).filterKeys { !it.isNullOrBlank() }.values
                .map(describe)
                .filter { it.plays > 0 }
                // By time listened, so a long song played a few times outranks a short one played
                // a few more; plays break ties.
                .sortedWith(compareByDescending<Ranked> { it.minutes }.thenByDescending { it.plays }.thenBy { it.title.lowercase() })
                .take(top)

        // The picture for a group: its most played song's cover.
        fun cover(ps: List<Play>) = ps.groupBy { it.coverArt }.maxByOrNull { (_, v) -> v.count { it.counted } }?.key

        val songs = rank({ it.songId }) { ps ->
            val p = ps.last()
            Ranked(p.songId, p.title, p.artist, p.coverArt, ps.count { it.counted }, minutes(ps), p.songId)
        }
        val artists = rank({ it.artist.lowercase() }) { ps ->
            val p = ps.last()
            Ranked(p.artist.lowercase(), p.artist, "", cover(ps), ps.count { it.counted }, minutes(ps), ps.firstNotNullOfOrNull { it.artistId })
        }
        val albums = rank({ it.albumId ?: it.album.takeIf(String::isNotBlank)?.let { a -> "${it.artist}|$a" } }) { ps ->
            val p = ps.last()
            Ranked(p.albumId ?: p.album, p.album, p.artist, cover(ps), ps.count { it.counted }, minutes(ps), ps.firstNotNullOfOrNull { it.albumId })
        }
        val genres = rank({ it.genre?.trim()?.lowercase() }) { ps ->
            val p = ps.last()
            Ranked(p.genre!!.trim().lowercase(), p.genre.trim(), "", cover(ps), ps.count { it.counted }, minutes(ps), null)
        }

        val byHour = MutableList(24) { 0L }
        val byWeekday = MutableList(7) { 0L }
        val parts = when (period.kind) {
            Period.Kind.YEAR -> 12
            Period.Kind.MONTH -> YearMonth.from(Instant.ofEpochMilli(period.start).atZone(zone)).lengthOfMonth()
            Period.Kind.WEEK -> 7
            Period.Kind.ALL -> 0
        }
        val byPart = MutableList(parts) { 0L }
        inside.forEach { p ->
            val t = Instant.ofEpochMilli(p.startedAt).atZone(zone)
            byHour[t.hour] += p.listenedMs
            byWeekday[t.dayOfWeek.value - 1] += p.listenedMs
            when (period.kind) {
                Period.Kind.YEAR -> byPart[t.monthValue - 1] += p.listenedMs
                Period.Kind.MONTH -> byPart[t.dayOfMonth - 1] += p.listenedMs
                Period.Kind.WEEK -> {
                    val i = ((p.startedAt - period.start) / 86_400_000L).toInt()
                    if (i in 0 until parts) byPart[i] += p.listenedMs
                }
                Period.Kind.ALL -> Unit
            }
        }

        val days = counted.map(::date).toSortedSet()
        var longest = 0
        var run = 0
        var previous: LocalDate? = null
        for (d in days) {
            run = if (previous != null && previous.plusDays(1) == d) run + 1 else 1
            longest = maxOf(longest, run)
            previous = d
        }

        // Artists whose first listen ever falls in this period.
        val firstHeard = all.filter { it.counted }.groupBy { it.artist.lowercase() }.mapValues { (_, v) -> v.minOf { it.startedAt } }
        val newArtists = if (period.kind == Period.Kind.ALL) emptyList() else
            artists.filter { a -> firstHeard[a.key]?.let { it >= period.start && it < period.end } == true }

        return StatsResult(
            period = period,
            minutes = minutes(inside),
            plays = counted.size,
            skips = inside.size - counted.size,
            songCount = counted.map { it.songId }.distinct().size,
            artistCount = counted.map { it.artist.lowercase() }.distinct().size,
            topSongs = songs,
            topArtists = artists,
            topAlbums = albums,
            topGenres = genres,
            byHour = byHour.map { (it / 60_000).toInt() },
            byWeekday = byWeekday.map { (it / 60_000).toInt() },
            byPart = byPart.map { (it / 60_000).toInt() },
            longestStreak = longest,
            newArtists = newArtists,
            first = counted.minByOrNull { it.startedAt },
        )
    }

    /** Months and years with at least [minPlays] listens, newest first, for Rewind. */
    fun rewinds(all: List<Play>, zone: ZoneId = ZoneId.systemDefault(), minPlays: Int = 10): List<Period> {
        val counted = all.filter { it.counted }
        val months = counted.groupingBy { YearMonth.from(Instant.ofEpochMilli(it.startedAt).atZone(zone)) }.eachCount()
            .filterValues { it >= minPlays }.keys
        val years = counted.groupingBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).year }.eachCount()
            .filterValues { it >= minPlays }.keys
        return (months.map { Period.month(it, zone) } + years.map { Period.year(it, zone) })
            .sortedWith(compareByDescending<Period> { it.end }.thenBy { if (it.kind == Period.Kind.YEAR) 0 else 1 })
    }

    /** A name for when someone listens most. */
    fun listenerKind(peakHour: Int): Pair<String, String> = when (peakHour) {
        in 5..8 -> "Early riser" to "Your music starts with the day."
        in 9..11 -> "Morning person" to "Mornings sound best to you."
        in 12..16 -> "Afternoon regular" to "The afternoon is when it's on."
        in 17..20 -> "Evening listener" to "You wind down with music."
        else -> "Night owl" to "Most of your listening happens after dark."
    }
}
