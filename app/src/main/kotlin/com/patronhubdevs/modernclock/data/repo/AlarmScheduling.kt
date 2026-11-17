package com.patronhubdevs.modernclock.data.repo

/** Abstraction over AlarmManager so the repository is testable and the platform code stays in one class. */
interface AlarmScheduling {
    /** True when exact scheduling for timers is allowed (always true on API < 31 and with USE_EXACT_ALARM). */
    fun canScheduleExact(): Boolean

    /** User-visible alarm-clock event (AlarmManager.setAlarmClock). */
    fun scheduleAlarm(alarmId: Long, triggerAtMs: Long)
    fun cancelAlarm(alarmId: Long)

    /** Timer completion. */
    fun scheduleTimer(timerId: Long, triggerAtMs: Long)
    fun cancelTimer(timerId: Long)
}
