package com.patronhubdevs.modernclock.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.patronhubdevs.modernclock.core.audio.BuiltInSound
import com.patronhubdevs.modernclock.core.audio.VibrationPattern
import com.patronhubdevs.modernclock.core.time.SnoozeCalculator
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.AlarmRepository
import com.patronhubdevs.modernclock.data.repo.FiredAlarm
import com.patronhubdevs.modernclock.data.repo.ResolvedSound
import com.patronhubdevs.modernclock.data.repo.SoundRepository
import com.patronhubdevs.modernclock.data.repo.TimerRepository
import com.patronhubdevs.modernclock.ui.ring.RingActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground service (type mediaPlayback) that owns audio + vibration while an alarm or timer rings.
 * It exists only for the duration of the ring: started by [AlarmReceiver] when AlarmManager fires,
 * stopped on snooze/dismiss/timeout. No continuous background service is ever running.
 *
 * Only one thing rings at a time. If a second alarm fires while one is ringing, the first is
 * recorded as MISSED and the new one takes over.
 */
@AndroidEntryPoint
class RingService : Service() {
    @Inject lateinit var alarms: AlarmRepository
    @Inject lateinit var timers: TimerRepository
    @Inject lateinit var sounds: SoundRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var notifications: NotificationHelper
    @Inject lateinit var ringState: RingStateHolder

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: AlarmPlayer
    private lateinit var vibration: VibrationController
    private var wakeLock: PowerManager.WakeLock? = null
    private var timeoutJob: Job? = null
    private var current: FiredAlarm? = null
    private var ringingTimer = false

    override fun onCreate() {
        super.onCreate()
        player = AlarmPlayer(this, scope)
        vibration = VibrationController(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(AlarmManagerScheduler.EXTRA_ID, -1L) ?: -1L
        when (intent?.action) {
            ACTION_START_ALARM -> startForegroundNow().also { scope.launch { startAlarm(id) } }
            ACTION_START_TIMER -> startForegroundNow().also { scope.launch { startTimer(id) } }
            ACTION_SNOOZE -> scope.launch { snooze() }
            ACTION_DISMISS -> scope.launch { dismiss(intent.getBooleanExtra(EXTRA_CHALLENGE_PASSED, false)) }
            ACTION_STOP_TIMER -> shutDown()
            ACTION_RESTART_TIMER -> scope.launch { timers.restart(id); shutDown() }
            else -> { stopSelf(startId); return START_NOT_STICKY }
        }
        // If the OS kills the process while ringing, redeliver the start intent so the alarm rings again.
        return START_REDELIVER_INTENT
    }

    private fun startForegroundNow() {
        val n = notifications.placeholder()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            startForeground(NotificationHelper.ONGOING_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NotificationHelper.ONGOING_ID, n)
    }

    // ------------------------------------------------------------------------------ alarm

    private suspend fun startAlarm(id: Long) {
        current?.let { prev -> alarms.onMissed(prev); current = null } // a newer alarm pre-empts the one still ringing
        stopOutputs()
        val fired = alarms.onFired(id)
        if (fired == null) { shutDown(); return }
        current = fired; ringingTimer = false
        val a = fired.alarm
        val s = settings.current()
        acquireWakeLock((s.autoSilenceMinutes + 1) * 60_000L)

        val canSnooze = SnoozeCalculator.canSnooze(a.snoozeCount, a.maxSnoozes)
        val noChallenge = a.challenge == "NONE"
        val notification = notifications.alarmRinging(a.id, a.label, canSnooze, noChallenge, a.snoozeMinutes)
        getSystemService(android.app.NotificationManager::class.java).notify(NotificationHelper.ONGOING_ID, notification)

        var fellBack = false
        val resolved = sounds.resolve(a.soundId)
        val source = when (resolved) {
            is ResolvedSound.BuiltIn -> { fellBack = resolved.fellBack; PlaybackSource.LocalFile(sounds.builtInFile(resolved.sound)) }
            is ResolvedSound.Custom -> PlaybackSource.ContentUri(resolved.uri)
        }
        ringState.set(RingUiState(a.id, a.label, a.description, fired.scheduledAtMs, a.challenge, a.qrPayload,
            a.snoozeCount, a.maxSnoozes, a.snoozeMinutes, canSnooze, fellBack))

        val fadeMs = if (a.gradualVolume) a.fadeInSeconds * 1000L else 0L
        player.play(source, a.volumePercent / 100f, fadeMs, loop = true) {
            // Custom file failed to decode at playback time: never ring silently.
            scope.launch { player.play(PlaybackSource.LocalFile(sounds.builtInFile(BuiltInSound.DEFAULT)), a.volumePercent / 100f, 0L) }
            ringState.set(ringState.state.value?.copy(soundFellBack = true))
        }
        if (a.vibrate) vibration.start(VibrationPattern.fromKey(a.vibrationPattern), a.vibrationEscalation)

        launchRingScreenFallback()
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(s.autoSilenceMinutes * 60_000L)
            current?.let { alarms.onMissed(it); notifications.postMissed(it.alarm.id, it.alarm.label, it.scheduledAtMs) }
            current = null
            shutDown()
        }
    }

