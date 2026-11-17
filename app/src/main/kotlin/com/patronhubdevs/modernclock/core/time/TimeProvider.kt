package com.patronhubdevs.modernclock.core.time

import java.time.Instant
import java.time.ZoneId

/**
 * Injectable clock. The zone is read on every call (never cached) so a system time-zone change is
 * picked up immediately, and so tests can fake both time and zone.
 */
interface TimeProvider {
    fun now(): Instant
    fun zone(): ZoneId
    fun nowMs(): Long = now().toEpochMilli()
}

class SystemTimeProvider : TimeProvider {
    override fun now(): Instant = Instant.now()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}
