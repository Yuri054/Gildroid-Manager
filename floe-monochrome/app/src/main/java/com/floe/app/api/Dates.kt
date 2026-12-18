package com.floe.app.api

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A server's date and time as a moment, whichever way it writes it: ISO with or without a zone
 * or fraction ("2026-12-14T20:01:02.123Z", "2026-12-14 20:01:02"), a date alone, the web's
 * "Sat, 06 Dec 2026 19:41:48 GMT", Bandcamp's "06 Dec 2026 19:41:48 GMT", or seconds or
 * milliseconds since 1970. Servers differ, so their dates can't be sorted as text.
 */
object Dates {
    private val bandcampStyle = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss zzz", Locale.ENGLISH)

    fun millis(text: String?): Long? {
        val s = text?.trim().orEmpty()
        if (s.isEmpty()) return null
        if (s.all { it.isDigit() }) return s.toLongOrNull()?.let { if (s.length <= 10) it * 1000 else it }
        val iso = s.replace(' ', 'T')
        return runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(iso).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDate.parse(s).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
            ?: runCatching { ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { ZonedDateTime.parse(s, bandcampStyle).toInstant().toEpochMilli() }.getOrNull()
    }
}
