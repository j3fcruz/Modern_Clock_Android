package com.patronhubdevs.modernclock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.patronhubdevs.modernclock.MainActivity
import com.patronhubdevs.modernclock.data.repo.AlarmScheduling
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AlarmManager-backed scheduler.
 *
 * - Alarms use [AlarmManager.setAlarmClock]: exempt from the SCHEDULE_EXACT_ALARM runtime grant,
 *   not deferred by Doze, and surfaced by the system as the "next alarm". WorkManager is NOT used
 *   for anything time-critical.
 * - Timers use setExactAndAllowWhileIdle when exact alarms are permitted, else setAndAllowWhileIdle
 *   (inexact, may be late). The manifest declares USE_EXACT_ALARM (API 33+) and
 *   SCHEDULE_EXACT_ALARM (API 31-32).
 * - PendingIntents are keyed by stable ids: alarm = id*2, timer = id*2+1, plus a unique data URI.
 */
@Singleton
class AlarmManagerScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : AlarmScheduling {

    private val am: AlarmManager get() = context.getSystemService(AlarmManager::class.java)

    override fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    override fun scheduleAlarm(alarmId: Long, triggerAtMs: Long) {
        val show = PendingIntent.getActivity(
            context, requestCode(alarmId, false),
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "alarm"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMs, show), firePendingIntent(alarmId, false))
        } catch (e: SecurityException) {
            // Should not happen for setAlarmClock; surface instead of swallowing silently.
            android.util.Log.e(TAG, "setAlarmClock rejected for alarm $alarmId", e)
        }
    }

    override fun cancelAlarm(alarmId: Long) {
        am.cancel(firePendingIntent(alarmId, false))
    }

    override fun scheduleTimer(timerId: Long, triggerAtMs: Long) {
        val pi = firePendingIntent(timerId, true)
        try {
            if (canScheduleExact()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    override fun cancelTimer(timerId: Long) {
        am.cancel(firePendingIntent(timerId, true))
    }

    private fun firePendingIntent(id: Long, timer: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = if (timer) ACTION_TIMER_FIRE else ACTION_ALARM_FIRE
            data = Uri.parse("modernclock://${if (timer) "timer" else "alarm"}/$id")
            putExtra(EXTRA_ID, id)
        }
        return PendingIntent.getBroadcast(
            context, requestCode(id, timer), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val TAG = "AlarmScheduler"
        const val ACTION_ALARM_FIRE = "com.patronhubdevs.modernclock.ALARM_FIRE"
        const val ACTION_TIMER_FIRE = "com.patronhubdevs.modernclock.TIMER_FIRE"
        const val EXTRA_ID = "id"

        fun requestCode(id: Long, timer: Boolean): Int = (id * 2 + if (timer) 1 else 0).toInt()
    }
}
