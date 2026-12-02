package com.gildroid.manager.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** A block of GitHub-flavoured Markdown, reduced to what release notes use. */
@Immutable
sealed interface MdBlock {
    val text: String
    data class Heading(override val text: String) : MdBlock
    data class Bullet(override val text: String, val level: Int) : MdBlock
    data class Paragraph(override val text: String) : MdBlock
}

object Markdown {
    private val bullet = Regex("""^(\s*)[-*+]\s+(.*)$""")
    private val numbered = Regex("""^(\s*)\d+[.)]\s+(.*)$""")
    private val heading = Regex("""^#{1,6}\s+(.*?)\s*#*$""")
    private val comment = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)

    fun parse(source: String): List<MdBlock> {
        val blocks = ArrayList<MdBlock>()
        val paragraph = StringBuilder()
        fun flush() {
            if (paragraph.isNotBlank()) blocks += MdBlock.Paragraph(paragraph.toString().trim())
            paragraph.clear()
        }
        for (raw in comment.replace(source.replace("\r\n", "\n"), "").lines()) {
            val line = raw.trimEnd()
            if (line.isBlank()) { flush(); continue }
            val h = heading.matchEntire(line.trimStart())
            val item = if (h == null) bullet.matchEntire(line) ?: numbered.matchEntire(line) else null
            when {
                h != null -> {
                    flush()
                    blocks += MdBlock.Heading(h.groupValues[1])
                }
                item != null -> {
                    flush()
                    blocks += MdBlock.Bullet(item.groupValues[2], item.groupValues[1].length / 2)
                }
                paragraph.isEmpty() && blocks.lastOrNull() is MdBlock.Bullet && raw.startsWith("  ") -> {
                    // Continuation of a list item.
                    val last = blocks.removeAt(blocks.lastIndex) as MdBlock.Bullet
                    blocks += last.copy(text = last.text + " " + line.trim())
                }
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(line.trim())
                }
            }
        }
        flush()
        return blocks
    }

    private val inline = Regex("""\*\*(.+?)\*\*|__(.+?)__|`([^`]+)`|\[([^\]]+)]\([^)]*\)|(?<![*\w])\*(?!\s)(.+?)\*(?!\w)""")

    /** Applies bold, italics and code spans; links keep their text. */
    fun inline(text: String): AnnotatedString = buildAnnotatedString {
        var last = 0
        for (m in inline.findAll(text)) {
            append(text, last, m.range.first)
            val g = m.groupValues
            when {
                g[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(g[1]) }
                g[2].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(g[2]) }
                g[3].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(g[3]) }
                g[4].isNotEmpty() -> append(g[4])
                g[5].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[5]) }
            }
            last = m.range.last + 1
        }
        append(text, last, text.length)
    }
}

@Composable
fun MarkdownText(source: String, modifier: Modifier = Modifier) {
    val blocks = remember(source) { Markdown.parse(source).map { it to Markdown.inline(it.text) } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((block, text) in blocks) {
            when (block) {
                is MdBlock.Heading -> Text(
                    text, style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
                is MdBlock.Bullet -> Row(Modifier.padding(start = (block.level * 16).dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
                is MdBlock.Paragraph -> Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
