package com.floe.app.player

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.floe.app.FloeApp
import com.floe.app.api.Audiobooks
import com.floe.app.api.Gemini
import com.floe.app.api.Song
import com.floe.app.data.Daylist
import com.floe.app.data.Play
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * The DJ: sets of a few songs, each with something in common (what you've had on repeat, an old
 * favourite, an artist, a genre, something new), one after another for as long as you listen. A
 * line about each is said over its first moments by the phone's own voice, the music turned down
 * under it. Gemini writes the lines when you've given Floe a key; otherwise Floe has its own.
 */
class Dj(private val app: FloeApp) {
    /** Songs with something in common; [about] says what, to whoever writes the line, and [line] says it plainly. */
    private class SetOf(val kind: String, val about: String, val line: String, val songs: List<Song>)

    /** What's said as a song starts, by its id. */
    private val lines = HashMap<String, String>()
    /** Kinds of set lately played, the latest last, so they take turns. */
    private val lately = ArrayDeque<String>()
    /** Songs already in a set since the DJ started. */
    private val used = HashSet<String>()
    private var making: Job? = null
    private var talking: Job? = null

    val playing: Boolean get() = isDj(app.player.state.value.source)

    /** Starts the DJ. */
    fun start() {
        used.clear()
        lines.clear()
        making?.cancel()
        making = app.scope.launch {
            // The voice takes a moment to wake: it does while the first set's made.
            if (app.settings.djVoice.value) voice()
            val set = make(first = true, quick = true)
            if (set == null) app.say("The DJ needs a few more listens first to know what you like")
            else {
                // Its sets are in an order already.
                app.player.setShuffle(false)
                app.player.play(set.songs, source = SOURCE)
            }
        }
    }

    /** Something different, now. */
    fun change() {
        if (making?.isActive == true) return
        making = app.scope.launch {
            val set = make(first = false, quick = true)
            if (set == null || !playing) { if (set == null) app.say("Couldn't find another set"); return@launch }
            app.player.clearUpcoming()
            app.player.addToQueue(set.songs)
            app.player.next()
        }
    }

    /** A song has started ([PlaybackService] says so): says its line, and has the next set ready in time. */
    fun onSong(id: String) {
        hush()
        if (!playing) return
        lines.remove(id)?.let(::talk)
        val s = app.player.state.value
        val at = s.order.indexOfFirst { s.queue.getOrNull(it)?.id == id }
        if (at < 0 || s.order.size - 1 - at > 1 || making?.isActive == true) return
        making = app.scope.launch {
            val set = make(first = false, quick = false) ?: return@launch
            if (playing) app.player.addToQueue(set.songs)
        }
    }

    // Making a set.

    private fun ok(id: String) = !Audiobooks.isSpoken(id) && canPlay(id)

    /** Whether [id] can play: Monochrome's songs only while it's on. */
    private fun canPlay(id: String) = !com.floe.app.api.Monochrome.isId(id) || com.floe.app.api.Monochrome.enabled()

