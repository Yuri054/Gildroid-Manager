package com.floe.app

import com.floe.app.ai.Vibe
import com.floe.app.api.Gemini
import com.floe.app.api.GeminiException
import com.floe.app.api.Song
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class VibeTest {
    private fun song(n: Int, artist: String = "Artist ${n % 3}", starred: Boolean = false) =
        Song("id$n", "Song $n", artist = artist, album = "Album ${n % 5}", genre = "Ambient", year = 2000 + n, starred = starred)

    @Test
    fun catalogueNumbersEverySongAndMarksStars() {
        val c = Vibe.catalogue(listOf(song(1), song(2, starred = true), song(1)))
        assertEquals(2, c.songs.size)
        assertEquals(2, c.total)
        val lines = c.text.lines()
        assertEquals(2, lines.size)
        lines.forEachIndexed { i, line ->
            assertTrue(line.startsWith("${i + 1}|"))
            val s = c.songs[i]
            assertTrue(line.contains(s.title))
            assertEquals(s.starred, line.endsWith("|*"))
        }
    }

    @Test
    fun catalogueKeepsPipesAndNewlinesOutOfFields() {
        val line = Vibe.line(7, Song("x", "A|B\nC", artist = "D"))
        assertEquals("7|A/B C|D", line)
    }

    @Test
    fun catalogueFitsTheBudgetAndKeepsStarredSongsFirst() {
        val library = (1..2000).map { song(it, starred = it % 100 == 0) }
        val c = Vibe.catalogue(library, budget = 5_000, random = Random(1))
        assertTrue(c.text.length <= 5_000)
        assertEquals(2000, c.total)
        assertTrue(c.songs.size < 2000)
        assertTrue(c.songs.count { it.starred } == 20)
    }

    @Test
    fun parseMapsNumbersToSongsDroppingRepeatsAndStrays() {
        val c = Vibe.catalogue((1..10).map { song(it) })
        val mix = Vibe.parse("chill", """{"name":"Slow Glow","description":"Soft.","songs":[3,3,0,11,1,-2,10]}""", c, 30)
        assertEquals("Slow Glow", mix.name)
        assertEquals("Soft.", mix.description)
        assertEquals(listOf(c.songs[2], c.songs[0], c.songs[9]), mix.songs)
    }

    @Test
    fun parseCopesWithAFencedAnswerAndAMissingName() {
        val c = Vibe.catalogue((1..3).map { song(it) })
        val mix = Vibe.parse("rainy day", "```json\n{\"songs\":[2]}\n```", c, 30)
        assertEquals("Rainy day", mix.name)
        assertEquals(1, mix.songs.size)
    }

    @Test
    fun parseFailsKindlyWhenNothingFits() {
        val c = Vibe.catalogue((1..3).map { song(it) })
        try { Vibe.parse("x", """{"name":"n","description":"d","songs":[]}""", c, 30); fail() } catch (e: GeminiException) {
            assertTrue(e.message!!.contains("didn't find"))
        }
        try { Vibe.parse("x", "not json", c, 30); fail() } catch (e: GeminiException) { }
    }

    @Test
    fun requestAsksForJsonInTheSchema() {
        val r = Gemini.request("sys", "hello", Vibe.schema)
        assertEquals("sys", r.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("hello", r.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        val config = r.getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        assertEquals("ARRAY", config.getJSONObject("responseSchema").getJSONObject("properties").getJSONObject("songs").getString("type"))
        // Newer models refuse the old sampling settings.
        assertFalse(config.has("temperature"))
    }

    @Test
    fun replyTextJoinsPartsAndSkipsThoughts() {
        val body = JSONObject("""{"candidates":[{"content":{"parts":[{"text":"hidden","thought":true},{"text":"{\"a\":"},{"text":"1}"}]},"finishReason":"STOP"}]}""")
        assertEquals("{\"a\":1}", Gemini.replyText(body.toString()))
    }

    @Test
    fun replyTextExplainsBlocksAndEmptyAnswers() {
        try { Gemini.replyText("""{"promptFeedback":{"blockReason":"SAFETY"}}"""); fail() } catch (e: GeminiException) {
            assertTrue(e.message!!.contains("wouldn't answer"))
        }
        try { Gemini.replyText("""{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[]}}]}"""); fail() } catch (e: GeminiException) {
            assertTrue(e.message!!.contains("fewer songs"))
        }
        try { Gemini.replyText("""{"error":{"code":400,"message":"Bad thing"}}"""); fail() } catch (e: GeminiException) {
            assertEquals("Bad thing", e.message)
        }
    }

    @Test
    fun httpErrorsReadWell() {
        assertTrue(Gemini.errorMessage(400, """{"error":{"message":"API key not valid. Please pass a valid API key."}}""").contains("API key"))
        assertTrue(Gemini.errorMessage(404, "").contains("model"))
        assertTrue(Gemini.errorMessage(429, "").contains("limit"))
        assertTrue(Gemini.errorMessage(503, "").contains("trouble"))
    }
}
