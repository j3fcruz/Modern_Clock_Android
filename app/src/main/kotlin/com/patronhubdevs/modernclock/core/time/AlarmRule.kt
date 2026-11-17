package com.patronhubdevs.modernclock.core.time

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Pure description of when an alarm should ring, independent of Android and of persistence.
 *
 * - [daysOfWeek] empty => one-time alarm: rings on [oneTimeDate] if set, otherwise at the next
 *   occurrence of [hour]:[minute].
 * - [exceptionDates] are local dates on which the alarm must not ring (holidays, "skip next").
 */
data class AlarmRule(
    val hour: Int,
    val minute: Int,
    val daysOfWeek: Set<DayOfWeek> = emptySet(),
    val oneTimeDate: LocalDate? = null,
    val exceptionDates: Set<LocalDate> = emptySet(),
) {
    init {
        require(hour in 0..23) { "hour must be 0..23" }
        require(minute in 0..59) { "minute must be 0..59" }
    }

    val isRecurring: Boolean get() = daysOfWeek.isNotEmpty()
}
