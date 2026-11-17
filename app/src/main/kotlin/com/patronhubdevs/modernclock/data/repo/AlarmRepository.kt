package com.patronhubdevs.modernclock.data.repo

import android.database.sqlite.SQLiteConstraintException
import com.patronhubdevs.modernclock.core.time.AlarmRule
import com.patronhubdevs.modernclock.core.time.DaysMask
import com.patronhubdevs.modernclock.core.time.RecurrenceCalculator
import com.patronhubdevs.modernclock.core.time.SnoozeCalculator
import com.patronhubdevs.modernclock.core.time.TimeProvider
import com.patronhubdevs.modernclock.data.db.AlarmDao
import com.patronhubdevs.modernclock.data.db.AlarmEntity
import com.patronhubdevs.modernclock.data.db.AlarmHistoryDao
import com.patronhubdevs.modernclock.data.db.AlarmHistoryEntity
import com.patronhubdevs.modernclock.data.db.AlarmScheduleEntity
import com.patronhubdevs.modernclock.data.db.NO_DATE
import com.patronhubdevs.modernclock.widget.WidgetRefresher
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

class DuplicateAlarmException : Exception("An identical alarm already exists")
class InvalidAlarmException(message: String) : Exception(message)

/** An alarm that just fired, with the trigger time it was scheduled for (used for history). */
data class FiredAlarm(val alarm: AlarmEntity, val scheduledAtMs: Long)

object HistoryEvent {
    const val RANG = "RANG"
    const val SNOOZED = "SNOOZED"
    const val DISMISSED = "DISMISSED"
    const val MISSED = "MISSED"
    const val SKIPPED = "SKIPPED"
}

fun AlarmEntity.toRule(exceptionDays: Set<LocalDate> = emptySet()) = AlarmRule(
    hour = hour,
    minute = minute,
    daysOfWeek = DaysMask.toSet(daysMask),
    oneTimeDate = if (oneTimeEpochDay == NO_DATE) null else LocalDate.ofEpochDay(oneTimeEpochDay),
    exceptionDates = exceptionDays,
)

/**
 * Single source of truth for alarm state. Every mutation that can change *when* an alarm rings ends
 * in [reschedule], which recomputes the next trigger from the rule + current zone and (re)registers
 * the AlarmManager entry. That recompute-from-rule design is what makes reboot, time-zone change and
 * DST recovery trivial: nothing depends on a previously computed absolute time being still valid.
 */
