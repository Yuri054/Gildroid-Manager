package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Episode
import com.floe.app.api.Podcasts
import com.floe.app.api.Show
import com.floe.app.api.ShowFeed
import com.floe.app.api.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Podcasts on the phone (your server has none): the shows you follow, each show's feed as last
 * read, and where you are in each episode. Feeds are read again when they're more than a few
 * hours old, and each day by [ReleaseWorker] when new episode notifications are on.
 */
class PodcastStore(private val app: FloeApp) {
    data class Followed(val show: Show, /** When you followed it (ms). */ val at: Long)

    /** Where you are in an episode: [song] to play it again, [positionMs] into it, and whether it's been heard. */
    data class Progress(val song: Song, val positionMs: Long, val durationMs: Long, val played: Boolean, val at: Long) {
        val fraction get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    }

    private val prefs = app.getSharedPreferences("podcasts", android.content.Context.MODE_PRIVATE)
    private val dir = File(app.filesDir, "podcasts")
    private val gate = Mutex()

    private val _followed = MutableStateFlow(readFollowed())
    /** Shows you follow, the latest followed first. */
    val followed: StateFlow<List<Followed>> = _followed.asStateFlow()

    private val _progress = MutableStateFlow(readProgress())
    /** Episodes you've started or heard, by song id, the latest listened to first. */
    val progress: StateFlow<Map<String, Progress>> = _progress.asStateFlow()

    /** Shows opened lately, followed or not, so their pages open again (after a restart too). */
    private val known = ConcurrentHashMap<String, Show>(readKnown())

    /** Each show's feed as last read, and when. */
    private val feeds = ConcurrentHashMap<String, Pair<ShowFeed, Long>>()
    private val _version = MutableStateFlow(0)
    /** Goes up whenever a feed is read anew, for lists that show episodes. */
    val version: StateFlow<Int> = _version.asStateFlow()

    fun isFollowed(id: String) = _followed.value.any { it.show.id == id }

    fun follow(show: Show) {
        remember(show)
        if (isFollowed(show.id)) return
        _followed.update { listOf(Followed(show, System.currentTimeMillis())) + it }
        writeFollowed()
    }

    fun unfollow(id: String) {
        _followed.update { l -> l.filter { it.show.id != id } }
        writeFollowed()
    }

    /** Shows followed (or with null, let go) on another device, by id, for [Sync]. */
    fun setFollowed(changes: Map<String, Followed?>) {
        changes.values.forEach { f -> if (f != null && known[f.show.id] == null) remember(f.show) }
        _followed.update { l ->
            // One followed here already keeps what its feed said of it.
            val had = l.associateBy { it.show.id }
            (l.filter { it.show.id !in changes } + changes.mapNotNull { (id, f) -> f?.let { had[id]?.copy(at = it.at) ?: it } }).sortedByDescending { it.at }
        }
        writeFollowed()
    }

    /** Places in episodes from another device (null: forgotten there), by song id, for [Sync]. */
    fun setProgress(changes: Map<String, Progress?>) {
        _progress.update { m ->
            (m.filterKeys { it !in changes }.values + changes.values.filterNotNull()).sortedByDescending { it.at }.associateByTo(LinkedHashMap()) { it.song.id }
        }
        writeProgress()
    }

    /** Keeps [show] so its page opens by id. */
    fun remember(show: Show) {
        if (known[show.id] == show) return
        known[show.id] = show
        val kept = known.values.toList().takeLast(200)
        prefs.edit().putString("known", JSONArray(kept.map { it.toJson() }).toString()).apply()
    }

    fun show(id: String): Show? = _followed.value.firstOrNull { it.show.id == id }?.show ?: known[id]

    /** [id]'s feed as last read, from memory or the phone; null if never read. */
    suspend fun cached(id: String): ShowFeed? {
        feeds[id]?.let { return it.first }
        return withContext(Dispatchers.IO) {
            runCatching {
                val f = File(dir, "$id.json")
                if (!f.isFile) return@runCatching null
                val o = JSONObject(f.readText())
                val eps = o.optJSONArray("episodes") ?: JSONArray()
                val feed = ShowFeed(
                    Show.from(o.getJSONObject("show")),
                    (0 until eps.length()).mapNotNull { i -> eps.optJSONObject(i)?.let(::episodeFrom) },
                )
                feeds[id] = feed to f.lastModified()
                feed
            }.getOrNull()
        }
    }

    /** [show]'s feed: read again when [maxAgeMs] old or more, else as kept. */
    suspend fun feed(show: Show, maxAgeMs: Long = 3 * 60 * 60 * 1000L): ShowFeed {
        val have = cached(show.id)
        val age = feeds[show.id]?.second?.let { System.currentTimeMillis() - it } ?: Long.MAX_VALUE
        if (have != null && age < maxAgeMs) return have
        return try {
            gate.withLock { read(show) }
        } catch (e: Exception) {
            have ?: throw e
        }
    }

    private suspend fun read(show: Show): ShowFeed {
        val feed = Podcasts.feed(show)
        feeds[show.id] = feed to System.currentTimeMillis()
        // What the feed says of the show (its own picture, a fuller description) replaces the directory's.
        remember(feed.show)
        if (isFollowed(show.id)) {
            _followed.update { l -> l.map { if (it.show.id == show.id) it.copy(show = feed.show) else it } }
            writeFollowed()
        }
        withContext(Dispatchers.IO) {
            runCatching {
                dir.mkdirs()
                val o = JSONObject().put("show", feed.show.toJson()).put("episodes", JSONArray(feed.episodes.map(::episodeJson)))
                File(dir, "${show.id}.json").writeText(o.toString())
            }
        }
        _version.update { it + 1 }
        return feed
    }

