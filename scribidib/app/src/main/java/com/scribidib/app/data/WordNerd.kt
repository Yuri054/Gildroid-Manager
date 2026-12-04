package com.scribidib.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** A word to try using in an entry, from Word Nerd. */
@Immutable
data class WordToUse(
    val word: String,
    val partOfSpeech: String,
    val definition: String,
    /** True for one of your saved words, false for Word Nerd's word of the day. */
    val saved: Boolean,
) {
    /** One string, for the database and for saved UI state. */
    fun encode(): String = listOf(word, partOfSpeech, definition, if (saved) "1" else "0").joinToString(SEP)

    companion object {
        private const val SEP = "\u001F"

        fun decode(value: String?): WordToUse? {
            val parts = value?.split(SEP) ?: return null
            if (parts.size < 4 || parts[0].isBlank()) return null
            return WordToUse(parts[0], parts[1], parts[2], parts[3] == "1")
        }
    }
}

/** Reads today's word and your saved words from Word Nerd, when it's installed. */
object WordNerd {
    const val PACKAGE = "io.github.yuri054.wordnerd"
    private val URI: Uri by lazy { Uri.parse("content://io.github.yuri054.wordnerd.words/words") }

    sealed interface Result {
        data class Words(val words: List<WordToUse>) : Result
        data object NotInstalled : Result
        /** Installed, but a version from before it shared its words (or it refused). */
        data object NeedsUpdate : Result
    }

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Word of the day first, then saved words. */
    suspend fun load(context: Context): Result = withContext(Dispatchers.IO) {
        if (!isInstalled(context)) return@withContext Result.NotInstalled
        val words = runCatching {
            context.contentResolver.query(URI, null, null, null, null)?.use { c ->
                val word = c.getColumnIndexOrThrow("word")
                val pos = c.getColumnIndexOrThrow("part_of_speech")
                val definition = c.getColumnIndexOrThrow("definition")
                val kind = c.getColumnIndexOrThrow("kind")
                buildList {
                    while (c.moveToNext()) {
                        val w = c.getString(word).orEmpty().trim()
                        if (w.isNotEmpty()) {
                            add(WordToUse(w, c.getString(pos).orEmpty(), c.getString(definition).orEmpty(), c.getString(kind) == "saved"))
                        }
                    }
                }
            }
        }.getOrNull()
        if (words.isNullOrEmpty()) Result.NeedsUpdate else Result.Words(words)
    }

    /**
     * The words to choose from: your saved words, plus the word of the day if it
     * isn't one of them. Saved words come first, as they're the ones you picked.
     */
    fun pool(words: List<WordToUse>): List<WordToUse> {
        val saved = words.filter { it.saved }
        val today = words.filter { !it.saved && saved.none { s -> s.word.equals(it.word, ignoreCase = true) } }
        return saved + today
    }

    /** The day's suggestion: steps through the pool one word a day. */
    fun forDay(pool: List<WordToUse>, day: LocalDate): WordToUse? =
        if (pool.isEmpty()) null else pool[Math.floorMod(day.toEpochDay(), pool.size.toLong()).toInt()]

    /** The next word after [current], for the shuffle button. */
    fun next(pool: List<WordToUse>, current: WordToUse?): WordToUse? {
        if (pool.isEmpty()) return null
        val i = pool.indexOfFirst { it.word.equals(current?.word, ignoreCase = true) }
        return pool[(i + 1).mod(pool.size)]
    }

    /**
     * Whether [text] uses [word], allowing common endings: "wander" counts in
     * "wandered" and "wandering", "make" in "making", "petrichor" in "Petrichor's".
     */
    fun isUsed(text: String, word: String): Boolean {
        val w = word.trim().lowercase()
        if (w.isEmpty()) return false
        val parts = w.split(Regex("""\s+"""))
        val last = parts.last()
        val stems = buildList {
            add(Regex.escape(last))
            if (last.length > 3 && last.endsWith("e")) add(Regex.escape(last.dropLast(1)))
            if (last.length > 3 && last.endsWith("y")) add(Regex.escape(last.dropLast(1)) + "i")
        }
        val head = parts.dropLast(1).joinToString("") { Regex.escape(it) + """\s+""" }
        val endings = "(?:s|es|d|ed|ing|ly|er|ers|est|ness|'s|’s)?"
        val pattern = """(?<![\p{L}\p{N}])$head(?:${stems.joinToString("|")})$endings(?![\p{L}\p{N}])"""
        return Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    /** Opens Word Nerd, if it's installed. */
    fun open(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
