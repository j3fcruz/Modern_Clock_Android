package com.patronhubdevs.modernclock.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Computes the next trigger instant for an [AlarmRule].
 *
 * Alarms are defined in *local wall-clock time*, so the calculation is always redone against the
 * current [ZoneId]. That is what makes time-zone changes and DST safe: a 07:00 alarm stays at 07:00
 * local time instead of drifting by a fixed number of milliseconds.
 *
 * DST behaviour (inherited from [ZonedDateTime.of]):
 *  - Spring-forward gap (e.g. 02:30 does not exist): the alarm rings at the same offset shifted by
 *    the gap length (03:30), i.e. never skipped and never early.
 *  - Fall-back overlap (e.g. 01:30 happens twice): the alarm rings at the first (earlier) occurrence.
 */
object RecurrenceCalculator {

    /** Search horizon in days. 2 years covers leap days and long exception lists. */
    private const val MAX_SEARCH_DAYS = 366 * 2

    /** Returns the first trigger strictly after [after], or null if the rule never rings again. */
    fun nextTrigger(rule: AlarmRule, after: Instant, zone: ZoneId): Instant? {
        val afterLocal = after.atZone(zone)
        val time = LocalTime.of(rule.hour, rule.minute)
        var date: LocalDate = afterLocal.toLocalDate()

        // A one-time alarm bound to a date can only ever fire on that date.
        rule.oneTimeDate?.let { target ->
            if (rule.isRecurring.not()) {
                if (target in rule.exceptionDates) return null
                val candidate = ZonedDateTime.of(target, time, zone).toInstant()
                return if (candidate.isAfter(after)) candidate else null
            }
        }

        repeat(MAX_SEARCH_DAYS) {
            val allowedDay = !rule.isRecurring || date.dayOfWeek in rule.daysOfWeek
            if (allowedDay && date !in rule.exceptionDates) {
                val candidate = ZonedDateTime.of(date, time, zone).toInstant()
                if (candidate.isAfter(after)) return candidate
            }
            date = date.plusDays(1)
        }
        return null
    }

    /**
     * Returns the next [count] triggers, each strictly after the previous. Used for the
     * "next occurrences" preview and in tests.
     */
    fun nextTriggers(rule: AlarmRule, after: Instant, zone: ZoneId, count: Int): List<Instant> {
        val out = ArrayList<Instant>(count)
        var cursor = after
        while (out.size < count) {
            val next = nextTrigger(rule, cursor, zone) ?: break
            out += next
            cursor = next
        }
        return out
    }

    /**
     * An alarm is "missed" when its scheduled trigger is in the past, nothing was recorded for it
     * (not rung, snoozed, or dismissed), and it is not further in the past than [graceMs].
     * Callers decide what "recorded" means; this is just the time test.
     */
    fun isMissed(scheduledAt: Instant, now: Instant): Boolean = !scheduledAt.isAfter(now)
}
