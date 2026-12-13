package com.mule.app.data

import com.mule.app.audio.NoteTracker

/** A recorded riff: a sound (.wav) or a video (.mp4, or another video kind if imported) in the riffs folder, and what you noted about it. */
data class Riff(
    val id: Long,
    val title: String,
    /** The file's name in the riffs folder. */
    val file: String,
    val durationMs: Long,
    /** When it was recorded, in epoch milliseconds. */
    val created: Long,
    val key: String = "",
    val bpm: Int? = null,
    val tuning: String = "",
    val tags: List<String> = emptyList(),
    val starred: Boolean = false,
    /** The notes the pitch finder heard, if it was recorded there or analysed. */
    val notes: List<NoteTracker.Note> = emptyList(),
    val memo: String = "",
) {
    val isVideo: Boolean get() = file.substringAfterLast('.', "").lowercase() in VIDEO_TYPES

    /** The file's media type, for sharing. */
    val mimeType: String get() = if (isVideo) VIDEO_TYPES.getValue(file.substringAfterLast('.').lowercase()) else "audio/wav"
}

/** The video file endings Mule keeps, and their media types. */
val VIDEO_TYPES = mapOf(
    "mp4" to "video/mp4",
    "m4v" to "video/x-m4v",
    "mov" to "video/quicktime",
    "3gp" to "video/3gpp",
    "webm" to "video/webm",
    "mkv" to "video/x-matroska",
)

/** The file ending to save an imported video under, from its media type or its original name; mp4 if neither says. */
fun videoExtension(mimeType: String?, name: String?): String {
    VIDEO_TYPES.entries.firstOrNull { it.value.equals(mimeType, ignoreCase = true) }?.let { return it.key }
    when (mimeType?.lowercase()) {
        "video/3gpp2" -> return "3gp"
        "video/mpeg4", "video/x-mp4" -> return "mp4"
    }
    val ext = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
    return if (ext in VIDEO_TYPES) ext else "mp4"
}

enum class RiffSort(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    TITLE("Title"),
    KEY("Key"),
    LONGEST("Longest first"),
}

/** Riffs matching a search, a tag and the starred/video/audio filters, in the chosen order. */
fun List<Riff>.filtered(
    query: String,
    tag: String?,
    starredOnly: Boolean,
    kind: Boolean?, // true: videos only, false: sounds only
    sort: RiffSort,
): List<Riff> {
    val q = query.trim()
    return filter { riff ->
        (q.isEmpty() || riff.title.contains(q, true) || riff.memo.contains(q, true) ||
            riff.key.contains(q, true) || riff.tags.any { it.contains(q, true) }) &&
            (tag == null || tag in riff.tags) &&
            (!starredOnly || riff.starred) &&
            (kind == null || riff.isVideo == kind)
    }.let { list ->
        when (sort) {
            RiffSort.NEWEST -> list.sortedByDescending { it.created }
            RiffSort.OLDEST -> list.sortedBy { it.created }
            RiffSort.TITLE -> list.sortedBy { it.title.lowercase() }
            RiffSort.KEY -> list.sortedWith(compareBy<Riff> { it.key.isEmpty() }.thenBy { it.key }.thenByDescending { it.created })
            RiffSort.LONGEST -> list.sortedByDescending { it.durationMs }
        }
    }
}

/** Tags typed as "metal, intro , Metal" → ["metal", "intro"]. */
fun parseTags(text: String): List<String> =
    text.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
