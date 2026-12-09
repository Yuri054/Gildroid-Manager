package com.gildroid.home

import com.gildroid.home.data.BarApp
import com.gildroid.home.data.BarGlyphs
import com.gildroid.home.data.BarSpot
import com.gildroid.home.data.Gildroid
import com.gildroid.home.data.IconOrder
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Favourite
import com.gildroid.home.data.Favourites
import com.gildroid.home.data.letterIndex
import com.gildroid.home.data.search
import com.gildroid.home.data.Weather
import com.gildroid.home.data.WeatherKind
import com.gildroid.home.data.WeatherNow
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
        assertEquals(listOf("Lingwah", "Ordelees", "Mule", "Floe"), Gildroid.missing(list).map { it.name })
    }

    @Test
    fun foldRemovesAccents() {
        assertEquals("ecrire a l'ete", LaunchableApp.fold("Écrire à l'Été"))
    }

    @Test
    fun weatherCodesGroupAsPeopleSayThem() {
        assertEquals(WeatherKind.CLEAR_DAY, WeatherKind.of(0, isDay = true))
        assertEquals(WeatherKind.CLEAR_NIGHT, WeatherKind.of(0, isDay = false))
        assertEquals(WeatherKind.PARTLY_DAY, WeatherKind.of(2, isDay = true))
        assertEquals(WeatherKind.CLOUDY, WeatherKind.of(3, isDay = true))
        assertEquals(WeatherKind.FOG, WeatherKind.of(45, isDay = true))
        assertEquals(WeatherKind.DRIZZLE, WeatherKind.of(53, isDay = true))
        assertEquals(WeatherKind.RAIN, WeatherKind.of(63, isDay = false))
        assertEquals(WeatherKind.RAIN, WeatherKind.of(81, isDay = true))
        assertEquals(WeatherKind.SNOW, WeatherKind.of(75, isDay = true))
        assertEquals(WeatherKind.SNOW, WeatherKind.of(86, isDay = true))
        assertEquals(WeatherKind.STORM, WeatherKind.of(95, isDay = true))
        assertEquals(WeatherKind.CLOUDY, WeatherKind.of(12345, isDay = true))
    }

    @Test
    fun locationIsRoundedToAboutAKilometre() {
        assertEquals(37.42, Weather.round(37.4219983), 0.0)
        assertEquals(-122.08, Weather.round(-122.084), 0.0)
    }

    @Test
    fun temperatures() {
        assertEquals("49°F", WeatherNow(49, fahrenheit = true, code = 0, isDay = true, time = 0).text)
        assertEquals("-3°C", WeatherNow(-3, fahrenheit = false, code = 71, isDay = true, time = 0).text)
    }

    @Test
    fun everyFamilyAppHasAGlyph() {
        for (m in Gildroid.family) assertTrue(m.name, Gildroid.glyph(m.packageName) != null)
        assertEquals(Gildroid.family.size, Gildroid.family.mapNotNull { Gildroid.glyph(it.packageName) }.toSet().size)
    }

    @Test
    fun iconOrderKeepsChoicesAndPlacesNewcomers() {
        val all = listOf("wordnerd", "buchmory", IconOrder.PHONE, IconOrder.BROWSER)
        assertEquals(all, IconOrder.arrange(all, null))
        // Saved: browser first; a removed app is dropped; a new one goes at the end.
        val saved = listOf(IconOrder.BROWSER, "gone", "wordnerd", IconOrder.PHONE)
        assertEquals(listOf(IconOrder.BROWSER, "wordnerd", IconOrder.PHONE, "buchmory"), IconOrder.arrange(all, saved))
    }

    @Test
    fun movingTakesThePlaceTapped() {
        val order = listOf("a", "b", "c", "d")
        // Forward: "a" to where "c" is.
        assertEquals(listOf("b", "c", "a", "d"), IconOrder.move(order, "a", 2))
        // Backward: "d" to where "b" is.
        assertEquals(listOf("a", "d", "b", "c"), IconOrder.move(order, "d", 1))
        assertEquals(order, IconOrder.move(order, "x", 0))
        // Hidden icons keep their place in what's saved.
        assertEquals(listOf("b", "a", IconOrder.MUSIC), IconOrder.toSave(listOf("b", "a"), listOf("a", IconOrder.MUSIC, "b")))
    }

    @Test
    fun barSpotSnapsToTheGridAndSurvivesSaving() {
        assertEquals(BarSpot(2, 3), BarSpot.parse(BarSpot(2, 3).toString()))
        assertEquals(null, BarSpot.parse("nonsense"))
        // Three buttons on a five-column grid start no further right than column 2.
        assertEquals(BarSpot(2, 0), BarSpot(4, -1).fitted(3))
        assertEquals(BarSpot(0, BarSpot.ROWS - 1), BarSpot(-2, 40).fitted(3))
        // A grid of 100 by 80 cells, a bar 40 high: centred in its row.
        assertEquals(BarSpot(1, 2), BarSpot.nearest(x = 120f, y = 180f, cellW = 100f, cellH = 80f, barH = 40f, buttons = 3))
    }

    @Test
    fun barAppsSurviveSaving() {
        val apps = listOf(BarApp("com.google.android.apps.bard/.Main", "gemini"), BarApp("a.b/.C#10", "star"))
        assertEquals(apps, BarApp.decode(BarApp.encode(apps)))
        assertEquals(emptyList<BarApp>(), BarApp.decode(null))
        assertEquals(listOf(BarApp("x/.Y", "mail")), BarApp.decode("mail|x/.Y\nbroken\n|nokey\nmail|"))
        assertEquals("app:x/.Y", BarApp("x/.Y", "mail").id)
    }

    @Test
    fun barIconsAreGuessedFromTheApp() {
        assertEquals("gemini", BarGlyphs.suggest("Gemini", "com.google.android.apps.bard"))
        assertEquals("sparkles", BarGlyphs.suggest("ChatGPT", "com.openai.chatgpt"))
        assertEquals("mail", BarGlyphs.suggest("Gmail", "com.google.android.gm"))
        assertEquals("lock", BarGlyphs.suggest("Bitwarden Password Manager", "com.x8bit.bitwarden"))
        assertEquals("music", BarGlyphs.suggest("YouTube Music", "com.google.android.apps.youtube.music"))
        assertEquals("play", BarGlyphs.suggest("YouTube", "com.google.android.youtube"))
        assertEquals("star", BarGlyphs.suggest("Zzyzx", "org.zzyzx"))
        // Every name is unique, and an unknown one falls back to the star.
        assertEquals(BarGlyphs.all.size, BarGlyphs.all.map { it.name }.toSet().size)
        assertEquals("star", BarGlyphs.named("gone").name)
    }

    @Test
    fun drawerLetters() {
        val list = listOf(app("1Password"), app("Calculator"), app("Camera"), app("Écrire"), app("Maps"))
        assertEquals(listOf('#' to 0, 'C' to 1, 'E' to 3, 'M' to 4), letterIndex(list))
        assertEquals(emptyList<Pair<Char, Int>>(), letterIndex(emptyList()))
    }

    @Test
    fun drawerFavourites() {
        val a = Favourite.App("a/.A")
        val b = Favourite.App("b/.B")
        val c = Favourite.App("c/.C")
        var list: List<Favourite> = listOf(a, b, c)
        // Old saves were plain keys, and still read.
        assertEquals(list, Favourites.decode(listOf("a/.A", "b/.B", "c/.C")))

        list = Favourites.group(list, c.id, a.id, "g1")
        assertEquals(listOf(Favourite.Group("g1", "Group", listOf("a/.A", "c/.C")), b), list)
        assertTrue(Favourites.contains(list, "c/.C"))
        assertEquals(list, Favourites.decode(Favourites.encode(list)))

        list = Favourites.group(list, b.id, "g1", "g2")
        assertEquals(listOf(Favourite.Group("g1", "Group", listOf("a/.A", "c/.C", "b/.B"))), list)
        list = Favourites.rename(list, "g1", "Mail\tand chat")
        assertEquals("Mail and chat", (list[0] as Favourite.Group).name)
        assertEquals(list, Favourites.decode(Favourites.encode(list)))

        list = Favourites.takeOut(list, "g1", "b/.B")
        assertEquals(listOf(Favourite.Group("g1", "Mail and chat", listOf("a/.A", "c/.C")), b), list)
        // A group left with one app becomes that app.
        list = Favourites.remove(list, "c/.C")
        assertEquals(listOf(a, b), list)

        list = Favourites.add(list, "c/.C")
        assertEquals(listOf(a, b, c), list)
        // Reordering only what's shown leaves the rest in place.
        assertEquals(listOf(c, b, a), Favourites.reorder(list, listOf(c.id, a.id)))
        val grouped = Favourites.group(list, a.id, b.id, "g3")
        assertEquals(listOf(b, a, c), Favourites.ungroup(grouped, "g3"))
        // A group can't be dropped into something.
        assertEquals(grouped, Favourites.group(grouped, "g3", c.id, "g4"))
    }
}
