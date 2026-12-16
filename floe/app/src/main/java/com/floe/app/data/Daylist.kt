package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Song
import com.floe.app.player.PlaySource
import com.floe.app.player.Radio
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * A daylist, after Spotify's: a mix for this part of the day, from what you've played at this
 * time of day over the last three months, topped up with songs like those. Named after its
 * top genres, the day and the time ("indie electronic tuesday evening"); it changes as the day
 * goes on.
 */
data class Daylist(
    val name: String,
    /** "morning", "afternoon", "evening" or "late night". */
    val part: String,
    val seeds: List<Song>,
    val covers: List<String>,
    /** The day, as a heading says it ("Wednesday"). */
    val day: String = "",
    /** The artists you play most at this time of day, for their mixes: one song of each. */
    val artists: List<Song> = emptyList(),
) {
    companion object {
        private const val DAYS = 90L
        private const val DAY = 24 * 60 * 60_000L

        fun partOf(hour: Int): String = when (hour) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..20 -> "evening"
            else -> "late night"
        }

        /** The daylist for now, from [plays]; null with too little listening to go on. */
        fun of(plays: List<Play>, now: Calendar = Calendar.getInstance()): Daylist? {
            val part = partOf(now.get(Calendar.HOUR_OF_DAY))
            val since = now.timeInMillis - DAYS * DAY
            val at = Calendar.getInstance()
            val recent = plays.filter { it.startedAt >= since && it.counted }
            val here = recent.filter { p -> at.timeInMillis = p.startedAt; partOf(at.get(Calendar.HOUR_OF_DAY)) == part }
            // Too little at this time of day: all your recent listening will do.
            val pool = if (here.size >= 15) here else recent
            if (pool.size < 5) return null
            val top = pool.groupBy { it.songId }.values.sortedByDescending { it.size }.take(20).map { it.first() }
            val genres = pool.mapNotNull { it.genre?.trim()?.lowercase()?.takeIf { g -> g.isNotEmpty() } }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(2).map { it.key }
            val dayName = now.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, Locale.getDefault()).orEmpty()
            val day = dayName.lowercase()
            val name = (genres + listOf(day, part)).filter { it.isNotEmpty() }.joinToString(" ")
            fun Play.song() = Song(
                id = songId, title = title, artist = artist, artistId = artistId, album = album,
                albumId = albumId, coverArt = coverArt, duration = durationSec, genre = genre,
            )
            return Daylist(
                name, part,
                seeds = top.map { it.song() },
                covers = top.mapNotNull { it.coverArt }.distinct().take(4),
                day = dayName.replaceFirstChar { it.titlecase(Locale.getDefault()) },
                artists = pool.filter { it.artist.isNotBlank() }.groupBy { it.artistId ?: it.artist.lowercase() }.values
                    .sortedByDescending { it.size }.take(5).map { plays -> plays.first().song() },
            )
        }

        /** Plays [daylist]: some of its songs, then songs like them, endlessly (as a radio). */
        fun play(app: FloeApp, daylist: Daylist) {
            val api = app.api ?: return
            app.scope.launch {
                val mine = daylist.seeds.shuffled().take(10)
                val like = runCatching {
                    Radio.songs(api, Radio.of(daylist.name, daylist.seeds), daylist.seeds.mapTo(HashSet()) { it.id }, 20)
                }.getOrDefault(emptyList())
                // Yours and new ones, taking turns.
                val mixed = buildList {
                    val a = mine.iterator(); val b = like.iterator()
                    while (a.hasNext() || b.hasNext()) {
                        if (a.hasNext()) add(a.next())
                        if (b.hasNext()) add(b.next())
                        if (b.hasNext()) add(b.next())
                    }
                }
                if (mixed.isEmpty()) app.say("Couldn't make your daylist")
                else app.player.play(mixed, source = PlaySource("Radio", "daylist • ${daylist.name}"))
            }
        }
    }
}
