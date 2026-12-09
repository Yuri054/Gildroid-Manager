package com.floe.app.ai

import com.floe.app.api.GeminiException
import com.floe.app.api.Song
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.random.Random

/** A mix Gemini made: a [name], a line about it, and the songs in order. */
data class VibeMix(val vibe: String, val name: String, val description: String, val songs: List<Song>)

/** The songs Gemini is shown, numbered from 1 in [text]. */
class Catalogue(val songs: List<Song>, val text: String, val total: Int)

/** Turns a vibe and a library into a prompt for Gemini, and its answer back into songs. */
object Vibe {
    /** About 100k tokens of song lines: plenty, and well inside every Flash model's limits. */
    const val BUDGET_CHARS = 400_000

    private fun clean(s: String?) = s.orEmpty().replace('|', '/').replace('\n', ' ').trim()

    fun line(n: Int, s: Song): String =
        listOf("$n", clean(s.title), clean(s.artist), clean(s.album), clean(s.genre), s.year?.toString().orEmpty(), if (s.starred) "*" else "")
            .joinToString("|").trimEnd('|')

    /**
     * The library as numbered lines, as much of it as fits in [budget]: starred songs first,
     * then a random pick of the rest, listed by artist and album.
     */
    fun catalogue(library: List<Song>, budget: Int = BUDGET_CHARS, random: Random = Random.Default): Catalogue {
        val unique = library.distinctBy { it.id }
        val (starred, rest) = unique.partition { it.starred }
        val picked = mutableListOf<Song>()
        var size = 0
        for (s in starred + rest.shuffled(random)) {
            val cost = line(99999, s).length + 1
            if (size + cost > budget) continue
            picked += s
            size += cost
        }
        val ordered = picked.sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.disc ?: 0 }, { it.track ?: 0 }))
        val text = ordered.mapIndexed { i, s -> line(i + 1, s) }.joinToString("\n")
        return Catalogue(ordered, text, unique.size)
    }

    val system = """
        You are a thoughtful DJ choosing music from one person's own library.
        You may only choose songs from the numbered list you are given; refer to them by their numbers.
        Each line is: number|title|artist|album|genre|year|* where * marks a song the listener starred.
        Fit the mood, energy, era and setting the listener describes, using what you know about these songs and artists.
        Order the songs so the mix flows, with a sensible start and end. Avoid many songs in a row by the same artist,
        unless the listener asks for one artist. Starred songs are favourites: welcome where they fit, never forced.
        Name the mix in two to five words, and describe it in one short sentence.
    """.trimIndent()

    fun prompt(vibe: String, count: Int, catalogue: Catalogue): String =
        "The vibe: ${vibe.trim()}\n\nChoose about $count songs (fewer if not enough fit).\n\nThe library:\n${catalogue.text}"

    val schema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("name", JSONObject().put("type", "STRING"))
                .put("description", JSONObject().put("type", "STRING"))
                .put("songs", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "INTEGER"))),
        )
        .put("required", JSONArray().put("name").put("description").put("songs"))
        .put("propertyOrdering", JSONArray().put("name").put("description").put("songs"))

    /** Reads Gemini's answer: numbers that aren't in the list, and repeats, are dropped. */
    fun parse(vibe: String, text: String, catalogue: Catalogue, count: Int): VibeMix {
        val o = try {
            JSONObject(text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```"))
        } catch (e: JSONException) {
            throw GeminiException("Gemini's answer wasn't a mix Floe could read. Try again.")
        }
        val numbers = o.optJSONArray("songs") ?: JSONArray()
        val seen = HashSet<String>()
        val songs = (0 until numbers.length()).mapNotNull { i ->
            val n = numbers.optInt(i, -1)
            catalogue.songs.getOrNull(n - 1)?.takeIf { seen.add(it.id) }
        }.take(count * 2)
        if (songs.isEmpty()) throw GeminiException("Gemini didn't find songs in your library for that. Try another vibe.")
        val name = o.optString("name").trim().ifEmpty { vibe.trim().replaceFirstChar { it.uppercase() } }.take(80)
        return VibeMix(vibe.trim(), name, o.optString("description").trim(), songs)
    }
}
