package com.patronhubdevs.modernclock.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.AlarmRepository
import com.patronhubdevs.modernclock.data.repo.StopwatchRepository
import com.patronhubdevs.modernclock.data.repo.TimerRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Handles the quick-action buttons on the stopwatch / timer / quick-alarm widgets. Not exported. */
@AndroidEntryPoint
class WidgetActionReceiver : BroadcastReceiver() {
    @Inject lateinit var stopwatch: StopwatchRepository
    @Inject lateinit var timers: TimerRepository
    @Inject lateinit var alarms: AlarmRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var refresher: WidgetRefresher

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (action) {
                    SW_TOGGLE -> if (stopwatch.state.first().running) stopwatch.pause() else stopwatch.start()
                    SW_LAP -> stopwatch.lap()
                    SW_RESET -> stopwatch.reset()
                    TIMER_START -> if (minutes in 1..600) {
                        val tid = timers.create("", minutes * 60_000L, 1, settings.current().timerSoundId)
                        timers.start(tid)
                    }
                    TIMER_PAUSE -> timers.pause(id)
                    TIMER_RESUME -> timers.resume(id)
                    TIMER_RESTART -> timers.restart(id)
                    TIMER_CANCEL -> timers.cancel(id)
                    QUICK_ALARM -> if (minutes in 1..720) alarms.createQuick(minutes)
                }
                refresher.request()
            } catch (e: Exception) {
                Log.e("WidgetAction", "Action $action failed", e)
            } finally { pending.finish() }
        }
    }

    companion object {
        const val SW_TOGGLE = "com.patronhubdevs.modernclock.widget.SW_TOGGLE"
        const val SW_LAP = "com.patronhubdevs.modernclock.widget.SW_LAP"
        const val SW_RESET = "com.patronhubdevs.modernclock.widget.SW_RESET"
        const val TIMER_START = "com.patronhubdevs.modernclock.widget.TIMER_START"
        const val TIMER_PAUSE = "com.patronhubdevs.modernclock.widget.TIMER_PAUSE"
        const val TIMER_RESUME = "com.patronhubdevs.modernclock.widget.TIMER_RESUME"
        const val TIMER_RESTART = "com.patronhubdevs.modernclock.widget.TIMER_RESTART"
        const val TIMER_CANCEL = "com.patronhubdevs.modernclock.widget.TIMER_CANCEL"
        const val QUICK_ALARM = "com.patronhubdevs.modernclock.widget.QUICK_ALARM"
        const val EXTRA_ID = "id"
        const val EXTRA_MINUTES = "minutes"
    }
}