    /** Reads every followed show's feed that's [maxAgeMs] old; gives the episodes that are new since the last look. */
    suspend fun refreshAll(maxAgeMs: Long = 3 * 60 * 60 * 1000L): List<Pair<Show, Episode>> {
        val fresh = ArrayList<Pair<Show, Episode>>()
        for (f in _followed.value) {
            val before = cached(f.show.id)?.episodes?.firstOrNull()?.published ?: f.at
            val feed = runCatching { feed(f.show, maxAgeMs) }.getOrNull() ?: continue
            feed.episodes.filter { it.published > before }.forEach { fresh += feed.show to it }
        }
        return fresh
    }

    /**
     * For notifications: reads every followed show anew and gives the episodes out since the last
     * time this was asked (none the very first time, so following shows doesn't set off a flood).
     */
    suspend fun episodesToAnnounce(): List<Pair<Show, Episode>> {
        val now = System.currentTimeMillis()
        val since = prefs.getLong("announced", 0L)
        refreshAll(0)
        prefs.edit().putLong("announced", now).apply()
        if (since == 0L) return emptyList()
        return _followed.value.flatMap { f ->
            cached(f.show.id)?.episodes.orEmpty()
                .filter { it.published > maxOf(since, f.at) && it.published <= now + 60_000L }
                .map { f.show to it }
        }.sortedByDescending { it.second.published }
    }

    /** New episodes of the shows you follow: out in the last [days] days and not yet heard, newest first. */
    suspend fun newEpisodes(days: Int = 7): List<Pair<Show, Episode>> {
        val since = System.currentTimeMillis() - days * 24 * 60 * 60 * 1000L
        val heard = _progress.value
        return _followed.value.flatMap { f ->
            cached(f.show.id)?.episodes.orEmpty()
                .filter { it.published >= maxOf(since, f.at - 14 * 24 * 60 * 60 * 1000L) }
                .filter { heard[Podcasts.song(f.show, it).id]?.played != true }
                .map { f.show to it }
        }.sortedByDescending { it.second.published }
    }

    /** Notes that episode [song] is at [positionMs]; heard past 95% or within its last minute. */
    fun note(song: Song, positionMs: Long, durationMs: Long) {
        if (!Podcasts.isEpisode(song.id)) return
        val length = if (durationMs > 0) durationMs else song.duration * 1000L
        val played = length > 0 && (positionMs >= length * 0.95 || length - positionMs < 60_000)
        val was = _progress.value[song.id]
        val p = Progress(song, if (played) 0 else positionMs.coerceAtLeast(0), length, played || (was?.played == true && positionMs < 1_000), System.currentTimeMillis())
        _progress.update { m -> linkedMapOf(song.id to p) + (m - song.id) }
        writeProgress()
    }

    fun setPlayed(song: Song, played: Boolean) {
        val was = _progress.value[song.id]
        val p = Progress(song, 0, was?.durationMs ?: song.duration * 1000L, played, System.currentTimeMillis())
        _progress.update { m -> linkedMapOf(song.id to p) + (m - song.id) }
        writeProgress()
    }

    /** Where to start [song]: where you stopped, unless it's been heard. */
    fun startOf(song: Song): Long = _progress.value[song.id]?.takeIf { !it.played }?.positionMs ?: 0L

    private fun episodeJson(e: Episode) = JSONObject().put("guid", e.guid).put("title", e.title).put("published", e.published)
        .put("seconds", e.seconds).put("description", e.description).put("audio", e.audio).put("artwork", e.artwork ?: "")
        .apply { e.chaptersUrl?.let { put("chaptersUrl", it) }; if (e.chapters.isNotEmpty()) put("chapters", com.floe.app.api.Chapters.toJson(e.chapters)) }

    private fun episodeFrom(o: JSONObject) = Episode(
        o.optString("guid"), o.optString("title"), o.optLong("published"), o.optInt("seconds"),
        o.optString("description"), o.optString("audio"), o.optString("artwork").ifEmpty { null },
        o.optString("chaptersUrl").ifEmpty { null }, com.floe.app.api.Chapters.fromKept(o.optJSONArray("chapters")),
    )

    private fun writeFollowed() {
        prefs.edit().putString("followed", JSONArray(_followed.value.map { JSONObject().put("show", it.show.toJson()).put("at", it.at) }).toString()).apply()
    }

    private fun readFollowed(): List<Followed> = runCatching {
        val a = JSONArray(prefs.getString("followed", "[]"))
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Followed(Show.from(it.getJSONObject("show")), it.optLong("at")) } }
    }.getOrDefault(emptyList())

    private fun readKnown(): Map<String, Show> = runCatching {
        val a = JSONArray(prefs.getString("known", "[]"))
        (0 until a.length()).map { Show.from(a.getJSONObject(it)) }.associateBy { it.id }
    }.getOrDefault(emptyMap())

    private fun writeProgress() {
        val kept = _progress.value.values.take(500)
        prefs.edit().putString("progress", JSONArray(kept.map { p ->
            JSONObject().put("song", p.song.toJson()).put("position", p.positionMs).put("duration", p.durationMs).put("played", p.played).put("at", p.at)
        }).toString()).apply()
    }

    private fun readProgress(): Map<String, Progress> = runCatching {
        val a = JSONArray(prefs.getString("progress", "[]"))
        val out = LinkedHashMap<String, Progress>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val song = Song.from(o.getJSONObject("song"))
            out[song.id] = Progress(song, o.optLong("position"), o.optLong("duration"), o.optBoolean("played"), o.optLong("at"))
        }
        out
    }.getOrDefault(emptyMap())
}