    /**
     * Normal path is the notification's full-screen intent. If the system will not show it
     * (notifications denied, full-screen intent revoked on API 34+), try a direct launch, which Android
     * allows right after an alarm-clock broadcast; if that is blocked too, the audible alarm and the
     * persistent notification (when permitted) are still there.
     */
    private fun launchRingScreenFallback() {
        if (notifications.notificationsAllowed() && notifications.fullScreenAllowed()) return
        try {
            startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        } catch (e: Exception) { Log.w(TAG, "Direct ring-screen launch blocked", e) }
    }

    private suspend fun snooze() {
        val f = current ?: return
        if (alarms.snooze(f) != null) { current = null; shutDown() }
    }

    private suspend fun dismiss(challengePassed: Boolean) {
        val f = current ?: run { shutDown(); return }
        // Defence in depth: a challenge alarm may only be dismissed by the ring screen after solving it.
        if (f.alarm.challenge != "NONE" && !challengePassed) return
        alarms.onDismissed(f); current = null; shutDown()
    }

    // ------------------------------------------------------------------------------ timer

    private suspend fun startTimer(id: Long) {
        stopOutputs()
        val fired = timers.onFired(id)
        if (fired == null) { shutDown(); return }
        ringingTimer = true
        val t = fired.timer
        acquireWakeLock(70_000L)
        getSystemService(android.app.NotificationManager::class.java)
            .notify(NotificationHelper.ONGOING_ID, notifications.timerFinished(t.id, t.label))
        val resolved = sounds.resolve(t.soundId)
        val source = when (resolved) {
            is ResolvedSound.BuiltIn -> PlaybackSource.LocalFile(sounds.builtInFile(resolved.sound))
            is ResolvedSound.Custom -> PlaybackSource.ContentUri(resolved.uri)
        }
        player.play(source, 0.85f, 0L, loop = !fired.repeating) {
            scope.launch { player.play(PlaybackSource.LocalFile(sounds.builtInFile(BuiltInSound.DIGITAL)), 0.85f, 0L) }
        }
        if (t.vibrate) vibration.start(VibrationPattern.PULSE, false)
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            // Interval cycles beep briefly and let the next cycle run; the final completion rings for up to a minute.
            delay(if (fired.repeating) 4_000L else 60_000L)
            shutDown()
        }
    }

    // ------------------------------------------------------------------------------ plumbing

    private fun acquireWakeLock(timeoutMs: Long) {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ModernClock:ring").apply { acquire(timeoutMs) } // always bounded
    }

    private fun stopOutputs() {
        timeoutJob?.cancel(); timeoutJob = null
        player.stop(); vibration.stop()
    }

    private fun shutDown() {
        stopOutputs()
        wakeLock?.let { if (it.isHeld) it.release() }; wakeLock = null
        ringState.set(null); current = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopOutputs()
        wakeLock?.let { if (it.isHeld) it.release() }
        ringState.set(null)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "RingService"
        const val ACTION_START_ALARM = "com.patronhubdevs.modernclock.RING_START_ALARM"
        const val ACTION_START_TIMER = "com.patronhubdevs.modernclock.RING_START_TIMER"
        const val ACTION_SNOOZE = "com.patronhubdevs.modernclock.RING_SNOOZE"
        const val ACTION_DISMISS = "com.patronhubdevs.modernclock.RING_DISMISS"
        const val ACTION_STOP_TIMER = "com.patronhubdevs.modernclock.RING_STOP_TIMER"
        const val ACTION_RESTART_TIMER = "com.patronhubdevs.modernclock.RING_RESTART_TIMER"
        const val EXTRA_CHALLENGE_PASSED = "challenge_passed"

        fun start(context: Context, action: String, id: Long) {
            val i = Intent(context, RingService::class.java).setAction(action).putExtra(AlarmManagerScheduler.EXTRA_ID, id)
            androidx.core.content.ContextCompat.startForegroundService(context, i)
        }

        /** Used by the ring screen: the service is already running so a plain startService is enough. */
        fun send(context: Context, action: String, passed: Boolean = false) {
            context.startService(Intent(context, RingService::class.java).setAction(action).putExtra(EXTRA_CHALLENGE_PASSED, passed))
        }
    }
}
