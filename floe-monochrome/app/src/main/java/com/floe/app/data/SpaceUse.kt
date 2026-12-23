package com.floe.app.data

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import com.floe.app.FloeApp
import java.io.File

/** One kind of thing Floe keeps, and the space it takes. */
data class SpacePart(val name: String, val about: String, val bytes: Long)

/** A song's audio on the phone: what it is, if Floe knows, its size, and its quality in kbps (0 as it came). */
data class KeptSong(
    val id: String, val title: String?, val artist: String, val album: String, val albumId: String?,
    val cover: String?, val kbps: Int, val bytes: Long,
)

/** Kept songs added up under one album or artist, or one song. */
data class KeptGroup(val key: String, val title: String, val subtitle: String, val cover: String?, val songs: Int, val bytes: Long)

enum class KeptBy(val label: String) { SONG("Songs"), ALBUM("Albums"), ARTIST("Artists") }

/** Everything Floe has on the phone, for the Storage page's breakdown. */
data class SpaceUse(
    val downloads: List<SpacePart>, val cache: List<SpacePart>, val other: List<SpacePart>,
    val downloaded: List<KeptSong>, val played: List<KeptSong>,
) {
    companion object {
        /** Measures it all: reads the disk, so not on the main thread. */
        @OptIn(UnstableApi::class)
        fun measure(app: FloeApp): SpaceUse {
            val files = app.filesDir
            // What each kept song is: from the downloads, else the listening history.
            val known = HashMap<String, KeptSong>()
            app.podcasts.progress.value.values.forEach { p -> p.song.let { known[it.id] = KeptSong(it.id, it.title, it.artist, it.album, it.albumId, it.coverArt, 0, 0) } }
            runCatching { app.plays.all() }.getOrDefault(emptyList())
                .forEach { known[it.songId] = KeptSong(it.songId, it.title, it.artist, it.album, it.albumId, it.coverArt, 0, 0) }
            app.downloads.info.value.values.forEach { known[it.id] = KeptSong(it.id, it.title, it.artist, it.album, it.albumId, it.coverArt, 0, 0) }

            val downloaded = songsIn(runCatching { app.downloads.cache }.getOrNull(), known)
            val played = songsIn(runCatching { app.musicCache }.getOrNull(), known)

            val answers = sizeOf(files.resolve("responses")) +
                (files.listFiles { f -> f.isDirectory && f.name.startsWith("responses-") }?.sumOf(::sizeOf) ?: 0L)
            val covers = sizeOf(files.resolve("covers"))
            val lyrics = sizeOf(app.cacheDir.resolve("lyrics"))
            val passing = (sizeOf(app.cacheDir) - lyrics).coerceAtLeast(0L)

            val videos = sizeOf(files.resolve("canvas"))
            val shows = sizeOf(files.resolve("podcasts"))
            val credits = sizeOf(files.resolve("credits")) + sizeOf(files.resolve("translations"))
            val history = listOf("plays.db", "plays.db-wal", "plays.db-shm", "plays.db-journal").sumOf { sizeOf(app.getDatabasePath(it)) }
            val monochrome = sizeOf(files.resolve("monochrome"))
            val music = sizeOf(files.resolve("music")) + sizeOf(files.resolve("downloads"))
            val named = answers + covers + videos + shows + credits + music + monochrome
            val rest = (sizeOf(File(app.applicationInfo.dataDir)) - sizeOf(app.cacheDir) - sizeOf(app.codeCacheDir) - named - history).coerceAtLeast(0L)
            val code = sizeOf(File(app.applicationInfo.sourceDir)) + (app.applicationInfo.splitSourceDirs?.sumOf { sizeOf(File(it)) } ?: 0L)

            fun part(name: String, about: String, bytes: Long) = SpacePart(name, about, bytes)
            return SpaceUse(
                downloads = listOf(part("Downloaded music", counted(downloaded.size), downloaded.sumOf { it.bytes })),
                cache = listOf(
                    part("Songs you've played", "${counted(played.size)}, kept to play again without the network", played.sumOf { it.bytes }),
                    part("Covers", "Album covers and artist photos, those from Save all covers too", covers),
                    part("Pages", "Your server's last answers, so pages open at once and offline", answers),
                    part("Lyrics", "Lyrics already looked up", lyrics),
                    part("Temporary files", "Pictures made for sharing and for the player's notification", passing),
                ).sorted(),
                other = listOf(
                    part("The app itself", "Floe as it was installed", code),
                    part("Background videos", "Clips you picked for the player", videos),
                    part("Monochrome's pages", "Albums, artists and songs you've seen from Monochrome", monochrome),
                    part("Podcasts", "Episode lists of the shows you've opened", shows),
                    part("Credits and translations", "Already looked up, kept to show again", credits),
                    part("Listening history", "What your stats and Rewind are made from", history),
                    part("Everything else", "Settings, playlist covers, themes and the like", rest),
                ).sorted(),
                downloaded = downloaded, played = played,
            )
        }

        private fun List<SpacePart>.sorted() = filter { it.bytes > 0 }.sortedByDescending { it.bytes }

        private fun counted(n: Int) = if (n == 1) "1 song" else "$n songs"

        @OptIn(UnstableApi::class)
        private fun songsIn(cache: Cache?, known: Map<String, KeptSong>): List<KeptSong> = cache?.keys?.toList().orEmpty().mapNotNull { key ->
            val bytes = runCatching { cache!!.getCachedSpans(key).sumOf { it.length } }.getOrDefault(0L)
            if (bytes <= 0) null else song(key, bytes, known)
        }

        /** The song kept under [key] ("id@kbps"), as [known] has it. */
        fun song(key: String, bytes: Long, known: Map<String, KeptSong>): KeptSong {
            val id = key.substringBeforeLast('@')
            val kbps = key.substringAfterLast('@', "0").toIntOrNull() ?: 0
            return known[id]?.copy(kbps = kbps, bytes = bytes) ?: KeptSong(id, null, "", "", null, null, kbps, bytes)
        }

        /** [songs] added up [by] song, album or artist, the biggest first; ones Floe can't name go together, last. */
        fun grouped(songs: List<KeptSong>, by: KeptBy): List<KeptGroup> {
            val (named, unnamed) = songs.partition { it.title != null }
            fun group(key: String, title: String, subtitle: String, of: List<KeptSong>) =
                KeptGroup(key, title, subtitle, of.firstNotNullOfOrNull { it.cover }, of.size, of.sumOf { it.bytes })
            val groups = when (by) {
                // One song can be kept at two qualities.
                KeptBy.SONG -> named.groupBy { it.id }.map { (id, s) ->
                    val quality = s.map { it.kbps }.distinct().joinToString(" and ") { if (it == 0) "Original" else "$it kbps" }
                    group(id, s[0].title!!, listOf(s[0].artist, quality).filter { it.isNotBlank() }.joinToString(" • "), s)
                }
                KeptBy.ALBUM -> named.groupBy { it.albumId ?: "${it.artist}\n${it.album}" }.map { (id, s) ->
                    val songsIn = s.distinctBy { it.id }.size
                    group(id, s[0].album.ifBlank { "No album" }, listOf(s[0].artist, counted(songsIn)).filter { it.isNotBlank() }.joinToString(" • "), s)
                }
                KeptBy.ARTIST -> named.groupBy { it.artist.lowercase() }.map { (id, s) ->
                    group(id, s[0].artist.ifBlank { "Unknown artist" }, counted(s.distinctBy { it.id }.size), s)
                }
            }.sortedByDescending { it.bytes }
            return if (unnamed.isEmpty()) groups
            else groups + group("\nunnamed", "Other songs", "${counted(unnamed.distinctBy { it.id }.size)} not in your listening history", unnamed)
        }

        fun sizeOf(file: File): Long = runCatching { file.walkBottomUp().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
    }
}