@Singleton
class AlarmRepository @Inject constructor(
    private val dao: AlarmDao,
    private val history: AlarmHistoryDao,
    private val scheduler: AlarmScheduling,
    private val time: TimeProvider,
    private val refresher: WidgetRefresher,
) {
    fun observeAll(): Flow<List<AlarmEntity>> = dao.observeAll()
    fun observeNext(): Flow<AlarmEntity?> = dao.observeNext()
    fun observeHistory(): Flow<List<AlarmHistoryEntity>> = history.observeRecent()
    fun observeExceptions(alarmId: Long) = dao.observeExceptions(alarmId)
    suspend fun get(id: Long): AlarmEntity? = dao.get(id)
    suspend fun clearHistory() = history.clear()

    // ------------------------------------------------------------------ create / edit

    fun validate(a: AlarmEntity) {
        if (a.hour !in 0..23 || a.minute !in 0..59) throw InvalidAlarmException("Invalid time")
        if (a.label.length > 60) throw InvalidAlarmException("Label is too long (max 60)")
        if (a.description.length > 200) throw InvalidAlarmException("Description is too long (max 200)")
        if (a.volumePercent !in 0..100) throw InvalidAlarmException("Volume must be 0-100")
        if (a.snoozeMinutes !in SnoozeCalculator.MIN_MINUTES..SnoozeCalculator.MAX_MINUTES)
            throw InvalidAlarmException("Snooze must be 1-60 minutes")
        if (a.maxSnoozes < SnoozeCalculator.UNLIMITED) throw InvalidAlarmException("Invalid snooze limit")
        if (a.fadeInSeconds !in 0..120) throw InvalidAlarmException("Fade-in must be 0-120 seconds")
        if (a.challenge !in CHALLENGES) throw InvalidAlarmException("Unknown dismiss challenge")
        if (a.challenge == "QR" && a.qrPayload.isBlank()) throw InvalidAlarmException("Scan a QR code to use the QR challenge")
        if (a.daysMask !in 0..DaysMask.ALL) throw InvalidAlarmException("Invalid weekday selection")
    }

    /** Inserts or updates. Returns the alarm id. Throws [InvalidAlarmException] / [DuplicateAlarmException]. */
    suspend fun save(input: AlarmEntity): Long {
        validate(input)
        val normalized = input.copy(
            label = input.label.trim(),
            description = input.description.trim(),
            // A recurring alarm is never bound to one date.
            oneTimeEpochDay = if (input.daysMask != 0) NO_DATE else input.oneTimeEpochDay,
            // Editing resets any pending snooze.
            snoozedUntilEpochMs = null,
            snoozeCount = 0,
            createdAtEpochMs = if (input.createdAtEpochMs == 0L) time.nowMs() else input.createdAtEpochMs,
        )
        val id = try {
            if (normalized.id == 0L) {
                val rowId = dao.insertIgnore(normalized)
                if (rowId == -1L) throw DuplicateAlarmException()
                rowId
            } else {
                dao.update(normalized)
                normalized.id
            }
        } catch (e: SQLiteConstraintException) {
            throw DuplicateAlarmException()
        }
        reschedule(id)
        return id
    }

    suspend fun duplicate(id: Long): Long? {
        val src = dao.get(id) ?: return null
        val base = src.label.ifBlank { "Alarm" }
        for (n in 1..50) {
            val suffix = if (n == 1) " (copy)" else " (copy $n)"
            val copy = src.copy(
                id = 0, label = (base + suffix).take(60),
                nextTriggerEpochMs = null, snoozedUntilEpochMs = null, snoozeCount = 0,
                createdAtEpochMs = time.nowMs(),
            )
            val rowId = dao.insertIgnore(copy)
            if (rowId != -1L) {
                reschedule(rowId)
                return rowId
            }
        }
        throw DuplicateAlarmException()
    }

    suspend fun delete(id: Long) {
        scheduler.cancelAlarm(id)
        dao.delete(id)
        refresher.request()
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        dao.setEnabled(id, enabled)
        dao.get(id)?.let { dao.setSchedule(id, it.nextTriggerEpochMs, null, 0) }
        reschedule(id)
    }

    /**
     * Widget / shortcut helper: a one-time "Quick alarm" at least [minutes] from now (rounded up to the next
     * whole minute, since alarms have minute resolution). If an identical one already exists (e.g. a spent
     * quick alarm for the same clock time) it is switched back on instead of failing.
     */
    suspend fun createQuick(minutes: Int, snoozeMinutes: Int = 9, maxSnoozes: Int = 3): Long? {
        val target = time.now().plusSeconds(minutes.coerceIn(1, 720) * 60L).atZone(time.zone())
        val at = if (target.second > 0 || target.nano > 0) target.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1) else target
        val entity = AlarmEntity(hour = at.hour, minute = at.minute, label = QUICK_LABEL, snoozeMinutes = snoozeMinutes, maxSnoozes = maxSnoozes)
        return try {
            save(entity)
        } catch (e: DuplicateAlarmException) {
            dao.getAll().firstOrNull { it.hour == at.hour && it.minute == at.minute && it.daysMask == 0 && it.oneTimeEpochDay == NO_DATE && it.label == QUICK_LABEL }
                ?.also { setEnabled(it.id, true) }?.id
        }
    }

    // ------------------------------------------------------------------ exceptions / skip

    suspend fun addHoliday(alarmId: Long, date: LocalDate) {
        dao.addException(AlarmScheduleEntity(alarmId = alarmId, epochDay = date.toEpochDay(), kind = "HOLIDAY"))
        reschedule(alarmId)
    }

    suspend fun removeException(alarmId: Long, date: LocalDate) {
        dao.removeException(alarmId, date.toEpochDay())
        reschedule(alarmId)
    }

    /** Skips the next occurrence. If a snooze is pending, cancels the snooze instead. */
    suspend fun skipNext(id: Long): Boolean {
        val a = dao.get(id) ?: return false
        val next = a.nextTriggerEpochMs ?: return false
        if (!a.enabled) return false
        history.insert(event(a, next, HistoryEvent.SKIPPED))
        if (a.snoozedUntilEpochMs != null) {
            dao.setSchedule(id, null, null, 0)
        } else {
            val day = Instant.ofEpochMilli(next).atZone(time.zone()).toLocalDate()
            dao.addException(AlarmScheduleEntity(alarmId = id, epochDay = day.toEpochDay(), kind = "SKIP"))
        }
        reschedule(id)
        return true
    }

    // ------------------------------------------------------------------ ringing lifecycle

    /** Called by the receiver when AlarmManager fires. Returns null if the alarm is gone or disabled. */
    suspend fun onFired(id: Long): FiredAlarm? {
        val a = dao.get(id)
        if (a == null) { scheduler.cancelAlarm(id); return null }
        if (!a.enabled) return null
        val scheduled = a.nextTriggerEpochMs ?: time.nowMs()
        history.insert(event(a, scheduled, HistoryEvent.RANG))
        dao.setSchedule(id, null, null, a.snoozeCount)   // snooze (if any) has now fired
        if (a.daysMask != 0) reschedule(id)              // chain the next regular occurrence immediately
        return FiredAlarm(dao.get(id) ?: a, scheduled)
    }

    suspend fun snooze(fired: FiredAlarm): Instant? {
        val a = dao.get(fired.alarm.id) ?: return null
        if (!SnoozeCalculator.canSnooze(a.snoozeCount, a.maxSnoozes)) return null
        val at = SnoozeCalculator.nextSnoozeAt(time.now(), a.snoozeMinutes)
        dao.setSchedule(a.id, at.toEpochMilli(), at.toEpochMilli(), a.snoozeCount + 1)
        scheduler.scheduleAlarm(a.id, at.toEpochMilli())
        history.insert(event(a, fired.scheduledAtMs, HistoryEvent.SNOOZED))
        return at
    }

    suspend fun onDismissed(fired: FiredAlarm) = finish(fired, HistoryEvent.DISMISSED)

    /** Ringing timed out / was killed with no user action. */
    suspend fun onMissed(fired: FiredAlarm) = finish(fired, HistoryEvent.MISSED)

    private suspend fun finish(fired: FiredAlarm, ev: String) {
        val a = dao.get(fired.alarm.id) ?: return
        history.insert(event(a, fired.scheduledAtMs, ev))
        if (a.daysMask == 0) {
            dao.setEnabled(a.id, false)                  // one-time alarms switch themselves off
            dao.setSchedule(a.id, null, null, 0)
            scheduler.cancelAlarm(a.id)
        } else {
            dao.setSchedule(a.id, a.nextTriggerEpochMs, null, 0)
        }
    }

    // ------------------------------------------------------------------ scheduling

    private suspend fun computeNext(a: AlarmEntity, now: Instant): Instant? {
        if (!a.enabled) return null
        val snoozed = a.snoozedUntilEpochMs
        if (snoozed != null && snoozed > now.toEpochMilli()) return Instant.ofEpochMilli(snoozed)
        val exceptions = dao.exceptionDays(a.id).map { LocalDate.ofEpochDay(it) }.toSet()
        return RecurrenceCalculator.nextTrigger(a.toRule(exceptions), now, time.zone())
    }

    /** Recomputes and (re)registers the next trigger for one alarm. Idempotent. */
    suspend fun reschedule(id: Long) {
        val a = dao.get(id)
        if (a == null) { scheduler.cancelAlarm(id); return }
        val now = time.now()
        val next = computeNext(a, now)
        val keepSnooze = a.snoozedUntilEpochMs?.takeIf { next != null && it > now.toEpochMilli() }
        // snoozeCount is deliberately preserved: it spans one ringing session and is reset only by dismiss/missed/edit.
        dao.setSchedule(id, next?.toEpochMilli(), keepSnooze, a.snoozeCount)
        if (next == null) scheduler.cancelAlarm(id) else scheduler.scheduleAlarm(id, next.toEpochMilli())
        refresher.request()
    }

    /**
     * Recovery after boot / time-zone / time-set / package-replaced / app open.
     *
     * Alarms whose scheduled time passed more than [MISSED_GRACE_MS] ago with no history entry
     * (device off, force-stopped, clock moved forward) are recorded as MISSED. Alarms that are
     * overdue by less than the grace window are either about to fire (normal path: left untouched so
     * we never race the live broadcast) or, with [ringOverdue] (boot only, when AlarmManager lost the
     * entry), returned so the caller can ring them right away. Every other alarm is rescheduled from
     * its rule in the current zone.
     */
    suspend fun restoreAll(ringOverdue: Boolean = false): List<Long> {
        val now = time.nowMs()
        val toRing = ArrayList<Long>()
        for (a in dao.getAll()) {
            val scheduled = a.nextTriggerEpochMs
            if (a.enabled && scheduled != null && scheduled <= now) {
                val overdueBy = now - scheduled
                if (overdueBy < MISSED_GRACE_MS) {
                    if (ringOverdue) toRing += a.id
                    continue
                }
                if (history.countFor(a.id, scheduled) == 0) {
                    history.insert(event(a, scheduled, HistoryEvent.MISSED))
                    if (a.daysMask == 0) dao.setEnabled(a.id, false)
                    dao.setSchedule(a.id, null, null, 0)
                }
            }
            reschedule(a.id)
        }
        dao.pruneExceptionsBefore(Instant.ofEpochMilli(now).atZone(time.zone()).toLocalDate().toEpochDay() - 1)
        return toRing
    }

    private fun event(a: AlarmEntity, scheduled: Long, ev: String) = AlarmHistoryEntity(
        alarmId = a.id, labelSnapshot = a.label, scheduledAtEpochMs = scheduled,
        event = ev, eventAtEpochMs = time.nowMs(),
    )

    companion object {
        val CHALLENGES = setOf("NONE", "MATH", "TYPING", "QR")
        const val MISSED_GRACE_MS = 60_000L
        const val QUICK_LABEL = "Quick alarm"
    }
}
