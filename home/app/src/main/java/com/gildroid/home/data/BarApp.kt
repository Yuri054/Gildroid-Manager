package com.gildroid.home.data

/** An app added to the shortcut bar, with the flat icon it shows. */
data class BarApp(val key: String, val glyph: String) {
    /** Its place in the bar's order (see [IconOrder]). */
    val id: String get() = ID_PREFIX + key

    companion object {
        const val ID_PREFIX = "app:"

        /** Saved one to a line, "glyph|app key" (app keys can't hold a newline). */
        fun encode(apps: List<BarApp>): String = apps.joinToString("\n") { "${it.glyph}|${it.key}" }

        fun decode(text: String?): List<BarApp> = text.orEmpty().lines().mapNotNull { line ->
            val bar = line.indexOf('|')
            if (bar <= 0 || bar == line.length - 1) null else BarApp(line.substring(bar + 1), line.substring(0, bar))
        }.distinctBy { it.key }
    }
}
