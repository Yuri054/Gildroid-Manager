package com.gildroid.home.data

/** A screen you've added, after home and the progress page: a widget and some apps. */
data class Screen(val id: Int, val widget: Int? = null, val apps: List<String> = emptyList()) {
    companion object {
        const val MAX_SCREENS = 5
        const val MAX_APPS = 16

        /** One screen to a line: its id, its widget (0 for none), then its app keys, tab separated. */
        fun encode(screens: List<Screen>): String =
            screens.joinToString("\n") { (listOf(it.id.toString(), (it.widget ?: 0).toString()) + it.apps).joinToString("\t") }

        fun decode(text: String?): List<Screen> = text.orEmpty().split('\n').mapNotNull { line ->
            val parts = line.split('\t')
            val id = parts[0].toIntOrNull() ?: return@mapNotNull null
            Screen(id, parts.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }, parts.drop(2).filter { it.isNotEmpty() })
        }
    }
}
