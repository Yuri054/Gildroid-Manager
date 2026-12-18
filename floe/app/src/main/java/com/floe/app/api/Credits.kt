package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * A song's credits, as Spotify's "Credits": who wrote it, who produced and engineered it, who
 * played on it, and its label. [people] are each in one [CreditSection] with every role they had
 * there; the main artist isn't among them.
 */
data class SongCredits(
    val people: List<CreditPerson>,
    /** The record labels it came out on ("Sources"). */
    val labels: List<String>,
    /** The MusicBrainz recording they came from, for "Fix on MusicBrainz"; null when only the server's tags gave them. */
    val recording: String?,
) {
    fun section(s: CreditSection) = people.filter { it.section == s }.sortedBy { it.name.lowercase() }

    /**
     * Everyone once, all their roles together in section order ("Writer • Producer • Bass Guitar"),
     * by name: what the player's card shows the first of.
     */
    val everyone: List<Pair<String, List<String>>>
        get() = people.groupBy { it.name }
            .map { (name, ps) -> name to CreditSection.entries.flatMap { s -> ps.filter { it.section == s }.flatMap { it.roles } }.distinct() }
            .sortedBy { it.first.lowercase() }

    companion object {
        val NONE = SongCredits(emptyList(), emptyList(), null)
    }
}

enum class CreditSection(val heading: String) {
    COMPOSITION("Composition & Lyrics"),
    PRODUCTION("Production & Engineering"),
    PERFORMERS("Performers"),
}

data class CreditPerson(val name: String, val section: CreditSection, val roles: List<String>)

/**
 * Credits from MusicBrainz, where people credit writers, producers, engineers and players, plus
 * whatever the server's tags say ([Song.contributors]). MusicBrainz gives a whole album's at
 * once, so the album is looked up (its title and artist are all that's sent) and every song on it
 * is kept on the phone together; a song with no album, or not found on one, is looked up alone.
 * Nothing found is kept for a week, so it isn't asked again every play.
 */
object Credits {
    private const val NOTHING_FOR_MS = 7L * 24 * 60 * 60 * 1000
    private var dir: File? = null
    private val memory = ConcurrentHashMap<String, SongCredits>()
    private val gate = Mutex()

    fun load(folder: File) { dir = folder.apply { mkdirs() } }

    /** [song]'s credits, or [SongCredits.NONE]. Asks MusicBrainz the first time; null when it couldn't answer just now. */
    suspend fun of(song: Song): SongCredits? {
        if (Audiobooks.isSpoken(song.id)) return SongCredits.NONE
        val fromTags = fromTags(song)
        val key = songKey(song)
        memory[key]?.let { return merge(it, fromTags) }
        // One look at a time, so a song and the next one on the same album share the answer.
        return gate.withLock {
            memory[key] ?: read(key)?.also { memory[key] = it } ?: runCatching { look(song) }.getOrNull()?.also { memory[key] = it }
        }?.let { merge(it, fromTags) } ?: fromTags.takeIf { it.people.isNotEmpty() }
    }

    private fun songKey(song: Song) = listOf(song.artist, song.album, song.title).joinToString("|") { MusicBrainz.plain(it) }

    private suspend fun look(song: Song): SongCredits {
        if (song.album.isNotBlank()) fromAlbum(song)?.let { return it }
        val alone = fromRecordingSearch(song) ?: SongCredits.NONE
        write(songKey(song), alone)
        return alone
    }

    // The album: its releases on MusicBrainz, the official ones first, until one credits its songs.
    private suspend fun fromAlbum(song: Song): SongCredits? {
        val q = URLEncoder.encode("release:\"${quoteless(song.album)}\" AND artist:\"${quoteless(song.artist)}\"", "UTF-8")
        val found = JSONObject(MusicBrainz.get("https://musicbrainz.org/ws/2/release/?query=$q&fmt=json&limit=15")).optJSONArray("releases") ?: return null
        val album = MusicBrainz.plain(song.album)
        val candidates = (0 until found.length()).mapNotNull { found.optJSONObject(it) }
            .filter { it.optInt("score") >= 80 && MusicBrainz.plain(it.optString("title")) == album }
            .sortedWith(compareByDescending<JSONObject> { it.optString("status") == "Official" }.thenByDescending { it.optInt("score") })
            .take(3)
        var best: Pair<Map<String, SongCredits>, Int>? = null
        for (c in candidates) {
            val release = JSONObject(
                MusicBrainz.get("https://musicbrainz.org/ws/2/release/${c.optString("id")}?inc=artist-rels+labels+recordings+recording-level-rels+work-rels+work-level-rels&fmt=json"),
            )
            val songs = fromRelease(release)
            val credited = songs.values.count { cr -> cr.people.any { it.section != CreditSection.COMPOSITION } }
            if (best == null || credited > best.second) best = songs to credited
            if (credited > 0 && songs.keys.any { titleMatches(it, song.title) }) break
        }
        val (songs, _) = best ?: return null
        // Every song of the album is kept, under the album's name as the server has it.
        val artist = MusicBrainz.plain(song.artist)
        for ((title, credits) in songs) {
            val key = "$artist|$album|$title"
            memory[key] = credits
            write(key, credits)
        }
        return songs.entries.firstOrNull { titleMatches(it.key, song.title) }?.value
    }

