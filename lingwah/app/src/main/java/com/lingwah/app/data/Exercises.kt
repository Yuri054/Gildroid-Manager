package com.lingwah.app.data

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import kotlin.random.Random

/** One step of a lesson or review. */
@Immutable
sealed interface Exercise {
    /** The word it's about (for Match, the first of its words). */
    val note: Note

    /** A new word, shown before it's practised. */
    data class Intro(override val note: Note) : Exercise

    /** The word is shown: pick its meaning. */
    data class ChooseMeaning(override val note: Note, val options: List<String>) : Exercise

    /** The meaning is shown: pick the word. */
    data class ChooseWord(override val note: Note, val options: List<String>) : Exercise

    /** The word is said aloud: pick it. */
    data class Listen(override val note: Note, val options: List<String>) : Exercise

    /** The meaning is shown: type the word. */
    data class Type(override val note: Note) : Exercise

    /** Tap each word and its meaning. */
    data class Match(val notes: List<Note>, val meanings: List<String>) : Exercise {
        override val note: Note get() = notes.first()
    }

    /** Whether answering it right or wrong says anything about the word (Intro doesn't). */
    val isQuestion get() = this !is Intro
}

/** How a typed answer compares with the word. */
enum class Check {
    RIGHT,

    /** Right but for accents, capitals or the article: counted, with a reminder. */
    ALMOST,
    WRONG,
}

object Exercises {
    private const val OPTIONS = 4
    private const val MATCH_PAIRS = 5

    /**
     * A lesson for [words]: each is introduced and recognised, then all are matched,
     * then each is recalled (picked from its meaning, heard, or typed).
     */
    fun lesson(words: List<Note>, pool: List<Note>, random: Random, canListen: Boolean): List<Exercise> {
        val out = ArrayList<Exercise>()
        for (pair in words.chunked(2)) {
            for (w in pair) out += Exercise.Intro(w)
            for (w in pair) out += chooseMeaning(w, pool, random)
        }
        match(words, random)?.let { out += it }
        words.shuffled(random).forEachIndexed { i, w ->
            out += when (i % 3) {
                0 -> chooseWord(w, pool, random)
                1 -> if (canListen) listen(w, pool, random) else chooseWord(w, pool, random)
                else -> Exercise.Type(w)
            }
        }
        return out
    }

    /**
     * An exercise for reviewing [card]: recognising the word while it's still being
     * learned, recalling it (picking, hearing or typing) once it's in review, and
     * mostly typing once it's well known.
     */
    fun review(note: Note, card: Card, pool: List<Note>, random: Random, canListen: Boolean): Exercise {
        val roll = random.nextInt(100)
        return when {
            card.isLearning || card.state == CardState.NEW -> when {
                roll < 45 -> chooseMeaning(note, pool, random)
                roll < 75 || !canListen -> chooseWord(note, pool, random)
                else -> listen(note, pool, random)
            }
            card.interval < 7 -> when {
                roll < 35 -> chooseWord(note, pool, random)
                roll < 60 && canListen -> listen(note, pool, random)
                else -> Exercise.Type(note)
            }
            else -> if (roll < 25 && canListen) listen(note, pool, random) else Exercise.Type(note)
        }
    }

    /** A practice round (nothing is rescheduled) over [words]. */
    fun practice(words: List<Note>, pool: List<Note>, random: Random, canListen: Boolean): List<Exercise> {
        val out = ArrayList<Exercise>()
        match(words.shuffled(random), random)?.let { out += it }
        words.shuffled(random).forEach { w ->
            out += when (random.nextInt(4)) {
                0 -> chooseMeaning(w, pool, random)
                1 -> if (canListen) listen(w, pool, random) else chooseWord(w, pool, random)
                2 -> chooseWord(w, pool, random)
                else -> Exercise.Type(w)
            }
        }
        return out
    }

    fun chooseMeaning(note: Note, pool: List<Note>, random: Random) =
        Exercise.ChooseMeaning(note, options(note, pool, random) { it.meaning })

    fun chooseWord(note: Note, pool: List<Note>, random: Random) =
        Exercise.ChooseWord(note, options(note, pool, random) { it.word })