    /** The next set. [quick] when you are waiting for it. */
    private suspend fun make(first: Boolean, quick: Boolean): SetOf? {
        val api = app.api ?: return null
        val plays = withContext(Dispatchers.IO) { runCatching { app.plays.all() }.getOrDefault(emptyList()) }.filter { it.counted && ok(it.songId) }
        val hidden = app.library.hidden.value
        fun List<Song>.fresh() = filter { it.id !in used && ok(it.id) && it.albumId !in hidden }.distinctBy { it.id }
        val now = System.currentTimeMillis()
        val recent = plays.filter { it.startedAt > now - 30 * DAY }
        val recentIds = plays.filter { it.startedAt > now - 90 * DAY }.mapTo(HashSet()) { it.songId }
        val season = plays.filter { it.startedAt > now - 120 * DAY }

        suspend fun set(kind: String): SetOf? = when (kind) {
            "repeat" -> SetOf(
                kind, "songs they've played most this month",
                if (first) "Let's begin with some of what you've had on repeat lately." else "Back to some of what you've had on repeat this month.",
                recent.most().take(25).shuffled().fresh().take(SIZE),
            )
            "back" -> SetOf(
                kind, "songs they used to play a lot but haven't heard in three months or more", "Here are some you used to love and haven't heard in a while.",
                plays.groupBy { it.songId }.filter { it.value.size >= 3 && it.key !in recentIds }.values.shuffled().map { it.last().song() }.fresh().take(SIZE),
            )
            "artist" -> season.filter { it.artistId != null && it.artist.isNotBlank() && "artist:${it.artist}" !in used }
                .groupBy { it.artistId.orEmpty() to it.artist }.entries.sortedByDescending { it.value.size }.take(8).randomOrNull()?.key?.let { (id, name) ->
                    used += "artist:$name"
                    val songs = quietly { api.topSongs(name, 15) }.shuffled().take(3) + quietly { api.similarSongs2(id, 30) }.shuffled()
                    SetOf(kind, "$name, one of their most played artists, and artists like them", "You keep coming back to $name, so here they are, with others in the same spirit.", songs.fresh().take(SIZE))
                }
            "new" -> {
                val heard = plays.mapTo(HashSet()) { it.songId }
                val seed = Radio.of("DJ", recent.ifEmpty { plays }.most().take(20))
                val songs = quietly { Radio.songs(api, seed, heard + used, 20, app.plays) }.fresh()
                SetOf(kind, "songs like their favourites that they've never played", "Now for some you haven't played before. I think you'll like these.", songs.take(SIZE))
            }
            "now" -> Daylist.of(plays)?.let { dl ->
                val time = if (dl.part == "late night") "late at night" else "on a ${dl.day} ${dl.part}"
                SetOf(kind, "what they usually play $time", "This is the sort of thing you put on $time.", dl.seeds.shuffled().fresh().take(SIZE))
            }
            "genre" -> season.mapNotNull { it.genre?.takeIf(String::isNotBlank) }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(6)
                .map { it.key }.filter { "genre:$it" !in used }.randomOrNull()?.let { g ->
                    used += "genre:$g"
                    SetOf(kind, "$g from their library", "Let's change the mood with some $g.", quietly { api.songsByGenre(g, 120) }.shuffled().fresh().take(SIZE))
                }
            else -> SetOf(kind, "songs they've liked, picked at random", "These are all ones you've liked.", quietly { api.starred().songs }.shuffled().fresh().take(SIZE))
        }

        // What hasn't been on lately first; the first set's something you know.
        val order = (if (first) listOf("repeat", "now", "liked") else emptyList()) + KINDS.shuffled().sortedBy { lately.lastIndexOf(it) }
        for (kind in order.distinct()) {
            val set = set(kind)?.takeIf { it.songs.size >= 3 } ?: continue
            lately.remove(kind)
            lately.addLast(kind)
            used += set.songs.map { it.id }
            if (app.settings.djVoice.value) lines[set.songs.first().id] = write(set, first, quick)
            return set
        }
        // Been through everything: round again.
        if (used.size < 60) return null
        used.clear()
        return make(first, quick)
    }

