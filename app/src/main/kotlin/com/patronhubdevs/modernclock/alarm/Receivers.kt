package com.patronhubdevs.modernclock.alarm

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.patronhubdevs.modernclock.data.repo.AlarmRepository
import com.patronhubdevs.modernclock.data.repo.TimerRepository
import com.patronhubdevs.modernclock.widget.WidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.TimeZone
import javax.inject.Inject

/**
 * Receives the AlarmManager fire. Deliberately tiny and DI-free: all it does is hand off to the
 * foreground service. (Starting an FGS from the broadcast of an exact alarm / alarm clock is allowed
 * by the platform's background-start exemptions.)
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmManagerScheduler.EXTRA_ID, -1L)
        if (id < 0) return
        val action = when (intent.action) {
            AlarmManagerScheduler.ACTION_ALARM_FIRE -> RingService.ACTION_START_ALARM
            AlarmManagerScheduler.ACTION_TIMER_FIRE -> RingService.ACTION_START_TIMER
            else -> return
        }
        try {
            RingService.start(context, action, id)
        } catch (e: Exception) {
            // ForegroundServiceStartNotAllowedException etc. Make sure the user still gets *something*.
            Log.e("AlarmReceiver", "Could not start RingService", e)
            val helper = NotificationHelper(context)
            helper.ensureChannels()
            if (action == RingService.ACTION_START_ALARM) helper.postMissed(id, "", System.currentTimeMillis())
            else helper.postTimerDone(id, "")
        }
    }
}

/**
 * Restores everything AlarmManager forgets or that may now be wrong:
 *  - BOOT_COMPLETED: AlarmManager entries are lost at reboot.
 *  - MY_PACKAGE_REPLACED: entries are lost on app update.
 *  - TIMEZONE_CHANGED / TIME_SET: wall-clock alarms must be recomputed for the new zone/time.
 *  - SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED: re-arm timers with the right API once granted.
 * Work runs under goAsync() so the process is not killed mid-restore.
 */
@AndroidEntryPoint
class RestoreReceiver : BroadcastReceiver() {
    @Inject lateinit var alarms: AlarmRepository
    @Inject lateinit var timers: TimerRepository
    @Inject lateinit var notifications: NotificationHelper

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_TIMEZONE_CHANGED) TimeZone.setDefault(null) // drop the JVM's cached zone
        val boot = action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                notifications.ensureChannels()
                val overdue = alarms.restoreAll(ringOverdue = action == Intent.ACTION_BOOT_COMPLETED)
                overdue.forEach { id ->
                    try {
                        RingService.start(context, RingService.ACTION_START_ALARM, id)
                    } catch (e: Exception) {
                        // Android 15+ forbids starting a mediaPlayback FGS from BOOT_COMPLETED. Be honest: record + notify as missed.
                        Log.w("RestoreReceiver", "Cannot ring overdue alarm $id at boot", e)
                        alarms.onFired(id)?.let { f ->
                            alarms.onMissed(f)
                            notifications.postMissed(id, f.alarm.label, f.scheduledAtMs)
                        }
                    }
                }
                // Timers whose end passed while the device was off/unreachable: notify, don't blast audio after the fact.
                timers.restoreAll().forEach { t ->
                    timers.onFired(t.id)
                    notifications.postTimerDone(t.id, t.label)
                }
                WidgetUpdater.refreshAll(context)
            } catch (e: Exception) {
                Log.e("RestoreReceiver", "Restore failed for $action", e)
            } finally {
                pending.finish()
            }
        }
    }
}
