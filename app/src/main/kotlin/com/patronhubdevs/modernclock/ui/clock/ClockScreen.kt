package com.patronhubdevs.modernclock.ui.clock

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.modernclock.core.time.ClockFormat
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.components.SliderRow
import com.patronhubdevs.modernclock.ui.theme.Dimens
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ClockScreen(onOpenBedside: () -> Unit, onOpenStudio: () -> Unit, onOpenAlarms: () -> Unit, vm: ClockViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val next by vm.nextAlarm.collectAsStateWithLifecycle()
    val style = theme?.toStyle() ?: DefaultStyle
    val now by rememberNow(perFrame = style.isAnalog && settings.showSeconds)

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(Dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.md),
    ) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.cardRadius)).faceBackground(style).padding(vertical = Dimens.lg, horizontal = Dimens.md), contentAlignment = Alignment.Center) {
            ClockFace(style, now, settings.use24Hour, settings.showSeconds, Modifier.fillMaxWidth())
        }
        if (settings.showDate) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ClockFormat.fullDate(now), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                if (settings.showWeekNumber) Text("Week ${ClockFormat.weekNumber(now)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SectionCard(title = "Next alarm", modifier = Modifier.clickable(role = Role.Button, onClick = onOpenAlarms)) {
            val n = next
            val trigger = n?.nextTriggerEpochMs
            if (n == null || trigger == null) {
                Text("No upcoming alarms", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.md)) {
                    Icon(Icons.Default.Alarm, null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(ClockFormat.alarmWhen(trigger, ZoneId.systemDefault(), settings.use24Hour), style = MaterialTheme.typography.headlineMedium)
                        Text(
                            ClockFormat.untilText(now.toInstant(), Instant.ofEpochMilli(trigger)) + if (n.label.isNotBlank()) " · ${n.label}" else "",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            FilledTonalButton(onClick = onOpenBedside, modifier = Modifier.weight(1f).padding(vertical = 0.dp)) {
                Icon(Icons.Default.Bedtime, null); Text("  Bedside mode")
            }
            FilledTonalButton(onClick = onOpenStudio, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Palette, null); Text("  Customize")
            }
        }
    }
}

/**
 * Full-screen bedside clock: immersive, screen kept on, optional landscape lock, brightness override and
 * burn-in protection (the whole face drifts to a new random-looking offset every minute and the
 * content is dimmed). All window changes are restored on exit.
 */
@Composable
fun BedsideScreen(onExit: () -> Unit, vm: ClockViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val style = (theme?.toStyle() ?: DefaultStyle).let { if (it.background == "NONE") it.copy(bg = Color.Black) else it }
    val now by rememberNow(perFrame = false) // bedside favours battery: second hand ticks once per second
    val activity = LocalContext.current.findActivity()
    var landscapeLock by rememberSaveable { mutableStateOf(false) }
    var controls by rememberSaveable { mutableStateOf(true) }
    var shift by remember_shift()

    DisposableEffect(activity, settings.bedsideBrightnessPercent) {
        val w = activity?.window
        val oldBrightness = w?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (w != null) {
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val lp = w.attributes
            lp.screenBrightness = if (settings.bedsideBrightnessPercent in 1..100) settings.bedsideBrightnessPercent / 100f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            w.attributes = lp
            WindowCompat.getInsetsController(w, w.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (w != null) {
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val lp = w.attributes; lp.screenBrightness = oldBrightness; w.attributes = lp
                WindowCompat.getInsetsController(w, w.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    DisposableEffect(activity, landscapeLock) {
        val old = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = if (landscapeLock) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { activity?.requestedOrientation = old }
    }
    // Burn-in protection: pick a new drift offset each minute.
    LaunchedEffect(settings.burnInProtection, now.minute) {
        shift = if (settings.burnInProtection) ((now.minute * 37) % 41 - 20) to ((now.minute * 53) % 41 - 20) else 0 to 0
    }
    LaunchedEffect(controls) { if (controls) { delay(5_000); controls = false } }

    val dx by animateDpAsState(shift.first.dp, tween(2_000), label = "dx")
    val dy by animateDpAsState(shift.second.dp, tween(2_000), label = "dy")

    Box(Modifier.fillMaxSize().faceBackground(style).clickable(role = Role.Button) { controls = !controls }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.offset(dx, dy).alpha(if (settings.burnInProtection) 0.85f else 1f).padding(Dimens.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ClockFace(style, now, settings.use24Hour, settings.showSeconds, Modifier.fillMaxWidth(0.9f), smoothSeconds = false)
            if (settings.showDate) Text(ClockFormat.fullDate(now), color = style.fg.copy(alpha = 0.7f), style = MaterialTheme.typography.titleMedium)
        }
        AnimatedVisibility(controls, Modifier.align(Alignment.TopEnd)) {
            Column(Modifier.statusBarsPadding().padding(Dimens.md), horizontalAlignment = Alignment.End) {
                IconButton(onClick = onExit) { Icon(Icons.Default.Close, "Exit bedside mode", tint = style.fg) }
                IconButton(onClick = { landscapeLock = !landscapeLock }) {
                    Icon(Icons.Default.ScreenRotation, if (landscapeLock) "Unlock rotation" else "Lock to landscape", tint = if (landscapeLock) style.accent else style.fg)
                }
            }
        }
        AnimatedVisibility(controls, Modifier.align(Alignment.BottomCenter)) {
            SectionCard(Modifier.padding(Dimens.md).fillMaxWidth(0.8f)) {
                SliderRow(
                    "Brightness", settings.bedsideBrightnessPercent.coerceAtLeast(1).toFloat(), 1f..100f,
                    if (settings.bedsideBrightnessPercent < 0) "System" else "${settings.bedsideBrightnessPercent}%",
                    { v -> vm.update { it.copy(bedsideBrightnessPercent = v.toInt()) } },
                )
            }
        }
    }
}

@Composable
private fun remember_shift() = androidx.compose.runtime.remember { mutableStateOf(0 to 0) }