    private fun fromRelease(release: JSONObject): Map<String, SongCredits> {
        val labels = release.optJSONArray("label-info")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("label")?.optString("name")?.takeIf { n -> n.isNotBlank() } }
        }.orEmpty().distinct()
        // What's credited to the album as a whole stands for songs with no production credits of their own.
        val wholeAlbum = people(release.optJSONArray("relations"))
        val out = LinkedHashMap<String, SongCredits>()
        val media = release.optJSONArray("media") ?: return out
        for (m in 0 until media.length()) {
            val tracks = media.optJSONObject(m)?.optJSONArray("tracks") ?: continue
            for (t in 0 until tracks.length()) {
                val track = tracks.optJSONObject(t) ?: continue
                val rec = track.optJSONObject("recording") ?: continue
                var ps = recordingPeople(rec)
                if (ps.none { it.section == CreditSection.PRODUCTION }) ps = ps + wholeAlbum.filter { it.section == CreditSection.PRODUCTION }
                val title = MusicBrainz.plain(track.optString("title").ifBlank { rec.optString("title") })
                if (title.isNotEmpty() && title !in out) out[title] = SongCredits(tidy(ps), labels, rec.optString("id").ifBlank { null })
            }
        }
        return out
    }

    private suspend fun fromRecordingSearch(song: Song): SongCredits? {
        val q = URLEncoder.encode("recording:\"${quoteless(song.title)}\" AND artist:\"${quoteless(song.artist)}\"", "UTF-8")
        val found = JSONObject(MusicBrainz.get("https://musicbrainz.org/ws/2/recording/?query=$q&fmt=json&limit=10")).optJSONArray("recordings") ?: return null
        val pick = (0 until found.length()).mapNotNull { found.optJSONObject(it) }
            .filter { it.optInt("score") >= 80 && titleMatches(MusicBrainz.plain(it.optString("title")), song.title) }
            .minByOrNull { r ->
                val len = r.optLong("length") / 1000
                if (song.duration > 0 && len > 0) kotlin.math.abs(len - song.duration) else 30
            } ?: return null
        val id = pick.optString("id")
        val rec = JSONObject(MusicBrainz.get("https://musicbrainz.org/ws/2/recording/$id?inc=artist-rels+work-rels+work-level-rels&fmt=json"))
        return SongCredits(tidy(recordingPeople(rec)), emptyList(), id)
    }

    /** The people on a recording: its own relations and those of the work (the song as written) it performs. */
    private fun recordingPeople(rec: JSONObject): List<CreditPerson> {
        val rels = rec.optJSONArray("relations") ?: return emptyList()
        val out = ArrayList(people(rels))
        for (i in 0 until rels.length()) {
            val r = rels.optJSONObject(i) ?: continue
            if (r.optString("target-type") == "work") out += people(r.optJSONObject("work")?.optJSONArray("relations"))
        }
        return out
    }

    private fun people(rels: JSONArray?): List<CreditPerson> {
        rels ?: return emptyList()
        val out = ArrayList<CreditPerson>()
        for (i in 0 until rels.length()) {
            val r = rels.optJSONObject(i) ?: continue
            if (r.optString("target-type") != "artist") continue
            val name = r.optJSONObject("artist")?.optString("name")?.takeIf { it.isNotBlank() } ?: continue
            val attrs = r.optJSONArray("attributes")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
            val role = role(r.optString("type"), attrs) ?: continue
            out += CreditPerson(name, role.first, role.second)
        }
        return out
    }

    /** A MusicBrainz relation as Spotify names it, with its section; null for ones Spotify doesn't show. */
    private fun role(type: String, attrs: List<String>): Pair<CreditSection, List<String>>? = when (type) {
        "composer" -> CreditSection.COMPOSITION to listOf("Composer")
        "lyricist" -> CreditSection.COMPOSITION to listOf("Lyricist")
        "writer" -> CreditSection.COMPOSITION to listOf("Writer")
        "arranger", "instrument arranger", "vocal arranger", "orchestrator" -> CreditSection.COMPOSITION to listOf("Arranger")
        "producer" -> CreditSection.PRODUCTION to listOf(if ("executive" in attrs) "Executive Producer" else "Producer")
        "mix" -> CreditSection.PRODUCTION to listOf("Mixing Engineer")
        "mastering" -> CreditSection.PRODUCTION to listOf("Mastering Engineer")
        "recording" -> CreditSection.PRODUCTION to listOf("Recording Engineer")
        "engineer", "sound", "audio" -> CreditSection.PRODUCTION to listOf(if ("assistant" in attrs) "Assistant Engineer" else "Engineer")
        "programming" -> CreditSection.PERFORMERS to listOf("Programming")
        "instrument" -> CreditSection.PERFORMERS to attrs.filter { it != "additional" && it != "guest" && it != "solo" }.map { title(it) }.ifEmpty { listOf("Instruments") }
        "vocal" -> CreditSection.PERFORMERS to attrs.filter { it != "additional" && it != "guest" }.map { v ->
            when (v) {
                "background vocals" -> "Backing Vocals"
                else -> title(v)
            }
        }.ifEmpty { listOf("Vocals") }
        "performer" -> CreditSection.PERFORMERS to listOf("Performer")
        "conductor" -> CreditSection.PERFORMERS to listOf("Conductor")
        else -> null
    }

    /** What the server's tags say, as credits. */
    private fun fromTags(song: Song): SongCredits {
        val ps = song.contributors.mapNotNull { c ->
            val (section, role) = when (c.role.lowercase()) {
                "composer" -> CreditSection.COMPOSITION to "Composer"
                "lyricist" -> CreditSection.COMPOSITION to "Lyricist"
                "writer" -> CreditSection.COMPOSITION to "Writer"
                "arranger" -> CreditSection.COMPOSITION to "Arranger"
                "producer" -> CreditSection.PRODUCTION to "Producer"
                "engineer" -> CreditSection.PRODUCTION to "Engineer"
                "mixer" -> CreditSection.PRODUCTION to "Mixing Engineer"
                "remixer" -> CreditSection.PRODUCTION to "Remixer"
                "performer" -> CreditSection.PERFORMERS to (c.subRole.takeIf { it.isNotBlank() }?.let { title(it) } ?: "Performer")
                "conductor" -> CreditSection.PERFORMERS to "Conductor"
                else -> return@mapNotNull null
            }
            if (MusicBrainz.plain(c.name) == MusicBrainz.plain(song.artist) && section == CreditSection.PERFORMERS) null
            else CreditPerson(c.name, section, listOf(role))
        }
        return SongCredits(tidy(ps), emptyList(), null)
    }

    private fun merge(a: SongCredits, b: SongCredits): SongCredits =
        if (b.people.isEmpty()) a else a.copy(people = tidy(a.people + b.people))

    /** One person once a section, every role they had in it. */
    private fun tidy(ps: List<CreditPerson>): List<CreditPerson> =
        ps.groupBy { MusicBrainz.plain(it.name) to it.section }.values.map { same ->
            CreditPerson(same.first().name, same.first().section, same.flatMap { it.roles }.distinct())
        }

    // "drums (drum set)" → "Drums", "bass guitar" → "Bass Guitar".
    private fun title(s: String) = s.substringBefore(" (").split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    private fun titleMatches(plainTitle: String, title: String): Boolean {
        val mine = MusicBrainz.plain(title)
        val base = MusicBrainz.plain(title.substringBefore(" - "))
        return plainTitle == mine || plainTitle == base
    }

    private fun quoteless(s: String) = s.replace("\"", " ")

    // Kept on the phone: one small file a song.
    private fun file(key: String): File? = dir?.let { d ->
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        File(d, "$hash.json")
    }

    private suspend fun read(key: String): SongCredits? = withContext(Dispatchers.IO) {
        val f = file(key) ?: return@withContext null
        if (!f.isFile) com.floe.app.data.SharedCache.fill("f/credits/${f.name}", f)
        if (!f.isFile) return@withContext null
        runCatching {
            val o = JSONObject(f.readText())
            val people = o.optJSONArray("people") ?: JSONArray()
            val c = SongCredits(
                (0 until people.length()).mapNotNull { i ->
                    val p = people.optJSONObject(i) ?: return@mapNotNull null
                    val roles = p.optJSONArray("roles") ?: JSONArray()
                    CreditPerson(p.optString("name"), CreditSection.valueOf(p.optString("section")), (0 until roles.length()).map { roles.optString(it) })
                },
                o.optJSONArray("labels")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                o.optString("recording").ifBlank { null },
            )
            // Nothing found is asked again after a week.
            if (c.people.isEmpty() && c.labels.isEmpty() && System.currentTimeMillis() - f.lastModified() > NOTHING_FOR_MS) null else c
        }.getOrNull()
    }

    private suspend fun write(key: String, c: SongCredits) = withContext(Dispatchers.IO) {
        val f = file(key) ?: return@withContext
        runCatching {
            val o = JSONObject()
                .put("people", JSONArray(c.people.map { p -> JSONObject().put("name", p.name).put("section", p.section.name).put("roles", JSONArray(p.roles)) }))
                .put("labels", JSONArray(c.labels))
                .put("recording", c.recording ?: "")
            f.writeText(o.toString())
        }
    }
}
