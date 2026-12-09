package com.gildroid.home.data

import com.gildroid.home.R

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
        Member("io.github.yuri054.ordelees", "Ordelees"),
        Member("io.github.yuri054.mule", "Mule"),
        Member("io.github.yuri054.floe", "Floe"),
        Member(MANAGER, "Gildroid Manager"),
    )

    /** Each app's flat white glyph, for the simple icons. */
    private val glyphs = mapOf(
        WORD_NERD to R.drawable.glyph_word_nerd,
        "com.buchmory.app" to R.drawable.glyph_buchmory,
        "io.github.yuri054.scribidib" to R.drawable.glyph_scribidib,
        "io.github.yuri054.lingwah" to R.drawable.glyph_lingwah,
        "io.github.yuri054.ordelees" to R.drawable.glyph_ordelees,
        "io.github.yuri054.mule" to R.drawable.glyph_mule,
        "io.github.yuri054.floe" to R.drawable.glyph_floe,
        MANAGER to R.drawable.glyph_manager,
    )

    fun glyph(packageName: String): Int? = glyphs[packageName]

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
