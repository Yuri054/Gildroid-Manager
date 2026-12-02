package com.gildroid.manager

import com.gildroid.manager.ui.components.Markdown
import com.gildroid.manager.ui.components.MdBlock
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownTest {
    @Test fun parsesReleaseNotes() {
        val blocks = Markdown.parse(
            """
            ## What's new

            - Update from inside the app
            - Reading time is only shown
              when you've recorded some
            <!-- hidden -->
            ## Install

            Download **Buchmory-*.apk** below
            and open it.
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                MdBlock.Heading("What's new"),
                MdBlock.Bullet("Update from inside the app", 0),
                MdBlock.Bullet("Reading time is only shown when you've recorded some", 0),
                MdBlock.Heading("Install"),
                MdBlock.Paragraph("Download **Buchmory-*.apk** below and open it."),
            ),
            blocks,
        )
    }

    @Test fun parsesNestedAndNumberedLists() {
        val blocks = Markdown.parse("1. One\n  * Sub\n2) Two")
        assertEquals(
            listOf(MdBlock.Bullet("One", 0), MdBlock.Bullet("Sub", 1), MdBlock.Bullet("Two", 0)),
            blocks,
        )
    }
}
