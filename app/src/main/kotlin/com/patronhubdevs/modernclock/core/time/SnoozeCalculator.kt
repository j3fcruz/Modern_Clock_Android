package com.patronhubdevs.modernclock.core.time

import java.time.Duration
import java.time.Instant

/**
 * Snooze rules.
 * `maxSnoozes`: 0 disables snooze, [UNLIMITED] (-1) allows any number, N>0 allows N snoozes.
 */
object SnoozeCalculator {
    const val UNLIMITED = -1
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 60

    fun canSnooze(snoozesUsed: Int, maxSnoozes: Int): Boolean = when {
        maxSnoozes == UNLIMITED -> true
        maxSnoozes <= 0 -> false
        else -> snoozesUsed < maxSnoozes
    }

    fun remaining(snoozesUsed: Int, maxSnoozes: Int): Int? =
        if (maxSnoozes == UNLIMITED) null else (maxSnoozes - snoozesUsed).coerceAtLeast(0)

    fun nextSnoozeAt(now: Instant, minutes: Int): Instant =
        now.plus(Duration.ofMinutes(minutes.coerceIn(MIN_MINUTES, MAX_MINUTES).toLong()))
}
