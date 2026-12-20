package com.floe.app.data

import com.floe.app.api.Song
import java.time.LocalDate
import java.time.YearMonth

/** A name and how many songs it has, with a picture and where to go for some. */
/** [fallback] is a picture to show if [coverArt] won't load: an artist's album cover, when the server has no picture of them. */
data class Counted(val name: String, val songs: Int, val coverArt: String? = null, val id: String? = null, val extra: Int = 0, val fallback: String? = null)

/** What's on the server, worked out from every song on it. */
class CollectionStats(
    val songs: Int,
    val albums: Int,
    val artists: Int,
    val seconds: Long,
    val bytes: Long,
    /** Month by month from the first song added to this month, and how many songs there were by its end. */
    val months: List<YearMonth>,
    val cumulative: List<Int>,
    val addedPerMonth: List<Int>,
    val biggestDay: Pair<LocalDate, Int>?,
    val addedThisMonth: Int,
    val addedThisYear: Int,
    val firstAdded: LocalDate?,
    /** Songs by the decade they came out ("1980s"), oldest first. */
    val decades: List<Counted>,
    val oldest: Song?,
    val newestYear: Int?,
    val medianYear: Int?,
    val genres: List<Counted>,
    val genreCount: Int,
    val topArtists: List<Counted>,
    val formats: List<Counted>,
    val losslessShare: Float,
    val averageKbps: Int,
    /** Songs by length: the labels and how many fall in each. */
    val lengths: List<Counted>,
    val longest: Song?,
    val shortest: Song?,
    val averageSeconds: Int,
    val biggestAlbum: Counted?,
    val longestAlbum: Counted?,
) {
    companion object {
        private val lossless = setOf("flac", "wav", "aiff", "aif", "ape", "wv", "dsf", "dff", "alac")

        /** [songs] with any that have no added date given their album's ([albumAdded], by album id). */
        fun withAlbumDates(songs: List<Song>, albumAdded: Map<String, String>): List<Song> =
            songs.map { s -> if (s.created.isEmpty()) s.albumId?.let(albumAdded::get)?.let { s.copy(created = it) } ?: s else s }

        fun date(iso: String): LocalDate? = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()

        fun of(all: List<Song>, today: LocalDate = LocalDate.now()): CollectionStats {
            val added = all.mapNotNull { s -> date(s.created)?.let { s to it } }
            val firstAdded = added.minOfOrNull { it.second }
            val thisMonth = YearMonth.from(today)
            val months = if (firstAdded == null) emptyList() else generateSequence(YearMonth.from(firstAdded)) { it.plusMonths(1) }.takeWhile { !it.isAfter(thisMonth) }.toList()
            val perMonth = added.groupingBy { YearMonth.from(it.second) }.eachCount()
            val addedPerMonth = months.map { perMonth[it] ?: 0 }
            var running = 0
            val cumulative = addedPerMonth.map { running += it; running }
            val biggestDay = added.groupingBy { it.second }.eachCount().maxByOrNull { it.value }?.toPair()

            val years = all.mapNotNull { it.year?.takeIf { y -> y in 1000..2999 } }.sorted()
            val decades = years.groupingBy { it / 10 * 10 }.eachCount().toSortedMap().map { (d, n) -> Counted("${d}s", n) }

            val genres = all.mapNotNull { it.genre?.trim()?.takeIf { g -> g.isNotEmpty() } }.groupingBy { it }.eachCount()
            val artistGroups = all.filter { it.artist.isNotBlank() }.groupBy { it.artist.trim().lowercase() }
            val topArtists = artistGroups.values.sortedByDescending { it.size }.take(5).map { g ->
                val first = g.first()
                Counted(
                    first.artist,
                    g.size,
                    first.artistId?.let { com.floe.app.api.AlbumCovers.ofArtist(it) ?: com.floe.app.api.ServerLinks.artistCover(it) } ?: first.coverArt,
                    first.artistId,
                    g.mapNotNull { it.albumId }.distinct().size,
                    fallback = g.groupingBy { it.coverArt }.eachCount().filterKeys { it != null }.maxByOrNull { it.value }?.key,
                )
            }
            val formats = all.groupingBy { (it.suffix ?: "?").lowercase() }.eachCount().entries.sortedByDescending { it.value }
                .map { Counted(if (it.key == "?") "Unknown" else it.key.uppercase(), it.value) }
            val rates = all.mapNotNull { it.bitRate?.takeIf { r -> r > 0 } }

            val timed = all.filter { it.duration > 0 }
            val buckets = listOf(0 to "Under 2 min", 120 to "2–3", 180 to "3–4", 240 to "4–5", 300 to "5–7", 420 to "7–10", 600 to "10+ min")
            val lengths = buckets.mapIndexed { i, (from, label) ->
                val to = buckets.getOrNull(i + 1)?.first ?: Int.MAX_VALUE
                Counted(label, timed.count { it.duration in from until to })
            }
            val albumGroups = all.filter { it.albumId != null }.groupBy { it.albumId!! }
            fun albumOf(g: List<Song>, n: Int) = g.first().let { Counted(it.album, n, it.coverArt, it.albumId, 0) }

            return CollectionStats(
                songs = all.size,
                albums = albumGroups.size,
                artists = artistGroups.size,
                seconds = all.sumOf { it.duration.toLong() },
                bytes = all.sumOf { it.size },
                months = months,
                cumulative = cumulative,
                addedPerMonth = addedPerMonth,
                biggestDay = biggestDay,
                addedThisMonth = perMonth[thisMonth] ?: 0,
                addedThisYear = added.count { it.second.year == today.year },
                firstAdded = firstAdded,
                decades = decades,
                oldest = all.filter { (it.year ?: 0) in 1000..2999 }.minByOrNull { it.year!! },
                newestYear = years.lastOrNull(),
                medianYear = years.getOrNull(years.size / 2),
                genres = genres.entries.sortedByDescending { it.value }.take(8).map { Counted(it.key, it.value) },
                genreCount = genres.size,
                topArtists = topArtists,
                formats = formats,
                losslessShare = if (all.isEmpty()) 0f else all.count { (it.suffix ?: "").lowercase() in lossless }.toFloat() / all.size,
                averageKbps = if (rates.isEmpty()) 0 else rates.average().toInt(),
                lengths = lengths,
                longest = timed.maxByOrNull { it.duration },
                shortest = timed.minByOrNull { it.duration },
                averageSeconds = if (timed.isEmpty()) 0 else (timed.sumOf { it.duration.toLong() } / timed.size).toInt(),
                biggestAlbum = albumGroups.values.maxByOrNull { it.size }?.let { albumOf(it, it.size) },
                longestAlbum = albumGroups.values.maxByOrNull { g -> g.sumOf { it.duration } }?.let { g -> albumOf(g, g.size).copy(extra = g.sumOf { it.duration }) },
            )
        }
    }
}
