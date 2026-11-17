package com.patronhubdevs.modernclock.core

import com.patronhubdevs.modernclock.core.time.DaysMask
import com.patronhubdevs.modernclock.core.time.WorldTime
import com.patronhubdevs.modernclock.core.time.ZoneCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class WorldTimeAndMaskTest {
    private val ny = ZoneId.of("America/New_York")
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val kolkata = ZoneId.of("Asia/Kolkata")

    @Test fun mask_roundTrip() {
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY)
        val mask = DaysMask.toMask(days)
        assertEquals(0b1000101, mask)
        assertEquals(days, DaysMask.toSet(mask))
        assertEquals(DaysMask.ALL, DaysMask.toMask(DayOfWeek.entries.toSet()))
        assertTrue(DaysMask.toSet(0).isEmpty())
        assertEquals(DaysMask.WEEKDAYS, DaysMask.toMask(DayOfWeek.entries.filter { it.value <= 5 }.toSet()))
    }

    @Test fun summary_text() {
        val us = java.util.Locale.US
        assertEquals("Once", DaysMask.summary(0, locale = us))
        assertEquals("Every day", DaysMask.summary(DaysMask.ALL, locale = us))
        assertEquals("Weekdays", DaysMask.summary(DaysMask.WEEKDAYS, locale = us))
        assertEquals("Weekends", DaysMask.summary(DaysMask.WEEKEND, locale = us))
        assertEquals("Mon, Wed, Fri", DaysMask.summary(DaysMask.toMask(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)), locale = us))
    }

    @Test fun offsetLabel_reflectsDst() {
        assertEquals("UTC-05:00", WorldTime.offsetLabel(ny, Instant.parse("2026-01-15T12:00:00Z")))
        assertEquals("UTC-04:00", WorldTime.offsetLabel(ny, Instant.parse("2026-07-15T12:00:00Z")))
        assertEquals("UTC+05:30", WorldTime.offsetLabel(kolkata, Instant.parse("2026-07-15T12:00:00Z")))
        assertEquals("UTC", WorldTime.offsetLabel(ZoneId.of("UTC"), Instant.parse("2026-07-15T12:00:00Z")))
    }

    @Test fun dayDifference_acrossDateLine() {
        val at = Instant.parse("2026-07-15T20:00:00Z") // 16:00 NY, 05:00 next day Tokyo
        assertEquals(1, WorldTime.dayDifference(ny, tokyo, at))
        assertEquals(-1, WorldTime.dayDifference(tokyo, ny, at))
        assertEquals(0, WorldTime.dayDifference(ny, ny, at))
        assertEquals("Tomorrow", WorldTime.dayLabel(1))
        assertEquals("Yesterday", WorldTime.dayLabel(-1))
    }

    @Test fun hoursAhead_fractional_andDstAware() {
        assertEquals(5.5, WorldTime.hoursAhead(ZoneId.of("UTC"), kolkata, Instant.parse("2026-07-15T12:00:00Z")), 0.0001)
        // US shifts to DST on 2026-03-08; London does on 2026-03-29, so the gap is 4h in between.
        assertEquals(4.0, WorldTime.hoursAhead(ny, ZoneId.of("Europe/London"), Instant.parse("2026-03-15T12:00:00Z")), 0.0001)
        assertEquals(5.0, WorldTime.hoursAhead(ny, ZoneId.of("Europe/London"), Instant.parse("2026-02-15T12:00:00Z")), 0.0001)
    }

    @Test fun dayNight() {
        fun at(h: Int) = ZonedDateTime.of(LocalDateTime.of(2026, 6, 1, h, 0), ZoneId.of("UTC"))
        assertFalse(WorldTime.isDaytime(at(5)))
        assertTrue(WorldTime.isDaytime(at(6)))
        assertTrue(WorldTime.isDaytime(at(17)))
        assertFalse(WorldTime.isDaytime(at(18)))
    }

    @Test fun convert_sameInstant() {
        val r = WorldTime.convert(LocalDateTime.of(2026, 7, 15, 9, 0), ny, tokyo)
        assertEquals(LocalDateTime.of(2026, 7, 15, 22, 0), r.toLocalDateTime())
    }

    @Test fun catalog_search() {
        assertEquals("UTC", ZoneCatalog.search("utc").first().id)
        assertEquals("Asia/Tokyo", ZoneCatalog.search("tokyo").first().id)
        assertEquals("America/New_York", ZoneCatalog.search("new york").first().id)
        assertTrue(ZoneCatalog.search("zzzznotacity").isEmpty())
        assertTrue(ZoneCatalog.search("").isNotEmpty())
        assertEquals("Los Angeles", ZoneCatalog.entry("America/Los_Angeles").city)
    }
}
