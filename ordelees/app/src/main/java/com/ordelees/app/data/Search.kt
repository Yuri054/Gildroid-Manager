package com.ordelees.app.data

import java.text.Normalizer

/** Food search: the words of a query, and how well a food name matches them. */
object Search {
    private val MARKS = Regex("\\p{Mn}+")
    private val NON_WORD = Regex("[^a-z0-9]+")

    /** Lower case, without accents, words separated by single spaces. */
    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(MARKS, "")
            .replace(NON_WORD, " ")
            .trim()

    /** The words to look for. A trailing "s" is dropped, so "apples" finds "apple". */
    fun tokens(query: String): List<String> =
        normalize(query).split(' ').filter { it.isNotEmpty() }.map { stem(it) }.distinct()

    private fun stem(w: String) = when {
        w.length > 4 && w.endsWith("ies") -> w.dropLast(3)
        w.length > 3 && w.endsWith("es") && !w.endsWith("ses") -> w.dropLast(1)
        w.length > 3 && w.endsWith('s') && !w.endsWith("ss") -> w.dropLast(1)
        else -> w
    }

    /**
     * Higher is better. Each word must appear somewhere; it counts more at the start of a
     * word, and most in the name's first part ("Apples" in "Apples, raw, with skin").
     * Short, plain names win over long ones, and "raw" over prepared dishes.
     */
    fun score(name: String, tokens: List<String>): Double {
        if (tokens.isEmpty()) return 0.0
        val norm = normalize(name)
        val head = normalize(name.substringBefore(','))
        val words = norm.split(' ')
        val headWords = head.split(' ')
        var score = 0.0
        for (t in tokens) {
            score += when {
                headWords.firstOrNull()?.startsWith(t) == true -> 6.0
                headWords.any { it.startsWith(t) } -> 4.0
                words.any { it.startsWith(t) } -> 2.0
                norm.contains(t) -> 0.5
                else -> return -1.0
            }
        }
        score -= words.size * 0.25
        if (words.size - headWords.size == 1 && words.last() == "raw") score += 1.0
        if (name.firstOrNull()?.isUpperCase() == true && name.takeWhile { it != ',' }.let { it.length > 3 && it == it.uppercase() }) {
            score -= 3.0 // brand-name rows like "APPLEBEE'S, ..." after the plain foods
        }
        return score
    }
}
