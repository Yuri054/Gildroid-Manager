package com.lingwah.app.data

import androidx.compose.runtime.Immutable
import java.util.Locale

/** One word or phrase in a course. [key] identifies it across app updates, even if the list is reordered. */
@Immutable
data class Note(
    val rank: Int,
    val word: String,
    val meaning: String,
    val partOfSpeech: String,
    val notes: String,
) {
    val key: String get() = "$word|$partOfSpeech"

    val partOfSpeechLabel: String
        get() = when (partOfSpeech) {
            "n" -> "noun"
            "v" -> "verb"
            "adj" -> "adjective"
            "adv" -> "adverb"
            "prep" -> "preposition"
            "pron" -> "pronoun"
            "conj" -> "conjunction"
            "art" -> "article"
            "det" -> "determiner"
            "num" -> "number"
            "intj" -> "interjection"
            "phr" -> "phrase"
            else -> partOfSpeech
        }
}

enum class Gender(val label: String) { MASCULINE("masculine"), FEMININE("feminine"), NEUTER("neuter") }

/** A language course: its words, most useful first. */
@Immutable
data class CourseInfo(
    val code: String,
    val name: String,
    val nativeName: String,
    val locale: Locale,
)

object Courses {
    val all = listOf(
        CourseInfo("de", "German", "Deutsch", Locale.GERMANY),
        CourseInfo("fr", "French", "Français", Locale.FRANCE),
    )

    fun byCode(code: String) = all.firstOrNull { it.code == code }

    /** Reads a course file: tab-separated word, meaning, part of speech, notes; # starts a comment. */
    fun parse(text: String): List<Note> {
        var rank = 0
        return text.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line ->
                val f = line.split('\t')
                if (f.size < 3 || f[0].isBlank() || f[1].isBlank()) return@mapNotNull null
                Note(rank++, f[0].trim(), f[1].trim(), f[2].trim(), f.getOrNull(3)?.trim().orEmpty())
            }
            .toList()
    }

    /** A noun's grammatical gender, from its article (and the notes, for French l'). */
    fun gender(course: String, note: Note): Gender? {
        if (note.partOfSpeech != "n") return null
        val w = note.word
        return when (course) {
            "de" -> when {
                w.startsWith("der ") -> Gender.MASCULINE
                w.startsWith("die ") && !note.notes.contains("plural only") -> Gender.FEMININE
                w.startsWith("das ") -> Gender.NEUTER
                else -> null
            }
            "fr" -> when {
                note.notes.startsWith("m or f") -> null
                w.startsWith("le ") -> Gender.MASCULINE
                w.startsWith("la ") -> Gender.FEMININE
                note.notes.startsWith("m") -> Gender.MASCULINE
                note.notes.startsWith("f") -> Gender.FEMININE
                else -> null
            }
            else -> null
        }
    }
}
