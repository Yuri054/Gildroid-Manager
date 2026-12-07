package com.gildroid.home.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class WordOfTheDay(val word: String, val partOfSpeech: String, val definition: String)

/** Reads today's word from Word Nerd, when it's installed and new enough to share it. */
object WordNerd {
    private val URI: Uri by lazy { Uri.parse("content://io.github.yuri054.wordnerd.words/words") }

    suspend fun today(context: Context): WordOfTheDay? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(URI, null, null, null, null)?.use { c ->
                val word = c.getColumnIndexOrThrow("word")
                val pos = c.getColumnIndexOrThrow("part_of_speech")
                val definition = c.getColumnIndexOrThrow("definition")
                val kind = c.getColumnIndexOrThrow("kind")
                while (c.moveToNext()) {
                    if (c.getString(kind) != "today") continue
                    val w = c.getString(word).orEmpty().trim()
                    if (w.isNotEmpty()) return@use WordOfTheDay(w, c.getString(pos).orEmpty(), c.getString(definition).orEmpty())
                }
                null
            }
        }.getOrNull()
    }
}
