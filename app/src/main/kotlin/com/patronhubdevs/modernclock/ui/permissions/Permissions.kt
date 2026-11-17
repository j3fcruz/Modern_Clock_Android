package com.patronhubdevs.modernclock.ui.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.patronhubdevs.modernclock.ui.components.NoticeBanner
import com.patronhubdevs.modernclock.ui.theme.Dimens

/** Snapshot of every runtime capability the app relies on. Re-read whenever the app returns to the foreground. */
data class PermissionStatus(
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val fullScreen: Boolean,
    val batteryUnrestricted: Boolean,
) {
    val allGood get() = notifications && exactAlarms && fullScreen
}

object PermissionChecks {
    fun read(ctx: Context): PermissionStatus {
        val notif = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val exact = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        val fs = Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        val battery = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
        return PermissionStatus(notif, exact, fs, battery)
    }

    fun notificationSettings(ctx: Context) = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)

    fun exactAlarmSettings(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")) else appDetails(ctx)

    fun fullScreenSettings(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")) else appDetails(ctx)

    /** Opens the system list of battery-optimization exemptions (we never request the exemption silently). */
    fun batterySettings() = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    fun appDetails(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
}

@Composable
fun rememberPermissionStatus(): PermissionStatus {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    @Suppress("UNUSED_EXPRESSION") tick
    return remember(tick) { PermissionChecks.read(ctx) }
}

/**
 * Explains each missing capability in plain words and offers the exact recovery path. Nothing here
 * promises to bypass silent mode or Do Not Disturb: alarms use the alarm audio stream and follow the
 * user's DND / alarm-volume configuration.
 */
@Composable
fun PermissionBanners(modifier: Modifier = Modifier, includeBattery: Boolean = false) {
    val ctx = LocalContext.current
    val status = rememberPermissionStatus()
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { /* status re-read on resume */ }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
        if (!status.notifications) NoticeBanner(
            "Notifications are off. Alarms will still sound, but you won't see the alarm screen, snooze/dismiss buttons or missed-alarm alerts.",
            "Allow",
        ) {
            if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            else ctx.startActivity(PermissionChecks.notificationSettings(ctx))
        }
        if (!status.exactAlarms) NoticeBanner(
            "Exact alarms are not allowed. Timers may fire a little late until you allow \"Alarms & reminders\".",
            "Open settings",
        ) { ctx.startActivity(PermissionChecks.exactAlarmSettings(ctx)) }
        if (!status.fullScreen) NoticeBanner(
            "Full-screen alarm display is blocked, so the alarm screen may not appear over the lock screen.",
            "Open settings",
        ) { ctx.startActivity(PermissionChecks.fullScreenSettings(ctx)) }
        if (includeBattery && !status.batteryUnrestricted) NoticeBanner(
            "Battery optimization is on. Alarms are delivered by the system and keep working, but some manufacturers restrict apps aggressively; exempting this app avoids surprises.",
            "Review",
        ) { ctx.startActivity(PermissionChecks.batterySettings()) }
    }
}
