package com.gildroid.manager

import com.gildroid.manager.data.Catalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class CatalogTest {
    @Test fun parsesEntriesAndSkipsInvalidOnes() {
        val apps = Catalog.parse(
            """
            [
              {"id":"a","name":"Alpha","summary":"s","description":"d","repo":"me/alpha","package":"com.a","accent":"#112233"},
              {"id":"b","name":"","repo":"me/b","package":"com.b"},
              {"id":"c","name":"C","repo":"no-slash","package":"com.c"},
              {"id":"a","name":"Duplicate","repo":"me/a2","package":"com.a2"},
              {"id":"gildroid-manager","name":"Impostor","repo":"x/y","package":"x.y"}
            ]
            """.trimIndent(),
        )
        assertEquals(listOf("a", Catalog.SELF_ID), apps.map { it.id })
        assertEquals(0xFF112233L, apps[0].accent)
        assertEquals(Catalog.self, apps.last())
    }

    @Test fun parsesColours() {
        assertEquals(0xFF4FA3A5L, Catalog.parseColor("#4FA3A5"))
        assertEquals(0x804FA3A5L, Catalog.parseColor("804FA3A5"))
        assertNull(Catalog.parseColor("#12"))
        assertNull(Catalog.parseColor("zzzzzz"))
    }

    private fun published(name: String) = listOf(File("../$name"), File(name)).first { it.isFile }.readText()

    /** The published catalog-v2.json must describe the same apps as the built-in list. */
    @Test fun publishedCatalogMatchesBuiltIn() {
        assertEquals(Catalog.builtIn, Catalog.parse(published("catalog-v2.json")))
    }

    /**
     * catalog.json is read by versions 1.0 and 1.1, which ignore tag prefixes, so it
     * may only list apps with a repository of their own.
     */
    @Test fun legacyCatalogOnlyHasAppsWithTheirOwnRepository() {
        val legacy = Catalog.parse(published("catalog.json"))
        assertEquals(Catalog.builtIn.filter { it.tagPrefix.isEmpty() }, legacy)
    }
}
