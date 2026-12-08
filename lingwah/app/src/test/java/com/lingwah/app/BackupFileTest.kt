package com.lingwah.app

import com.lingwah.app.data.BackupFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupFileTest {
    @Test
    fun roundTrip() {
        val original = BackupFile(
            format = "lingwah-backup",
            schema = 2,
            created = 1_765_000_000_000L,
            tables = mapOf(
                "a" to listOf(
                    mapOf("id" to 1L, "kg" to 71.25, "name" to "Café \"au lait\"\nline two", "gone" to null),
                    mapOf("id" to 2L, "kg" to 70.5, "name" to "", "gone" to 5L),
                ),
                "empty" to emptyList(),
            ),
            prefs = mapOf(
                "settings" to mapOf(
                    "flag" to true,
                    "count" to 20,
                    "big" to 9_000_000_000L,
                    "height" to 172.5f,
                    "theme" to "DARK",
                    "ids" to setOf("1", "22"),
                ),
            ),
        )
        val back = BackupFile.parse(original.toJson(), "lingwah-backup", "not ours")
        assertEquals(2, back.schema)
        assertEquals(original.created, back.created)
        assertEquals(original.tables, back.tables)
        assertEquals(original.prefs, back.prefs)
        assertNull(back.tables.getValue("a")[0]["gone"])
    }

    @Test
    fun refusesOtherFiles() {
        val e = assertThrows(IllegalArgumentException::class.java) { BackupFile.parse("{\"format\":\"something-else\"}", "lingwah-backup", "not ours") }
        assertEquals("not ours", e.message)
        assertThrows(IllegalArgumentException::class.java) { BackupFile.parse("not json", "lingwah-backup", "not ours") }
    }
}
