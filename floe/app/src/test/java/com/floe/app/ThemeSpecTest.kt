package com.floe.app

import com.floe.app.ui.theme.ThemeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ThemeSpecTest {
    private fun builtIn(name: String) = ThemeSpec.parse(File("src/main/assets/themes/$name.json").readText())

    @Test fun floeClassicKeepsTheOriginalLook() {
        val t = builtIn("floe-classic")
        assertEquals("Floe Classic", t.name)
        assertTrue(t.dynamicColor && t.hasBothLooks)
        assertEquals(ThemeSpec.Font.SERIF, t.titleFont)
        assertEquals(0xFF23698CL, t.light!!["primary"])
        assertEquals(0xFF8FCDF6L, t.dark!!["primary"])
        assertEquals(ThemeSpec.Layout(), t.layout)
    }

    @Test fun nightglowIsDarkOnlyWithItsOwnLayout() {
        val t = builtIn("nightglow")
        assertNull(t.light)
        assertTrue(t.isDark(wantDark = false))
        assertEquals(0xFF000000L, t.look(dark = false)["background"])
        assertTrue(t.layout.centered && t.layout.circleButtons && t.layout.groupedSettings)
        assertEquals("cover", t.layout.glow)
        assertEquals(ThemeSpec.Font.SANS, t.titleFont)
        assertEquals(500, t.titleWeight)
        assertFalse(t.dynamicColor)
        assertTrue(t.layout.filledCards && t.layout.cardRows)
        assertEquals("drift", t.layout.glowMotion)
        assertEquals(72, t.layout.glowStrength)
        assertTrue(t.layout.coverAccent)
        assertEquals(listOf(0xFF4C8DF6L, 0xFF9B72CBL, 0xFFD96570L), t.gradient)
    }

    @Test fun glowStrengthStaysInRange() {
        val t = ThemeSpec.parse("""{"format":"floe-theme","name":"x","colors":{"dark":{}},"layout":{"glowStrength":400}}""")
        assertEquals(100, t.layout.glowStrength)
        assertFalse(t.layout.filledCards)
        assertFalse(t.layout.coverAccent)
        assertFalse(t.layout.bevelled || t.layout.chipsHeader || t.layout.initialAvatar)
    }

    @Test fun wavelengthIsGlossyWithWaves() {
        val t = builtIn("wavelength")
        assertEquals("Wavelength", t.name)
        assertNull(t.light)
        assertEquals(300, t.titleWeight)
        assertEquals("wave", t.layout.glow)
        assertEquals("gloss", t.layout.edges)
        assertTrue(t.layout.filledCards && t.layout.cardRows)
        assertFalse(t.layout.bevelled || t.layout.coverAccent)
        assertEquals(3, t.gradient.size)
    }

    @Test fun encoreMovesThingsAround() {
        val t = builtIn("encore")
        assertEquals("Encore", t.name)
        assertTrue(t.layout.chipsHeader && t.layout.initialAvatar)
        assertEquals("fade", t.layout.navBar)
        assertEquals("deep", t.layout.miniPlayer)
        assertEquals("find", t.layout.listHeader)
        assertEquals("scroll", t.layout.player)
        assertEquals("wash", t.layout.likedCover)
        assertEquals("tight", t.layout.text)
        assertEquals("light", t.layout.searchField)
        assertEquals("light", t.layout.playButton)
        assertEquals("plain", t.layout.playerButtons)
        assertEquals(0xFF000000L, t.dark!!["onPrimary"])
    }

    @Test fun exportedThemesReadBackTheSame() {
        for (name in listOf("floe-classic", "nightglow", "wavelength", "encore")) {
            val t = builtIn(name)
            assertEquals(t, ThemeSpec.parse(ThemeSpec.write(t)))
        }
    }

    @Test fun smallThemesFillInTheRest() {
        val t = ThemeSpec.parse("""{"format":"floe-theme","name":"Sea Glass!","colors":{"light":{"primary":"#2a9d8f","background":"#80FFFFFF"}}}""")
        assertEquals("sea-glass", t.id)
        assertEquals(0xFF2A9D8FL, t.light!!["primary"])
        assertEquals(0x80FFFFFFL, t.light!!["background"])
        assertFalse(t.isDark(wantDark = true))
        assertEquals(ThemeSpec.Corners(), t.corners)
    }

    @Test fun mistakesAreExplained() {
        fun problem(json: String) = assertThrows(IllegalArgumentException::class.java) { ThemeSpec.parse(json) }.message
        assertEquals("That file isn't a Floe theme.", problem("""{"name":"x"}"""))
        assertEquals("The theme has no colours (colors.dark or colors.light).", problem("""{"format":"floe-theme","name":"x"}"""))
        assertEquals("\"primery\" isn't a colour Floe knows.", problem("""{"format":"floe-theme","name":"x","colors":{"dark":{"primery":"#000000"}}}"""))
        assertEquals("\"blue\" for primary isn't a colour like #1A2B3C.", problem("""{"format":"floe-theme","name":"x","colors":{"dark":{"primary":"blue"}}}"""))
        assertEquals(
            "layout.glow can be none or cover or accent or wave, not \"rainbow\".",
            problem("""{"format":"floe-theme","name":"x","colors":{"dark":{}},"layout":{"glow":"rainbow"}}"""),
        )
        assertEquals("A gradient needs two to four colours.", problem("""{"format":"floe-theme","name":"x","colors":{"dark":{}},"gradient":["#000000"]}"""))
        assertEquals("\"pink\" in gradient isn't a colour like #1A2B3C.", problem("""{"format":"floe-theme","name":"x","colors":{"dark":{}},"gradient":["#000000","pink"]}"""))
    }
}
