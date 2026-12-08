package com.gildroid.home.data

import android.content.ComponentName
import androidx.compose.runtime.Immutable
import java.text.Normalizer

/** An app icon you can tap: one launcher activity, in your profile or the work profile. */
@Immutable
data class LaunchableApp(
    /** Unique and stable: "package/class", plus "#serial" for work-profile apps. */
    val key: String,
    val label: String,
    val packageName: String,
    val className: String,
    /** UserManager serial number of the profile the app is in. */
    val userSerial: Long,
    val isWork: Boolean,
) {
    val component: ComponentName get() = ComponentName(packageName, className)

    /** The label, lower-case and without accents, for matching searches. */
    val searchKey: String = fold(label)

    companion object {
        private val marks = Regex("\\p{Mn}+")

        /** "Écrire" and "ecrire" match: lower-case, accents removed. */
        fun fold(text: String): String =
            marks.replace(Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD), "")

        fun key(component: ComponentName, work: Boolean, serial: Long): String =
            component.flattenToShortString().let { if (work) "$it#$serial" else it }
    }
}

/**
 * Apps whose label matches the query, best first: labels that start with it, then
 * labels with a word that starts with it, then labels that contain it anywhere.
 * Each group keeps the drawer's alphabetical order.
 */
fun search(apps: List<LaunchableApp>, query: String): List<LaunchableApp> {
    val q = LaunchableApp.fold(query.trim())
    if (q.isEmpty()) return apps
    val starts = ArrayList<LaunchableApp>()
    val wordStarts = ArrayList<LaunchableApp>()
    val contains = ArrayList<LaunchableApp>()
    for (app in apps) {
        val key = app.searchKey
        val at = key.indexOf(q)
        when {
            at < 0 -> if (initials(key).startsWith(q) && q.length > 1) wordStarts += app
            at == 0 -> starts += app
            !key[at - 1].isLetterOrDigit() -> wordStarts += app
            else -> contains += app
        }
    }
    return starts + wordStarts + contains
}

/** "google play store" → "gps", so a few letters find a long name. */
private fun initials(key: String): String = buildString {
    var newWord = true
    for (c in key) {
        if (c.isLetterOrDigit()) {
            if (newWord) append(c)
            newWord = false
        } else {
            newWord = true
        }
    }
}

/** The letter an app is filed under in the drawer's A–Z scroller: A to Z, or # for anything else. */
fun indexLetter(app: LaunchableApp): Char {
    val c = app.searchKey.firstOrNull()?.uppercaseChar() ?: return '#'
    return if (c in 'A'..'Z') c else '#'
}

/** Each letter that starts an app in [apps], with where its first app is, in the order they come. */
fun letterIndex(apps: List<LaunchableApp>): List<Pair<Char, Int>> {
    val seen = HashSet<Char>()
    return buildList {
        apps.forEachIndexed { i, app -> if (seen.add(indexLetter(app))) add(indexLetter(app) to i) }
    }
}
