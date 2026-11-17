package com.patronhubdevs.modernclock.data.repo

import android.os.SystemClock
import com.patronhubdevs.modernclock.core.time.LapRecord
import com.patronhubdevs.modernclock.core.time.StopwatchMath
import com.patronhubdevs.modernclock.core.time.TimeProvider
import com.patronhubdevs.modernclock.core.time.TimerMath
import com.patronhubdevs.modernclock.core.time.TimerSnapshot
import com.patronhubdevs.modernclock.core.time.TimerStatus
import com.patronhubdevs.modernclock.data.db.StopwatchDao
import com.patronhubdevs.modernclock.data.db.StopwatchLapEntity
import com.patronhubdevs.modernclock.data.db.StopwatchSessionEntity
import com.patronhubdevs.modernclock.data.db.TimerDao
import com.patronhubdevs.modernclock.data.db.TimerEntity
import com.patronhubdevs.modernclock.widget.WidgetRefresher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

interface MonotonicClock { fun elapsedRealtimeMs(): Long }

@Singleton
class AndroidMonotonicClock @Inject constructor() : MonotonicClock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}

// ------------------------------------------------------------------------------------------ timers

fun TimerEntity.snapshot() = TimerSnapshot(
    durationMs = durationMs,
    status = runCatching { TimerStatus.valueOf(status) }.getOrDefault(TimerStatus.IDLE),
    endsAtEpochMs = endsAtEpochMs,
    remainingAtPauseMs = remainingAtPauseMs,
)

fun TimerEntity.with(s: TimerSnapshot) = copy(
    status = s.status.name, endsAtEpochMs = s.endsAtEpochMs, remainingAtPauseMs = s.remainingAtPauseMs,
)

class InvalidTimerException(message: String) : Exception(message)

/** A timer that just completed. [repeating] means another cycle already started automatically. */
data class FiredTimer(val timer: TimerEntity, val repeating: Boolean)

@Singleton
class TimerRepository @Inject constructor(
    private val dao: TimerDao,
    private val scheduler: AlarmScheduling,
    private val time: TimeProvider,
    private val refresher: WidgetRefresher,
) {
    fun observeAll(): Flow<List<TimerEntity>> = dao.observeAll()

    suspend fun seedPresetsIfEmpty() {
        if (dao.presetCount() > 0) return
        listOf(1, 3, 5, 10, 15, 30, 60).forEachIndexed { i, min ->
            dao.insert(TimerEntity(label = if (min == 60) "1 hour" else "$min min", durationMs = min * 60_000L, isPreset = true, sortOrder = i))
        }
    }

    suspend fun create(label: String, durationMs: Long, repeatTotal: Int = 1, soundId: String = "builtin:digital",
                       vibrate: Boolean = true, preset: Boolean = false): Long {
        if (durationMs < 1_000L) throw InvalidTimerException("Duration must be at least 1 second")
        if (durationMs > MAX_DURATION_MS) throw InvalidTimerException("Duration must be under 100 hours")
        if (repeatTotal < 0 || repeatTotal > 999) throw InvalidTimerException("Repeat count must be 0-999")
        return dao.insert(TimerEntity(label = label.trim().take(60), durationMs = durationMs, repeatTotal = repeatTotal,
            soundId = soundId, vibrate = vibrate, isPreset = preset))
    }

    /** Presets are templates: starting one creates a fresh running timer. */
    suspend fun startFromPreset(presetId: Long): Long? {
        val p = dao.get(presetId) ?: return null
        val id = create(p.label, p.durationMs, p.repeatTotal, p.soundId, p.vibrate)
        start(id)
        return id
    }

    suspend fun start(id: Long) {
        val t = dao.get(id) ?: return
        val updated = t.with(TimerMath.start(t.snapshot(), time.nowMs())).copy(cyclesDone = 0)
        dao.update(updated); arm(updated)
        refresher.request()
    }

    suspend fun pause(id: Long) {
        mutate(id) { TimerMath.pause(it, time.nowMs()) }
        scheduler.cancelTimer(id)
    }

    suspend fun resume(id: Long) { mutate(id) { TimerMath.resume(it, time.nowMs()) }?.let(::arm) }

    suspend fun restart(id: Long) = start(id)

    suspend fun cancel(id: Long) {
        scheduler.cancelTimer(id)
        dao.get(id)?.let { dao.update(it.with(TimerMath.cancel(it.snapshot())).copy(cyclesDone = 0)) }
        refresher.request()
    }
    suspend fun delete(id: Long) { scheduler.cancelTimer(id); dao.delete(id); refresher.request() }

    /** AlarmManager fired. Handles completion and the repeat/interval chain. */
    suspend fun onFired(id: Long): FiredTimer? {
        val t = dao.get(id) ?: return null
        if (t.status != TimerStatus.RUNNING.name) return null // cancelled/paused after the alarm was queued
        val done = t.cyclesDone + 1
        val repeat = t.repeatTotal == 0 || done < t.repeatTotal
        if (repeat) {
            val next = TimerMath.start(t.snapshot(), time.nowMs())
            val updated = t.with(next).copy(cyclesDone = done)
            dao.update(updated); arm(updated)
        } else {
            dao.update(t.with(TimerMath.settle(t.snapshot(), Long.MAX_VALUE)).copy(cyclesDone = done))
        }
        refresher.request()
        return FiredTimer(t, repeat)
    }

    /** Boot / time change: re-arm running timers; finish any whose end time has passed. */
    suspend fun restoreAll(): List<TimerEntity> {
        val finished = ArrayList<TimerEntity>()
        for (t in dao.running()) {
            if (t.endsAtEpochMs <= time.nowMs()) finished += t else arm(t)
        }
        return finished
    }

    private suspend fun mutate(id: Long, f: (TimerSnapshot) -> TimerSnapshot): TimerEntity? {
        val t = dao.get(id) ?: return null
        val updated = t.with(f(t.snapshot()))
        dao.update(updated)
        refresher.request()
        return updated
    }

    private fun arm(t: TimerEntity) {
        if (t.status == TimerStatus.RUNNING.name) scheduler.scheduleTimer(t.id, t.endsAtEpochMs)
    }

    companion object { const val MAX_DURATION_MS = 100L * 3600 * 1000 - 1 }
}

