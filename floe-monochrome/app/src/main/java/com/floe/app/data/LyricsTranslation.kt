package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Gemini
import com.floe.app.api.GeminiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lyrics translated line for line, as Spotify's: what language a song's lyrics are in (worked
 * out on the phone, Android 10 and later), and their translation by Gemini with your own key.
 * Translations are kept on the phone, per song and language, so each is asked for once.
 */
class LyricsTranslation(private val app: FloeApp) {
    private val dir = File(app.filesDir, "translations")
    private val languages = ConcurrentHashMap<String, String>()
    private val memory = ConcurrentHashMap<String, List<String>>()

    /** The language [lines] are in ("es"), or null when the phone can't tell. */
    suspend fun languageOf(songId: String, lines: List<String>): String? {
        languages[songId]?.let { return it.ifEmpty { null } }
        if (android.os.Build.VERSION.SDK_INT < 29) return null
        val found = withContext(Dispatchers.Default) {
            runCatching {
                val manager = app.getSystemService(android.view.textclassifier.TextClassificationManager::class.java)
                val text = lines.filter { it.isNotBlank() }.joinToString("\n").take(2_000)
                if (text.isBlank()) return@runCatching null
                val result = manager.textClassifier.detectLanguage(android.view.textclassifier.TextLanguage.Request.Builder(text).build())
                if (result.localeHypothesisCount == 0) return@runCatching null
                val best = result.getLocale(0)
                if (result.getConfidenceScore(best) < 0.5f) null else best.toLanguageTag()
            }.getOrNull()
        }
        val lang = found?.let { Locale.forLanguageTag(it).language }.orEmpty()
        languages[songId] = lang
        return lang.ifEmpty { null }
    }

    /** [lines] in [to], one for each; throws [GeminiException] with something fit to show. */
    suspend fun translate(songId: String, lines: List<String>, to: String): List<String> {
        val key = hash("$songId|$to|${lines.joinToString("\n")}")
        memory[key]?.let { return it }
        read(key)?.let { if (it.size == lines.size) { memory[key] = it; return it } }
        val apiKey = app.settings.geminiKey.value
        if (apiKey.isBlank()) throw GeminiException("Translating lyrics needs your Gemini API key (Settings › Vibe mix).")
        val language = Locale.forLanguageTag(to).getDisplayLanguage(Locale.ENGLISH).ifBlank { to }
        val system = "You translate song lyrics into $language, line for line. Keep each line's meaning, tone and imagery, " +
            "in natural $language rather than word for word. Give exactly one translation for each line given, in the same order. " +
            "An empty line stays empty. A line already in $language, or that is only sounds (\"oh oh\"), stays as it is."
        val prompt = "Translate these ${lines.size} lines. Answer with exactly ${lines.size} lines.\n" + JSONArray(lines).toString()
        val schema = JSONObject()
            .put("type", "OBJECT")
            .put("properties", JSONObject().put("lines", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING"))))
            .put("required", JSONArray().put("lines"))
        // A count that doesn't match can't go under the lines: asked once more, then given up on.
        repeat(2) {
            val answer = JSONObject(Gemini.generate(apiKey, app.settings.geminiModel.value, Gemini.request(system, prompt, schema)))
            val out = answer.optJSONArray("lines")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
            if (out.size == lines.size) {
                memory[key] = out
                write(key, out)
                return out
            }
        }
        throw GeminiException("Gemini's translation didn't line up with the lyrics. Try again.")
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private suspend fun read(key: String): List<String>? = withContext(Dispatchers.IO) {
        val f = File(dir, "$key.json")
        if (!f.isFile) null else runCatching { JSONArray(f.readText()).let { a -> (0 until a.length()).map { a.optString(it) } } }.getOrNull()
    }

    private suspend fun write(key: String, lines: List<String>) = withContext(Dispatchers.IO) {
        runCatching { dir.mkdirs(); File(dir, "$key.json").writeText(JSONArray(lines).toString()) }
    }

    companion object {
        /** Languages offered under "More languages", by tag. */
        val OFFERED = listOf(
            "en", "es", "fr", "de", "it", "pt", "nl", "sv", "no", "da", "fi", "is", "pl", "cs", "sk", "hu", "ro", "bg", "el",
            "ru", "uk", "tr", "ar", "he", "fa", "hi", "bn", "ur", "ja", "ko", "zh", "id", "ms", "vi", "th", "tl", "sw",
        )

        /** A language's name in the phone's language ("English"). */
        fun nameOf(tag: String): String =
            Locale.forLanguageTag(tag).let { it.getDisplayLanguage(Locale.getDefault()).replaceFirstChar { c -> c.titlecase(Locale.getDefault()) } }.ifBlank { tag }

        /** The phone's own language ("en"). */
        val phone: String get() = Locale.getDefault().language
    }
}
