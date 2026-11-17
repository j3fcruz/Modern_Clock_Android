package com.patronhubdevs.modernclock.core

import com.patronhubdevs.modernclock.core.time.AlarmRule
import com.patronhubdevs.modernclock.core.time.RecurrenceCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceCalculatorTest {
    private val utc = ZoneId.of("UTC")
    private val newYork = ZoneId.of("America/New_York")

    private fun at(zone: ZoneId, y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        ZonedDateTime.of(LocalDateTime.of(y, mo, d, h, mi), zone)

    @Test fun oneTime_laterToday() {
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(7, 30), at(utc, 2026, 3, 10, 6, 0).toInstant(), utc)
        assertEquals(at(utc, 2026, 3, 10, 7, 30).toInstant(), next)
    }

    @Test fun oneTime_alreadyPassed_rollsToTomorrow() {
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(7, 30), at(utc, 2026, 3, 10, 8, 0).toInstant(), utc)
        assertEquals(at(utc, 2026, 3, 11, 7, 30).toInstant(), next)
    }

    @Test fun trigger_isStrictlyAfter_now() {
        val now = at(utc, 2026, 3, 10, 7, 30).toInstant()
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(7, 30), now, utc)
        assertEquals(at(utc, 2026, 3, 11, 7, 30).toInstant(), next)
    }

    @Test fun midnight_alarm_atEndOfDay() {
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(0, 0), at(utc, 2026, 3, 10, 23, 59).toInstant(), utc)
        assertEquals(at(utc, 2026, 3, 11, 0, 0).toInstant(), next)
    }

    @Test fun weekly_pickNextSelectedWeekday() {
        // 2026-03-10 is a Tuesday. Mon/Wed/Fri alarm -> Wednesday 11th.
        val rule = AlarmRule(6, 0, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        val next = RecurrenceCalculator.nextTrigger(rule, at(utc, 2026, 3, 10, 12, 0).toInstant(), utc)
        assertEquals(at(utc, 2026, 3, 11, 6, 0).toInstant(), next)
    }

    @Test fun weekly_sameWeekday_timePassed_goesNextWeek() {
        val rule = AlarmRule(6, 0, setOf(DayOfWeek.TUESDAY))
        val next = RecurrenceCalculator.nextTrigger(rule, at(utc, 2026, 3, 10, 12, 0).toInstant(), utc)
        assertEquals(at(utc, 2026, 3, 17, 6, 0).toInstant(), next)
    }

    @Test fun monthYearBoundary() {
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(8, 0), at(utc, 2026, 12, 31, 9, 0).toInstant(), utc)
        assertEquals(at(utc, 2027, 1, 1, 8, 0).toInstant(), next)
    }

    @Test fun leapYear_feb28_to_feb29() {
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(8, 0), at(utc, 2028, 2, 28, 9, 0).toInstant(), utc)
        assertEquals(at(utc, 2028, 2, 29, 8, 0).toInstant(), next)
    }

    @Test fun nonLeapYear_feb28_to_mar1() {
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(8, 0), at(utc, 2027, 2, 28, 9, 0).toInstant(), utc)
        assertEquals(at(utc, 2027, 3, 1, 8, 0).toInstant(), next)
    }

    @Test fun exceptionDate_isSkipped_skipNext() {
        val rule = AlarmRule(7, 0, exceptionDates = setOf(LocalDate.of(2026, 3, 11)))
        val next = RecurrenceCalculator.nextTrigger(rule, at(utc, 2026, 3, 10, 12, 0).toInstant(), utc)
        assertEquals(at(utc, 2026, 3, 12, 7, 0).toInstant(), next)
    }

    @Test fun holidayException_onRecurringWeekday() {
        val rule = AlarmRule(
            7, 0, setOf(DayOfWeek.MONDAY),
            exceptionDates = setOf(LocalDate.of(2026, 3, 16)),
        )
        val next = RecurrenceCalculator.nextTrigger(rule, at(utc, 2026, 3, 10, 12, 0).toInstant(), utc)
        assertEquals(at(utc, 2026, 3, 23, 7, 0).toInstant(), next)
    }

    @Test fun oneTimeDate_future_and_past() {
        val rule = AlarmRule(9, 0, oneTimeDate = LocalDate.of(2026, 5, 1))
        assertEquals(at(utc, 2026, 5, 1, 9, 0).toInstant(),
            RecurrenceCalculator.nextTrigger(rule, at(utc, 2026, 3, 10, 0, 0).toInstant(), utc))
        assertNull(RecurrenceCalculator.nextTrigger(rule, at(utc, 2026, 5, 1, 9, 1).toInstant(), utc))
    }

    @Test fun oneTimeDate_withException_neverRings() {
        val d = LocalDate.of(2026, 5, 1)
        val rule = AlarmRule(9, 0, oneTimeDate = d, exceptionDates = setOf(d))
        assertNull(RecurrenceCalculator.nextTrigger(rule, at(utc, 2026, 3, 10, 0, 0).toInstant(), utc))
    }

    @Test fun dst_springForward_gapTime_isShiftedNotSkipped() {
        // 2026-03-08 02:30 does not exist in New York; clocks jump 02:00 -> 03:00.
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(2, 30), at(newYork, 2026, 3, 8, 0, 0).toInstant(), newYork)!!
        val local = next.atZone(newYork)
        assertEquals(LocalDate.of(2026, 3, 8), local.toLocalDate())
        assertEquals(3, local.hour)
        assertEquals(30, local.minute)
    }

    @Test fun dst_fallBack_overlapTime_firesFirstOccurrence() {
        // 2026-11-01 01:30 happens twice in New York (EDT then EST). Expect the earlier (EDT, -04:00).
        val next = RecurrenceCalculator.nextTrigger(AlarmRule(1, 30), at(newYork, 2026, 11, 1, 0, 0).toInstant(), newYork)!!
        assertEquals(-4 * 3600, next.atZone(newYork).offset.totalSeconds)
        assertEquals(1, next.atZone(newYork).hour)
    }

    @Test fun dst_alarmKeepsLocalTime_acrossTransition() {
        val rule = AlarmRule(7, 0)
        val before = RecurrenceCalculator.nextTrigger(rule, at(newYork, 2026, 3, 7, 5, 0).toInstant(), newYork)!!
        val after = RecurrenceCalculator.nextTrigger(rule, before, newYork)!!
        assertEquals(7, before.atZone(newYork).hour)
        assertEquals(7, after.atZone(newYork).hour)
        // Real elapsed time between the two is 23h (the day lost an hour), not 24h.
        assertEquals(23L * 3600, after.epochSecond - before.epochSecond)
    }

    @Test fun timeZoneChange_recomputesAgainstNewZone_withoutDrift() {
        val rule = AlarmRule(7, 0)
        val now = at(utc, 2026, 6, 1, 0, 0).toInstant()
        val inUtc = RecurrenceCalculator.nextTrigger(rule, now, utc)!!
        val tokyo = ZoneId.of("Asia/Tokyo")
        val inTokyo = RecurrenceCalculator.nextTrigger(rule, now, tokyo)!!
        assertEquals(7, inUtc.atZone(utc).hour)
        assertEquals(7, inTokyo.atZone(tokyo).hour)
        assertTrue(inTokyo != inUtc)
    }

    @Test fun nextTriggers_returnsOrderedSequence() {
        val rule = AlarmRule(6, 0, setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))
        val list = RecurrenceCalculator.nextTriggers(rule, at(utc, 2026, 3, 10, 0, 0).toInstant(), utc, 4)
        assertEquals(4, list.size)
        assertEquals(list.sorted(), list)
        assertEquals(DayOfWeek.THURSDAY, list[0].atZone(utc).dayOfWeek)
        assertEquals(DayOfWeek.MONDAY, list[1].atZone(utc).dayOfWeek)
    }

    @Test fun missed_detection() {
        val sched = at(utc, 2026, 3, 10, 7, 0).toInstant()
        assertTrue(RecurrenceCalculator.isMissed(sched, at(utc, 2026, 3, 10, 7, 1).toInstant()))
        assertTrue(!RecurrenceCalculator.isMissed(sched, at(utc, 2026, 3, 10, 6, 59).toInstant()))
    }
}
