package com.gildroid.home

import com.gildroid.home.data.Gildroid
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTest {
    private fun app(label: String, pkg: String = "com.example." + label.lowercase().replace(" ", ""), work: Boolean = false) =
        LaunchableApp(
            key = "$pkg/.Main" + if (work) "#10" else "",
            label = label,
            packageName = pkg,
            className = "$pkg.Main",
            userSerial = if (work) 10 else 0,
            isWork = work,
        )

    private val apps = listOf(
        app("Calculator"), app("Calendar"), app("Camera"), app("Chrome"), app("Écrire"),
        app("Google Play Store"), app("Maps"), app("Play Games"), app("Recorder"),
    )

    @Test
    fun emptySearchKeepsEverything() {
        assertEquals(apps, search(apps, ""))
        assertEquals(apps, search(apps, "   "))
    }

    @Test
    fun prefixMatchesComeFirst() {
        assertEquals(listOf("Calculator", "Calendar"), search(apps, "cal").map { it.label })
        assertEquals(listOf("Play Games", "Google Play Store"), search(apps, "play").map { it.label })
    }

    @Test
    fun containsMatchesComeLast() {
        assertEquals(listOf("Camera", "Play Games"), search(apps, "am").map { it.label })
        assertEquals("Recorder", search(apps, "cord").single().label)
    }

    @Test
    fun accentsAndCaseDontMatter() {
        assertEquals("Écrire", search(apps, "ECRI").single().label)
        assertEquals("Écrire", search(apps, "écri").single().label)
    }

    @Test
    fun initialsFindLongNames() {
        assertEquals("Google Play Store", search(apps, "gps").single().label)
        // A single letter is too vague for initials.
        assertFalse(search(apps, "g").any { it.label == "Calculator" })
    }

    @Test
    fun familyIsInOrderAndSkipsWorkAndSelf() {
        val list = listOf(
            app("Scribidib", "io.github.yuri054.scribidib"),
            app("Word Nerd", Gildroid.WORD_NERD),
            app("Word Nerd", Gildroid.WORD_NERD, work = true),
            app("Gildroid Home", "io.github.yuri054.gildroidhome"),
            app("Gildroid Manager", Gildroid.MANAGER),
            app("Future", "io.github.yuri054.future"),
            app("Maps"),
            app("Buchmory", "com.buchmory.app"),
        )
        val family = Gildroid.installed(list, "io.github.yuri054.gildroidhome")
        assertEquals(listOf("Word Nerd", "Buchmory", "Scribidib", "Gildroid Manager", "Future"), family.map { it.label })
        assertTrue(family.none { it.isWork })
        assertEquals(listOf("Lingwah"), Gildroid.missing(list).map { it.name })
    }

    @Test
    fun foldRemovesAccents() {
        assertEquals("ecrire a l'ete", LaunchableApp.fold("Écrire à l'Été"))
    }
}
