package com.floe.app.api

/** Takes tags like "[Explicit]" or "(Clean Version)" out of names, which say nothing about the music. */
object NameTags {
    private val tag = Regex(
        """\s*[\[(](?:explicit|clean|dirty)(?:\s+(?:version|edit|content|lyrics|album))?[\])]""",
        RegexOption.IGNORE_CASE,
    )

    fun clean(name: String): String = tag.replace(name, "").trim().ifEmpty { name }
}