    private suspend fun quietly(block: suspend () -> List<Song>): List<Song> =
        try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }

    private fun List<Play>.most(): List<Song> = groupBy { it.songId }.values.sortedByDescending { it.size }.map { it.last().song() }

    private fun Play.song() = Song(
        id = songId, title = title, artist = artist, artistId = artistId, album = album, albumId = albumId, coverArt = coverArt, duration = durationSec, genre = genre,
    )

    // What's said.

    private suspend fun write(set: SetOf, first: Boolean, quick: Boolean): String {
        val opening = set.songs.first()
        val plain = (if (first) hello() + " " else "") + set.line + " First, ${said(opening.title)} by ${said(opening.artist)}."
        val key = app.settings.geminiKey.value.ifEmpty { return plain }
        return withTimeoutOrNull(if (quick) 5_000 else 15_000) {
            try {
                val prompt = buildString {
                    append(if (first) "This opens the show; greet them (it's ${dayPart()}).\n" else "This comes between two sets, mid-show; no greeting.\n")
                    append("The next set: ").append(set.about).append(".\nIts songs, in order:\n")
                    set.songs.forEach { append("- ").append(it.title).append(" by ").append(it.artist).append('\n') }
                }
                val schema = JSONObject().put("type", "OBJECT")
                    .put("properties", JSONObject().put("line", JSONObject().put("type", "STRING")))
                    .put("required", JSONArray().put("line"))
                val reply = Gemini.generate(key, app.settings.geminiModel.value, Gemini.request(SYSTEM, prompt, schema))
                JSONObject(reply).getString("line").trim().takeIf { it.length in 10..500 }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } ?: plain
    }

    /** A title or name without what a voice trips on: "(2011 Remaster)", "[Live]", " - Radio Edit". */
    private fun said(s: String) = s.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").replace(Regex("""\s+-\s+.*$"""), "").trim().ifEmpty { s }

    private fun dayPart() = Daylist.partOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)).let { if (it == "late night") "late at night" else "the $it" }

    private fun hello() = when (Daylist.partOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))) {
        "morning" -> "Good morning."
        "afternoon" -> "Good afternoon."
        "evening" -> "Good evening."
        else -> "Hello, night owl."
    }

    // The voice.

    private var tts: CompletableDeferred<TextToSpeech?>? = null
    private var speaker: TextToSpeech? = null

    /** The phone's text-to-speech, once it's ready; null where there's none. */
    private fun voice(): CompletableDeferred<TextToSpeech?> = tts ?: CompletableDeferred<TextToSpeech?>().also { ready ->
        tts = ready
        var made: TextToSpeech? = null
        made = TextToSpeech(app as Context) { status ->
            // Told on the main thread, but it may be before the constructor has returned.
            app.scope.launch {
                kotlinx.coroutines.yield()
                val t = made
                if (status != TextToSpeech.SUCCESS || t == null) { ready.complete(null); tts = null; return@launch }
                t.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                )
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) = finished(utteranceId)
                    @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) = finished(utteranceId)
                    override fun onStop(utteranceId: String?, interrupted: Boolean) = finished(utteranceId)
                })
                speaker = t
                ready.complete(t)
            }
        }
    }

    private var saying = 0

    private fun finished(id: String?) {
        app.scope.launch { if (id == saying.toString()) app.talkOver?.invoke(false) }
    }

    private fun talk(line: String) {
        talking = app.scope.launch {
            val t = withTimeoutOrNull(5_000) { voice().await() } ?: return@launch
            // A moment of the song, then the music goes down and the voice comes in.
            delay(700)
            app.talkOver?.invoke(true)
            delay(350)
            val id = (++saying).toString()
            if (t.speak(line, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) { app.talkOver?.invoke(false); return@launch }
            // In case the voice never says it's done.
            delay(45_000)
            if (id == saying.toString()) app.talkOver?.invoke(false)
        }
    }

    /** Stops talking: the music was paused or skipped. */
    fun hush() {
        if (talking?.isActive != true) return
        talking?.cancel()
        saying++
        runCatching { speaker?.stop() }
        app.talkOver?.invoke(false)
    }

    companion object {
        private const val SIZE = 5
        private val KINDS = listOf("repeat", "back", "artist", "new", "now", "genre", "liked")
        private const val DAY = 24 * 60 * 60_000L
        val SOURCE = PlaySource("DJ", "DJ")
        fun isDj(source: PlaySource?) = source?.kind == SOURCE.kind

        private const val SYSTEM = "You're the DJ in a music app, talking to one listener between sets of songs from their own library. " +
            "Write what you say next: one to three short spoken sentences, warm and plain, no more than 45 words. Name the first song or its artist, " +
            "and say what ties the set together. Say only what you're told or are sure is true of the music. No emoji, no hashtags, no quotation marks, " +
            "no stage directions, and don't call yourself by a name."
    }
}
