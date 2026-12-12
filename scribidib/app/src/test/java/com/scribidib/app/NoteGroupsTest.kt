package com.scribidib.app

import com.scribidib.app.data.NoteGroups
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class NoteGroupsTest {
    private val zone = ZoneOffset.UTC
    // A Thursday.
    private val today = LocalDate.of(2026, 12, 10)
    private fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000

    @Test fun groupsByWhenEdited() {
        Locale.setDefault(Locale.US)
        assertEquals("This week", NoteGroups.label(at(2026, 12, 10), today, zone))
        assertEquals("This week", NoteGroups.label(at(2026, 12, 7), today, zone)) // Monday
        assertEquals("This month", NoteGroups.label(at(2026, 12, 6), today, zone))
        assertEquals("November", NoteGroups.label(at(2026, 11, 30), today, zone))
        assertEquals("2025", NoteGroups.label(at(2025, 12, 31), today, zone))
    }

    @Test fun datesUnderCards() {
        Locale.setDefault(Locale.US)
        assertEquals("Dec 7", NoteGroups.date(at(2026, 12, 7), today, zone))
        assertEquals("Mar 2, 2025", NoteGroups.date(at(2025, 3, 2), today, zone))
    }
}