    fun listen(note: Note, pool: List<Note>, random: Random) =
        Exercise.Listen(note, options(note, pool, random) { it.word })

    /** Up to [MATCH_PAIRS] of [words] whose words and meanings are all different, or null if too few. */
    fun match(words: List<Note>, random: Random): Exercise.Match? {
        val picked = ArrayList<Note>()
        for (w in words) {
            if (picked.size == MATCH_PAIRS) break
            if (picked.none { it.word == w.word || it.meaning == w.meaning }) picked += w
        }
        if (picked.size < 3) return null
        return Exercise.Match(picked.shuffled(random), picked.map { it.meaning }.shuffled(random))
    }

    /**
     * The right answer and three others, shuffled. Others are taken from words of the
     * same kind where possible, and never share the right answer's text or meaning,
     * so exactly one option is right.
     */
    private fun options(note: Note, pool: List<Note>, random: Random, text: (Note) -> String): List<String> {
        val right = text(note)
        // Nothing that could also be right: the text of any word spelled the same or
        // meaning the same as this one.
        val seen = pool.filter { it.meaning == note.meaning || it.word == note.word }.mapTo(hashSetOf(right), text)
        val candidates = pool.filter { it.key != note.key && it.meaning != note.meaning && it.word != note.word }
        val sameKind = candidates.filter { it.partOfSpeech == note.partOfSpeech }.shuffled(random)
        val others = candidates.shuffled(random)
        val picked = ArrayList<String>()
        for (c in sameKind + others) {
            if (picked.size == OPTIONS - 1) break
            if (seen.add(text(c))) picked += text(c)
        }
        return (picked + right).shuffled(random)
    }

    private val article = Regex("""^(der|die|das|den|dem|des|ein|eine|le|la|les|l'|un|une)\s+|^l'""")
    private val marks = Regex("\\p{Mn}+")
    private val punctuation = Regex("""[.,!?¿¡;:"«»„“”()…]""")

    /** Straight apostrophes, no punctuation or extra spaces; capitals kept. */
    private fun clean(text: String): String =
        text.replace('’', '\'').replace(punctuation, " ").replace(Regex("\\s+"), " ").trim()

    /** Lower case, straight apostrophes, no punctuation or extra spaces. */
    fun normalize(text: String): String = clean(text).lowercase()

    private fun noAccents(text: String) = marks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")

    private fun noArticle(text: String) = text.replaceFirst(article, "").trim()

    /** Compares a typed answer with the word. */
    fun check(answer: String, note: Note): Check {
        val typedCase = clean(answer)
        val wantCase = clean(note.word)
        if (typedCase.isEmpty()) return Check.WRONG
        if (typedCase == wantCase) return Check.RIGHT
        val typed = typedCase.lowercase()
        val want = wantCase.lowercase()
        // Capitals only matter for German nouns.
        if (typed == want) return if (note.partOfSpeech == "n" && wantCase != want) Check.ALMOST else Check.RIGHT
        if (noAccents(typed) == noAccents(want)) return Check.ALMOST
        // A noun without its article, or with a different one, is nearly right:
        // the word is known, the gender isn't yet.
        if (note.partOfSpeech == "n" && noAccents(noArticle(typed)) == noAccents(noArticle(want))) return Check.ALMOST
        return Check.WRONG
    }

    /**
     * The Anki rating an answer earns: wrong is Again; nearly right or slow is Hard;
     * right is Good; typed perfectly and quickly, for a word already well known, Easy.
     */
    fun rating(exercise: Exercise, check: Check, tookMillis: Long, card: Card): Rating = when (check) {
        Check.WRONG -> Rating.AGAIN
        Check.ALMOST -> Rating.HARD
        Check.RIGHT -> when {
            tookMillis > SLOW_MILLIS -> Rating.HARD
            exercise is Exercise.Type && tookMillis < FAST_MILLIS && card.state == CardState.REVIEW && card.interval >= 7 -> Rating.EASY
            else -> Rating.GOOD
        }
    }

    private const val SLOW_MILLIS = 15_000L
    private const val FAST_MILLIS = 5_000L
}
