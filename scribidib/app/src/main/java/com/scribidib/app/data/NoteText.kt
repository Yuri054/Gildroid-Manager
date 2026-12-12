package com.scribidib.app.data

/**
 * The few marks a note's text can carry, kept as plain characters so the note stays readable
 * anywhere: **bold**, *italic*, ~~struck through~~, "# " before a heading line, and "☐ " or
 * "☑ " before a checklist line.
 */
object NoteText {
    const val BOX = '☐'
    const val TICKED = '☑'

    /** Where the line holding [index] starts. */
    fun lineStart(text: String, index: Int): Int = text.lastIndexOf('\n', (index - 1).coerceAtLeast(-1)).let { if (index == 0) 0 else it + 1 }

    /**
     * Puts [mark] around [start] to [end], or takes it off if it's already there. With nothing
     * chosen, puts a pair of marks at the cursor to type between. Returns the new text and the
     * new selection.
     */
    fun toggleWrap(text: String, start: Int, end: Int, mark: String): Triple<String, Int, Int> {
        val s = minOf(start, end).coerceIn(0, text.length)
        val e = maxOf(start, end).coerceIn(0, text.length)
        val before = text.substring(0, s)
        val after = text.substring(e)
        if (before.endsWith(mark) && after.startsWith(mark)) {
            val t = before.dropLast(mark.length) + text.substring(s, e) + after.drop(mark.length)
            return Triple(t, s - mark.length, e - mark.length)
        }
        val chosen = text.substring(s, e)
        if (chosen.length >= mark.length * 2 && chosen.startsWith(mark) && chosen.endsWith(mark)) {
            val inner = chosen.substring(mark.length, chosen.length - mark.length)
            return Triple(before + inner + after, s, s + inner.length)
        }
        return Triple(before + mark + chosen + mark + after, s + mark.length, e + mark.length)
    }

    /**
     * For the line holding [cursor]: adds [prefix] at its start, or takes it off if it's there.
     * For checklists, a ticked box counts as the prefix too. Returns the text and new cursor.
     */
    fun toggleLinePrefix(text: String, cursor: Int, prefix: String): Pair<String, Int> {
        val c = cursor.coerceIn(0, text.length)
        val ls = lineStart(text, c)
        val line = text.substring(ls)
        val existing = when {
            line.startsWith(prefix) -> prefix
            prefix == "$BOX " && line.startsWith("$TICKED ") -> "$TICKED "
            else -> null
        }
        return if (existing != null) {
            Pair(text.substring(0, ls) + line.drop(existing.length), (c - existing.length).coerceAtLeast(ls))
        } else {
            Pair(text.substring(0, ls) + prefix + line, c + prefix.length)
        }
    }

    /** Ticks or unticks the checklist box at the start of the line holding [index], if it has one. */
    fun toggleBox(text: String, index: Int): String? {
        val ls = lineStart(text, index.coerceIn(0, text.length))
        val ch = text.getOrNull(ls) ?: return null
        val swapped = when (ch) {
            BOX -> TICKED
            TICKED -> BOX
            else -> return null
        }
        return text.substring(0, ls) + swapped + text.substring(ls + 1)
    }

    /**
     * After Enter at [cursor] (just past the new line break): if the line before was a checklist
     * item, starts the new line with a box too; if that item was left empty, takes its box off
     * instead, ending the list. Null when the line before wasn't a checklist item.
     */
    fun continueList(text: String, cursor: Int): Pair<String, Int>? {
        if (cursor < 1 || cursor > text.length || text[cursor - 1] != '\n') return null
        val prevStart = lineStart(text, cursor - 1)
        val prev = text.substring(prevStart, cursor - 1)
        if (!prev.startsWith("$BOX ") && !prev.startsWith("$TICKED ")) return null
        return if (prev.length == 2) {
            Pair(text.substring(0, prevStart) + text.substring(cursor), prevStart)
        } else {
            Pair(text.substring(0, cursor) + "$BOX " + text.substring(cursor), cursor + 2)
        }
    }

    /** The text without its marks, for previews. */
    fun plain(text: String): String = text
        .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
        .replace(Regex("""(?<!\*)\*(?!\*)(.+?)(?<!\*)\*(?!\*)"""), "$1")
        .replace(Regex("""~~(.+?)~~"""), "$1")
        .replace(Regex("""(?m)^# """), "")
}
