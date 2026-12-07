package com.gildroid.home.data

/** The Gildroid family, in the order the home screen shows them. */
object Gildroid {
    const val MANAGER = "io.github.yuri054.gildroid"
    const val WORD_NERD = "io.github.yuri054.wordnerd"

    data class Member(val packageName: String, val name: String)

    val family = listOf(
        Member(WORD_NERD, "Word Nerd"),
        Member("com.buchmory.app", "Buchmory"),
        Member("io.github.yuri054.scribidib", "Scribidib"),
        Member("io.github.yuri054.lingwah", "Lingwah"),
        Member(MANAGER, "Gildroid Manager"),
    )

    private val order = family.withIndex().associate { (i, m) -> m.packageName to i }

    /** True for a family app, including ones released after this version of the launcher. */
    fun isFamily(packageName: String): Boolean =
        packageName in order || packageName.startsWith("io.github.yuri054.")

    /** The family apps that are installed (your own profile only), in family order. */
    fun installed(apps: List<LaunchableApp>, self: String): List<LaunchableApp> =
        apps.filter { !it.isWork && it.packageName != self && isFamily(it.packageName) }
            .distinctBy { it.packageName }
            .sortedWith(compareBy({ order[it.packageName] ?: Int.MAX_VALUE }, { it.label }))

    /** Family apps that aren't installed yet, which Gildroid Manager can install. */
    fun missing(apps: List<LaunchableApp>): List<Member> {
        val have = apps.mapTo(HashSet()) { it.packageName }
        return family.filter { it.packageName !in have }
    }
}
