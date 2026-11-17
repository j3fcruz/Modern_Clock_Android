package com.patronhubdevs.modernclock.core.time

enum class TimerStatus { IDLE, RUNNING, PAUSED, FINISHED }

/**
 * Persisted timer state. A running timer stores its absolute end in wall-clock epoch millis so it
 * survives process death and reboot (the matching AlarmManager entry is re-created on boot).
 */
data class TimerSnapshot(
    val durationMs: Long,
    val status: TimerStatus,
    val endsAtEpochMs: Long = 0L,
    val remainingAtPauseMs: Long = durationMs,
)

object TimerMath {
    fun remainingMs(t: TimerSnapshot, nowEpochMs: Long): Long = when (t.status) {
        TimerStatus.IDLE -> t.durationMs
        TimerStatus.PAUSED -> t.remainingAtPauseMs.coerceIn(0, t.durationMs)
        TimerStatus.RUNNING -> (t.endsAtEpochMs - nowEpochMs).coerceIn(0, t.durationMs)
        TimerStatus.FINISHED -> 0L
    }

    fun start(t: TimerSnapshot, nowEpochMs: Long): TimerSnapshot = t.copy(
        status = TimerStatus.RUNNING,
        endsAtEpochMs = nowEpochMs + t.durationMs,
        remainingAtPauseMs = t.durationMs,
    )

    fun pause(t: TimerSnapshot, nowEpochMs: Long): TimerSnapshot {
        if (t.status != TimerStatus.RUNNING) return t
        return t.copy(status = TimerStatus.PAUSED, remainingAtPauseMs = remainingMs(t, nowEpochMs))
    }

    fun resume(t: TimerSnapshot, nowEpochMs: Long): TimerSnapshot {
        if (t.status != TimerStatus.PAUSED) return t
        return t.copy(status = TimerStatus.RUNNING, endsAtEpochMs = nowEpochMs + t.remainingAtPauseMs)
    }

    fun restart(t: TimerSnapshot, nowEpochMs: Long): TimerSnapshot = start(t, nowEpochMs)

    fun cancel(t: TimerSnapshot): TimerSnapshot = t.copy(
        status = TimerStatus.IDLE, endsAtEpochMs = 0L, remainingAtPauseMs = t.durationMs,
    )

    /** Promotes a RUNNING timer whose end has passed to FINISHED. */
    fun settle(t: TimerSnapshot, nowEpochMs: Long): TimerSnapshot =
        if (t.status == TimerStatus.RUNNING && nowEpochMs >= t.endsAtEpochMs)
            t.copy(status = TimerStatus.FINISHED) else t

    /** Splits a millisecond duration for display. */
    fun hms(ms: Long): Triple<Long, Long, Long> {
        val totalSec = (ms.coerceAtLeast(0) + 999) / 1000 // ceil: 0:00:00 only when truly done
        return Triple(totalSec / 3600, (totalSec / 60) % 60, totalSec % 60)
    }
}
