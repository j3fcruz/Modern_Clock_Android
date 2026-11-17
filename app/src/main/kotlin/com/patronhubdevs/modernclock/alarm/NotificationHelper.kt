package com.patronhubdevs.modernclock.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.patronhubdevs.modernclock.MainActivity
import com.patronhubdevs.modernclock.R
import com.patronhubdevs.modernclock.ui.ring.RingActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Channels and notification builders. Content that appears on a locked screen is generic
 * ("Alarm"); the user's label is only shown once the device is unlocked (VISIBILITY_PRIVATE +
 * public version).
 */
@Singleton
class NotificationHelper @Inject constructor(@ApplicationContext private val context: Context) {

    private val nm get() = context.getSystemService(NotificationManager::class.java)

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, context.getString(R.string.channel_alarm), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_alarm_desc)
            setSound(null, null); enableVibration(false) // audio + vibration are driven by RingService
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            setBypassDnd(false) // Do Not Disturb is respected unless the user allows alarms through
        })
        nm.createNotificationChannel(NotificationChannel(CH_TIMER, context.getString(R.string.channel_timer), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_timer_desc)
            setSound(null, null); enableVibration(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_MISSED, context.getString(R.string.channel_missed), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = context.getString(R.string.channel_missed_desc)
        })
    }

    fun notificationsAllowed(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** True when the system lets us show the full-screen alarm UI over the lock screen (API 34+ can revoke it). */
    fun fullScreenAllowed(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || nm.canUseFullScreenIntent()

    private fun ringIntent(): PendingIntent = PendingIntent.getActivity(
        context, 7001, Intent(context, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun serviceAction(action: String, id: Long, req: Int): PendingIntent = PendingIntent.getService(
        context, req, Intent(context, RingService::class.java).setAction(action).putExtra(AlarmManagerScheduler.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun alarmRinging(id: Long, label: String, canSnooze: Boolean, canDismissDirectly: Boolean, snoozeMinutes: Int): Notification {
        val b = NotificationCompat.Builder(context, CH_ALARM)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(label.ifBlank { context.getString(R.string.alarm) })
            .setContentText(context.getString(R.string.alarm_ringing))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(context, CH_ALARM).setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.alarm)).build())
            .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true)
            .setContentIntent(ringIntent())
            .setFullScreenIntent(ringIntent(), true)
        if (canSnooze) b.addAction(0, context.getString(R.string.snooze_for, snoozeMinutes), serviceAction(RingService.ACTION_SNOOZE, id, 7002))
        // With a dismiss challenge the only way to dismiss is the ring screen, so the notification has no Dismiss button.
        if (canDismissDirectly) b.addAction(0, context.getString(R.string.dismiss), serviceAction(RingService.ACTION_DISMISS, id, 7003))
        return b.build()
    }

    fun timerFinished(id: Long, label: String): Notification = NotificationCompat.Builder(context, CH_TIMER)
        .setSmallIcon(R.drawable.ic_stat_alarm)
        .setContentTitle(context.getString(R.string.timer_finished))
        .setContentText(label.ifBlank { context.getString(R.string.timer) })
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(context, 7010, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "timer"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        .addAction(0, context.getString(R.string.stop), serviceAction(RingService.ACTION_STOP_TIMER, id, 7011))
        .addAction(0, context.getString(R.string.restart), serviceAction(RingService.ACTION_RESTART_TIMER, id, 7012))
        .build()

    fun postTimerDone(id: Long, label: String) = safeNotify(TIMER_DONE_BASE + id.toInt(), timerFinished(id, label))

    fun postMissed(alarmId: Long, label: String, scheduledAtMs: Long) {
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(scheduledAtMs))
        val n = NotificationCompat.Builder(context, CH_MISSED)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(context.getString(R.string.missed_alarm))
            .setContentText(label.ifBlank { context.getString(R.string.alarm) } + " · " + time)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 7020, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "alarm"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .build()
        safeNotify(MISSED_BASE + alarmId.toInt(), n)
    }

    /** Minimal placeholder so startForeground() is satisfied inside the 5-second window. */
    fun placeholder(): Notification = NotificationCompat.Builder(context, CH_ALARM)
        .setSmallIcon(R.drawable.ic_stat_alarm).setContentTitle(context.getString(R.string.alarm))
        .setCategory(NotificationCompat.CATEGORY_ALARM).setOngoing(true).build()

    fun cancel(id: Int) = NotificationManagerCompat.from(context).cancel(id)

    private fun safeNotify(id: Int, n: Notification) {
        if (!notificationsAllowed()) return
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (_: SecurityException) { /* permission revoked mid-call */ }
    }

    companion object {
        const val CH_ALARM = "alarm_ringing"
        const val CH_TIMER = "timer_ringing"
        const val CH_MISSED = "alarm_missed"
        const val ONGOING_ID = 4001
        private const val TIMER_DONE_BASE = 20_000
        private const val MISSED_BASE = 30_000
    }
}
