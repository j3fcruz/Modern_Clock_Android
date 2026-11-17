package com.patronhubdevs.modernclock.core

import com.patronhubdevs.modernclock.core.time.LapRecord
import com.patronhubdevs.modernclock.core.time.SnoozeCalculator
import com.patronhubdevs.modernclock.core.time.StopwatchMath
import com.patronhubdevs.modernclock.core.time.TimerMath
import com.patronhubdevs.modernclock.core.time.TimerSnapshot
import com.patronhubdevs.modernclock.core.time.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TimerStopwatchSnoozeTest {
    // ---- Snooze ----
    @Test fun snooze_limits() {
        assertFalse(SnoozeCalculator.canSnooze(0, 0))
        assertTrue(SnoozeCalculator.canSnooze(2, 3))
        assertFalse(SnoozeCalculator.canSnooze(3, 3))
        assertTrue(SnoozeCalculator.canSnooze(500, SnoozeCalculator.UNLIMITED))
        assertEquals(1, SnoozeCalculator.remaining(2, 3))
        assertNull(SnoozeCalculator.remaining(2, SnoozeCalculator.UNLIMITED))
    }

    @Test fun snooze_nextTime_andClamping() {
        val now = Instant.parse("2026-03-10T07:00:00Z")
        assertEquals(Instant.parse("2026-03-10T07:09:00Z"), SnoozeCalculator.nextSnoozeAt(now, 9))
        assertEquals(Instant.parse("2026-03-10T07:01:00Z"), SnoozeCalculator.nextSnoozeAt(now, 0))
        assertEquals(Instant.parse("2026-03-10T08:00:00Z"), SnoozeCalculator.nextSnoozeAt(now, 999))
    }

    // ---- Timer ----
    private val base = TimerSnapshot(durationMs = 60_000, status = TimerStatus.IDLE)

    @Test fun timer_start_countdown_finish() {
        val t = TimerMath.start(base, 1_000)
        assertEquals(60_000, TimerMath.remainingMs(t, 1_000))
        assertEquals(30_000, TimerMath.remainingMs(t, 31_000))
        assertEquals(0, TimerMath.remainingMs(t, 999_999))
        assertEquals(TimerStatus.FINISHED, TimerMath.settle(t, 61_000).status)
        assertEquals(TimerStatus.RUNNING, TimerMath.settle(t, 60_999).status)
    }

    @Test fun timer_pause_resume_keepsRemaining() {
        val t = TimerMath.start(base, 0)
        val p = TimerMath.pause(t, 20_000)
        assertEquals(TimerStatus.PAUSED, p.status)
        assertEquals(40_000, TimerMath.remainingMs(p, 500_000)) // time passing while paused changes nothing
        val r = TimerMath.resume(p, 100_000)
        assertEquals(40_000, TimerMath.remainingMs(r, 100_000))
        assertEquals(140_000, r.endsAtEpochMs)
    }

    @Test fun timer_cancel_and_restart() {
        val t = TimerMath.start(base, 0)
        val c = TimerMath.cancel(t)
        assertEquals(TimerStatus.IDLE, c.status)
        assertEquals(60_000, TimerMath.remainingMs(c, 5))
        val r = TimerMath.restart(t, 50_000)
        assertEquals(110_000, r.endsAtEpochMs)
    }

    @Test fun timer_pause_onlyAppliesToRunning() {
        assertEquals(base, TimerMath.pause(base, 10))
        assertEquals(base, TimerMath.resume(base, 10))
    }

    @Test fun timer_hms_roundsUp() {
        assertEquals(Triple(0L, 1L, 0L), TimerMath.hms(60_000))
        assertEquals(Triple(0L, 0L, 1L), TimerMath.hms(1))
        assertEquals(Triple(1L, 1L, 1L), TimerMath.hms(3_661_000))
        assertEquals(Triple(0L, 0L, 0L), TimerMath.hms(0))
    }

    // ---- Stopwatch ----
    @Test fun stopwatch_running_usesMonotonicDelta() {
        assertEquals(5_500, StopwatchMath.elapsedMs(1_000, true, 10_000, 14_500))
        assertEquals(1_000, StopwatchMath.elapsedMs(1_000, false, 10_000, 99_999))
    }

    @Test fun stopwatch_ignoresWallClockChanges_whileMonotonicValid() {
        // Wall clock jumped back an hour, monotonic clock is the source of truth.
        assertEquals(4_000, StopwatchMath.elapsedMs(0, true, 10_000, 14_000, startedWallMs = 5_000_000, nowWallMs = 1_000_000))
    }

    @Test fun stopwatch_rebootFallsBackToWallClock() {
        // elapsedRealtime restarted (now < started) -> use wall delta.
        assertEquals(7_000, StopwatchMath.elapsedMs(0, true, 500_000, 2_000, startedWallMs = 100_000, nowWallMs = 107_000))
    }

    @Test fun stopwatch_laps_andSplits() {
        val l1 = StopwatchMath.nextLap(emptyList(), 12_000)
        val l2 = StopwatchMath.nextLap(listOf(l1), 30_000)
        val l3 = StopwatchMath.nextLap(listOf(l1, l2), 35_000)
        assertEquals(LapRecord(1, 12_000, 12_000), l1)
        assertEquals(LapRecord(2, 18_000, 30_000), l2)
        assertEquals(LapRecord(3, 5_000, 35_000), l3)
        assertEquals(3 to 2, StopwatchMath.bestAndWorst(listOf(l1, l2, l3)))
        assertEquals(null to null, StopwatchMath.bestAndWorst(listOf(l1)))
    }

    @Test fun stopwatch_format() {
        assertEquals("00:01.234", StopwatchMath.format(1_234))
        assertEquals("1:01:01.000", StopwatchMath.format(3_661_000))
        assertEquals("00:01.23", StopwatchMath.format(1_234, centis = true))
    }
}
