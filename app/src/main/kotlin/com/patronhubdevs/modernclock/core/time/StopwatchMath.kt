package com.patronhubdevs.modernclock.core.time

/** One recorded lap. [splitMs] is the total elapsed time, [lapMs] the time since the previous lap. */
data class LapRecord(val index: Int, val lapMs: Long, val splitMs: Long)

/**
 * Stopwatch arithmetic. Elapsed time uses a monotonic clock (SystemClock.elapsedRealtime), which
 * is unaffected by the user changing the wall clock or time zone. elapsedRealtime restarts at
 * reboot, so when it goes backwards the wall-clock delta is used as a fallback.
 */
object StopwatchMath {
    fun elapsedMs(
        accumulatedMs: Long,
        running: Boolean,
        startedElapsedRealtime: Long,
        nowElapsedRealtime: Long,
        startedWallMs: Long = 0L,
        nowWallMs: Long = 0L,
    ): Long {
        if (!running) return accumulatedMs
        var delta = nowElapsedRealtime - startedElapsedRealtime
        if (delta < 0) delta = (nowWallMs - startedWallMs).coerceAtLeast(0) // rebooted while running
        return accumulatedMs + delta
    }

    fun nextLap(previous: List<LapRecord>, totalElapsedMs: Long): LapRecord {
        val lastSplit = previous.lastOrNull()?.splitMs ?: 0L
        return LapRecord(
            index = previous.size + 1,
            lapMs = (totalElapsedMs - lastSplit).coerceAtLeast(0),
            splitMs = totalElapsedMs,
        )
    }

    fun bestAndWorst(laps: List<LapRecord>): Pair<Int?, Int?> {
        if (laps.size < 2) return null to null
        return laps.minBy { it.lapMs }.index to laps.maxBy { it.lapMs }.index
    }

    /** mm:ss.cc style text with hours only when needed. */
    fun format(ms: Long, centis: Boolean = false): String {
        val v = ms.coerceAtLeast(0)
        val h = v / 3_600_000
        val m = (v / 60_000) % 60
        val s = (v / 1000) % 60
        val frac = if (centis) "." + "%02d".format((v % 1000) / 10) else "." + "%03d".format(v % 1000)
        return if (h > 0) "%d:%02d:%02d%s".format(h, m, s, frac) else "%02d:%02d%s".format(m, s, frac)
    }
}