// ------------------------------------------------------------------------------------------ stopwatch

data class StopwatchState(val session: StopwatchSessionEntity, val laps: List<LapRecord>) {
    val running: Boolean get() = session.running
    fun elapsedMs(nowElapsedRealtime: Long, nowWallMs: Long): Long = StopwatchMath.elapsedMs(
        session.accumulatedMs, session.running, session.startedElapsedRealtime, nowElapsedRealtime,
        session.startedWallMs, nowWallMs,
    )
}

@Singleton
class StopwatchRepository @Inject constructor(
    private val dao: StopwatchDao,
    private val time: TimeProvider,
    private val mono: MonotonicClock,
    private val refresher: WidgetRefresher,
) {
    val state: Flow<StopwatchState> = combine(dao.observeSession(), dao.observeLaps()) { s, l ->
        StopwatchState(s ?: StopwatchSessionEntity(), l.map { LapRecord(it.lapIndex, it.lapMs, it.splitMs) })
    }

    fun monotonicNow(): Long = mono.elapsedRealtimeMs()
    fun wallNow(): Long = time.nowMs()

    private suspend fun session() = dao.session() ?: StopwatchSessionEntity().also { dao.upsertSession(it) }

    private suspend fun elapsed(s: StopwatchSessionEntity) = StopwatchMath.elapsedMs(
        s.accumulatedMs, s.running, s.startedElapsedRealtime, mono.elapsedRealtimeMs(), s.startedWallMs, time.nowMs())

    suspend fun start() {
        val s = session(); if (s.running) return
        dao.upsertSession(s.copy(running = true, startedElapsedRealtime = mono.elapsedRealtimeMs(), startedWallMs = time.nowMs()))
        refresher.request()
    }

    suspend fun pause() {
        val s = session(); if (!s.running) return
        dao.upsertSession(s.copy(running = false, accumulatedMs = elapsed(s), startedElapsedRealtime = 0, startedWallMs = 0))
        refresher.request()
    }

    suspend fun reset() { dao.clearLaps(); dao.upsertSession(StopwatchSessionEntity()); refresher.request() }

    suspend fun lap() {
        val s = session()
        val total = elapsed(s)
        if (!s.running && total == 0L) return
        val prev = dao.laps().map { LapRecord(it.lapIndex, it.lapMs, it.splitMs) }
        val lap = StopwatchMath.nextLap(prev, total)
        dao.insertLap(StopwatchLapEntity(lapIndex = lap.index, lapMs = lap.lapMs, splitMs = lap.splitMs))
        refresher.request()
    }
}
