package com.patronhubdevs.modernclock.core

import com.patronhubdevs.modernclock.core.time.ClockFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class ClockFormatTest {
    private val utc = ZoneId.of("UTC")
    private val us = Locale.US
    private fun t(h: Int, m: Int, s: Int = 0) = ZonedDateTime.of(2026, 11, 13, h, m, s, 0, utc)

    @Test fun twentyFourHour() {
        assertEquals("07:05", ClockFormat.timeText(t(7, 5), true, false, us))
        assertEquals("00:00:09", ClockFormat.timeText(t(0, 0, 9), true, true, us))
        assertEquals("23:59", ClockFormat.timeText(t(23, 59), true, false, us))
    }

    @Test fun twelveHour_midnightNoonAndPm() {
        assertEquals("12:00 AM", ClockFormat.timeText(t(0, 0), false, false, us))
        assertEquals("12:30 PM", ClockFormat.timeText(t(12, 30), false, false, us))
        assertEquals("1:05 PM", ClockFormat.timeText(t(13, 5), false, false, us))
        assertEquals("11:59:59 PM", ClockFormat.timeText(t(23, 59, 59), false, true, us))
    }

    @Test fun parts() {
        val p = ClockFormat.timeParts(t(15, 7, 3), false, us)
        assertEquals("3", p.hours); assertEquals("07", p.minutes); assertEquals("03", p.seconds); assertEquals("PM", p.amPm)
        assertEquals(null, ClockFormat.timeParts(t(15, 7), true, us).amPm)
    }

    @Test fun weekNumber_isoLike() {
        // 2026-11-13 is in ISO week 46; Locale.FRANCE uses ISO weeks (Monday start, min 4 days).
        assertEquals(46, ClockFormat.weekNumber(t(12, 0), Locale.FRANCE))
    }

    @Test fun untilText() {
        val base = Instant.parse("2026-11-13T00:00:00Z")
        assertEquals("in under a minute", ClockFormat.untilText(base, base.plusSeconds(30)))
        assertEquals("in 5 min", ClockFormat.untilText(base, base.plusSeconds(5 * 60 + 10)))
        assertEquals("in 8 h 12 min", ClockFormat.untilText(base, base.plusSeconds(8 * 3600 + 12 * 60)))
        assertEquals("in 2 d 3 h", ClockFormat.untilText(base, base.plusSeconds((2 * 24 + 3) * 3600L)))
        assertEquals("now", ClockFormat.untilText(base, base.minusSeconds(1)))
    }

    @Test fun alarmWhen_usesZoneAndFormat() {
        val ms = ZonedDateTime.of(2026, 11, 16, 7, 30, 0, 0, ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()
        assertEquals("Mon 07:30", ClockFormat.alarmWhen(ms, ZoneId.of("Asia/Tokyo"), true, us))
        assertEquals("Mon 7:30 AM", ClockFormat.alarmWhen(ms, ZoneId.of("Asia/Tokyo"), false, us))
    }

    @Test fun hourMinute_forAlarmRows() {
        assertEquals("6", ClockFormat.hourMinute(6, 0, false, us).hours)
        assertEquals("AM", ClockFormat.hourMinute(6, 0, false, us).amPm)
        assertEquals("18", ClockFormat.hourMinute(18, 0, true, us).hours)
    }
}
