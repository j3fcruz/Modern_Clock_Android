package com.patronhubdevs.modernclock.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.patronhubdevs.modernclock.R
import com.patronhubdevs.modernclock.core.time.ClockFormat
import com.patronhubdevs.modernclock.core.time.StopwatchMath
import com.patronhubdevs.modernclock.core.time.TimerMath
import com.patronhubdevs.modernclock.core.time.TimerStatus
import com.patronhubdevs.modernclock.core.time.WorldTime
import com.patronhubdevs.modernclock.core.time.ZoneCatalog
import com.patronhubdevs.modernclock.core.widget.WidgetColors
import com.patronhubdevs.modernclock.core.widget.WidgetOptions
import com.patronhubdevs.modernclock.core.widget.WidgetStyle
import com.patronhubdevs.modernclock.data.db.WidgetConfigurationEntity
import com.patronhubdevs.modernclock.data.repo.snapshot
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId

/** TextClock picks 12h/24h from the system setting; set both formats so the app's own choice always wins. */
private fun RemoteViews.timeFormats(id: Int, hour24: Boolean) {
    val f = if (hour24) "HH:mm" else "h:mm"
    setCharSequence(id, "setFormat24Hour", f); setCharSequence(id, "setFormat12Hour", f)
}

/** 2x1 / 3x2 / 4x2: one layout, text scaled from the actual widget size. Font from the layout variant. */
class DigitalClockWidget : RemoteViewsWidget(WidgetTypes.DIGITAL) {
    override suspend fun build(ctx: Context, cfg: WidgetConfigurationEntity, widthDp: Int, heightDp: Int, colors: WidgetColors): RemoteViews {
        val opts = WidgetOptions.parse(cfg.extra)
        val showDate = opts.bool(WidgetOptions.DATE, true) && heightDp >= 70
        val layout = when (cfg.fontKey) { "SERIF" -> R.layout.widget_digital_serif; "MONO" -> R.layout.widget_digital_mono; "CONDENSED" -> R.layout.widget_digital_condensed; else -> R.layout.widget_digital_sans }
        val rv = RemoteViews(ctx.packageName, layout)
        rv.applyBackground(colors)
        rv.timeFormats(R.id.time, cfg.hour24)
        rv.setTextColor(R.id.time, colors.foreground); rv.setTextColor(R.id.date, colors.foreground)
        rv.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_SP, WidgetStyle.timeTextSizeSp(widthDp, heightDp, 5, showDate))
        rv.setTextViewTextSize(R.id.date, TypedValue.COMPLEX_UNIT_SP, (WidgetStyle.timeTextSizeSp(widthDp, heightDp, 5, true) * 0.36f).coerceIn(11f, 20f))
        rv.setViewVisibility(R.id.date, if (showDate) View.VISIBLE else View.GONE)
        rv.setOnClickPendingIntent(R.id.root, ctx.openAppIntent("clock", 100 + cfg.appWidgetId))
        return rv
    }
}

/** Three designs x light/dark ink. Hands are the platform AnalogClock hands: minute-resolution (platform limit). */
class AnalogClockWidget : RemoteViewsWidget(WidgetTypes.ANALOG) {
    override suspend fun build(ctx: Context, cfg: WidgetConfigurationEntity, widthDp: Int, heightDp: Int, colors: WidgetColors): RemoteViews {
        val design = WidgetOptions.parse(cfg.extra).str(WidgetOptions.DESIGN, "classic")
        val tone = if (colors.isDark) "dark" else "light"
        val layout = when ("${design}_$tone") {
            "minimal_dark" -> R.layout.widget_analog_minimal_dark; "minimal_light" -> R.layout.widget_analog_minimal_light
            "bold_dark" -> R.layout.widget_analog_bold_dark; "bold_light" -> R.layout.widget_analog_bold_light
            "classic_light" -> R.layout.widget_analog_classic_light; else -> R.layout.widget_analog_classic_dark
        }
        val rv = RemoteViews(ctx.packageName, layout)
        rv.applyBackground(colors)
        rv.setOnClickPendingIntent(R.id.root, ctx.openAppIntent("clock", 100 + cfg.appWidgetId))
        return rv
    }
}

class DateClockWidget : RemoteViewsWidget(WidgetTypes.DATE) {
    override suspend fun build(ctx: Context, cfg: WidgetConfigurationEntity, widthDp: Int, heightDp: Int, colors: WidgetColors): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_dateclock)
        rv.applyBackground(colors)
        rv.timeFormats(R.id.time, cfg.hour24)
        listOf(R.id.weekday, R.id.date, R.id.time).forEach { rv.setTextColor(it, colors.foreground) }
        val t = WidgetStyle.timeTextSizeSp(widthDp, heightDp, 5, true)
        rv.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_SP, t)
        rv.setTextViewTextSize(R.id.weekday, TypedValue.COMPLEX_UNIT_SP, (t * 0.5f).coerceIn(13f, 28f))
        rv.setTextViewTextSize(R.id.date, TypedValue.COMPLEX_UNIT_SP, (t * 0.36f).coerceIn(11f, 20f))
        rv.setOnClickPendingIntent(R.id.root, ctx.openAppIntent("clock", 100 + cfg.appWidgetId))
        return rv
    }
}

/** Pure-black layout (no background image) so OLED pixels are off; accent color applies to the date. */
class AmoledClockWidget : RemoteViewsWidget(WidgetTypes.AMOLED) {
    override suspend fun build(ctx: Context, cfg: WidgetConfigurationEntity, widthDp: Int, heightDp: Int, colors: WidgetColors): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_amoled)
        rv.timeFormats(R.id.time, cfg.hour24)
        val fg = if (cfg.variant == "CUSTOM") colors.foreground else 0xFFFFFFFF.toInt()
        rv.setTextColor(R.id.time, fg)
        rv.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_SP, WidgetStyle.timeTextSizeSp(widthDp, heightDp, 5, heightDp >= 70))
        rv.setViewVisibility(R.id.date, if (WidgetOptions.parse(cfg.extra).bool(WidgetOptions.DATE, true) && heightDp >= 70) View.VISIBLE else View.GONE)
        rv.setOnClickPendingIntent(R.id.root, ctx.openAppIntent("clock", 100 + cfg.appWidgetId))
        return rv
    }
}

/** Up to four cities (favorites first, in the app's order). Each row is a TextClock bound to its own zone, so it ticks by itself. */
class WorldClockWidget : RemoteViewsWidget(WidgetTypes.WORLD) {
    override suspend fun build(ctx: Context, cfg: WidgetConfigurationEntity, widthDp: Int, heightDp: Int, colors: WidgetColors): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_world)
        rv.applyBackground(colors)
        val clocks = ctx.widgetEntryPoint().worldClockDao().observeAll().first().take(4)
        val rows = listOf(Triple(R.id.row1, R.id.city1, R.id.time1), Triple(R.id.row2, R.id.city2, R.id.time2), Triple(R.id.row3, R.id.city3, R.id.time3), Triple(R.id.row4, R.id.city4, R.id.time4))
        val days = listOf(R.id.day1, R.id.day2, R.id.day3, R.id.day4)
        val home = ZoneId.systemDefault(); val now = Instant.now()
        rows.forEachIndexed { i, (row, city, time) ->
            val c = clocks.getOrNull(i)
            if (c == null) { rv.setViewVisibility(row, View.GONE); return@forEachIndexed }
            rv.setViewVisibility(row, View.VISIBLE)
            val zone = runCatching { ZoneId.of(c.zoneId) }.getOrDefault(ZoneId.of("UTC"))
            rv.setTextViewText(city, ZoneCatalog.entry(c.zoneId).city)
            val h = WorldTime.hoursAhead(home, zone, now)
            rv.setTextViewText(days[i], if (h == 0.0) "" else "%+.1f h".format(h).replace(".0 h", " h"))
            rv.setString(time, "setTimeZone", c.zoneId)
            val f = if (cfg.hour24) "HH:mm" else "h:mm a"
            rv.setCharSequence(time, "setFormat24Hour", f); rv.setCharSequence(time, "setFormat12Hour", f)
            listOf(city, days[i], time).forEach { rv.setTextColor(it, colors.foreground) }
        }
        if (clocks.isEmpty()) { rv.setViewVisibility(R.id.empty, View.VISIBLE); rv.setTextColor(R.id.empty, colors.foreground) } else rv.setViewVisibility(R.id.empty, View.GONE)
        rv.setOnClickPendingIntent(R.id.root, ctx.openAppIntent("world", 100 + cfg.appWidgetId))
        return rv
    }
}

private fun action(ctx: Context, action: String, req: Int, extras: Intent.() -> Unit = {}): PendingIntent = PendingIntent.getBroadcast(
    ctx, req, Intent(ctx, WidgetActionReceiver::class.java).setAction(action).apply(extras),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

/** Live stopwatch: a Chronometer while running (ticks in the launcher process), static text when paused. */
class StopwatchWidget : RemoteViewsWidget(WidgetTypes.STOPWATCH) {
    override suspend fun build(ctx: Context, cfg: WidgetConfigurationEntity, widthDp: Int, heightDp: Int, colors: WidgetColors): RemoteViews {
        val repo = ctx.widgetEntryPoint().stopwatch()
        val st = repo.state.first()
        val elapsed = st.elapsedMs(repo.monotonicNow(), repo.wallNow())
        val rv = RemoteViews(ctx.packageName, R.layout.widget_stopwatch)
        rv.applyBackground(colors)
        listOf(R.id.chrono, R.id.static_time, R.id.laps).forEach { rv.setTextColor(it, colors.foreground) }
        if (st.running) {
            rv.setViewVisibility(R.id.chrono, View.VISIBLE); rv.setViewVisibility(R.id.static_time, View.GONE)
            rv.setChronometer(R.id.chrono, SystemClock.elapsedRealtime() - elapsed, null, true)
        } else {
            rv.setViewVisibility(R.id.chrono, View.GONE); rv.setViewVisibility(R.id.static_time, View.VISIBLE)
            rv.setChronometer(R.id.chrono, SystemClock.elapsedRealtime(), null, false)
            rv.setTextViewText(R.id.static_time, StopwatchMath.format(elapsed, centis = true))
        }
        rv.setTextViewText(R.id.btn_toggle, if (st.running) "Pause" else if (elapsed > 0) "Resume" else "Start")
        rv.setTextViewText(R.id.laps, if (st.laps.isEmpty()) " " else "${st.laps.size} laps · last ${StopwatchMath.format(st.laps.last().lapMs, true)}")
        rv.setOnClickPendingIntent(R.id.btn_toggle, action(ctx, WidgetActionReceiver.SW_TOGGLE, 1))
        rv.setOnClickPendingIntent(R.id.btn_lap, action(ctx, WidgetActionReceiver.SW_LAP, 2))
        rv.setOnClickPendingIntent(R.id.btn_reset, action(ctx, WidgetActionReceiver.SW_RESET, 3))
        rv.setOnClickPendingIntent(R.id.content, ctx.openAppIntent("stopwatch", 100 + cfg.appWidgetId))
        return rv
    }
}

/** Shows the first active timer as a live countdown; with none active offers 5/10-minute quick starts. */
class TimerWidget : RemoteViewsWidget(WidgetTypes.TIMER) {
    override suspend fun build(ctx: Context, cfg: WidgetConfigurationEntity, widthDp: Int, heightDp: Int, colors: WidgetColors): RemoteViews {
        val timers = ctx.widgetEntryPoint().timers().observeAll().first().filter { !it.isPreset }
        val t = timers.firstOrNull { it.status == TimerStatus.RUNNING.name } ?: timers.firstOrNull { it.status == TimerStatus.PAUSED.name }
        val rv = RemoteViews(ctx.packageName, R.layout.widget_timer)
        rv.applyBackground(colors)
        listOf(R.id.chrono, R.id.static_time, R.id.label).forEach { rv.setTextColor(it, colors.foreground) }
        val nowMs = System.currentTimeMillis()
        when {
            t != null && t.status == TimerStatus.RUNNING.name -> {
                val remaining = TimerMath.remainingMs(t.snapshot(), nowMs)
                rv.setViewVisibility(R.id.chrono, View.VISIBLE); rv.setViewVisibility(R.id.static_time, View.GONE)
                rv.setChronometerCountDown(R.id.chrono, true)
                rv.setChronometer(R.id.chrono, SystemClock.elapsedRealtime() + remaining, null, true)
                rv.setTextViewText(R.id.label, t.label.ifBlank { "Timer" })
                rv.setTextViewText(R.id.btn_a, "Pause"); rv.setTextViewText(R.id.btn_b, "Restart"); rv.setTextViewText(R.id.btn_c, "Cancel")
                rv.setOnClickPendingIntent(R.id.btn_a, action(ctx, WidgetActionReceiver.TIMER_PAUSE, 11) { putExtra(WidgetActionReceiver.EXTRA_ID, t.id) })
                rv.setOnClickPendingIntent(R.id.btn_b, action(ctx, WidgetActionReceiver.TIMER_RESTART, 12) { putExtra(WidgetActionReceiver.EXTRA_ID, t.id) })
                rv.setOnClickPendingIntent(R.id.btn_c, action(ctx, WidgetActionReceiver.TIMER_CANCEL, 13) { putExtra(WidgetActionReceiver.EXTRA_ID, t.id) })
                rv.setViewVisibility(R.id.btn_c, View.VISIBLE)
            }
            t != null -> {
                rv.setViewVisibility(R.id.chrono, View.GONE); rv.setViewVisibility(R.id.static_time, View.VISIBLE)
                val (h, m, s) = TimerMath.hms(TimerMath.remainingMs(t.snapshot(), nowMs))
                rv.setTextViewText(R.id.static_time, if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s))
                rv.setTextViewText(R.id.label, (t.label.ifBlank { "Timer" }) + " (paused)")
                rv.setTextViewText(R.id.btn_a, "Resume"); rv.setTextViewText(R.id.btn_b, "Restart"); rv.setTextViewText(R.id.btn_c, "Cancel")
                rv.setOnClickPendingIntent(R.id.btn_a, action(ctx, WidgetActionReceiver.TIMER_RESUME, 14) { putExtra(WidgetActionReceiver.EXTRA_ID, t.id) })
                rv.setOnClickPendingIntent(R.id.btn_b, action(ctx, WidgetActionReceiver.TIMER_RESTART, 12) { putExtra(WidgetActionReceiver.EXTRA_ID, t.id) })
                rv.setOnClickPendingIntent(R.id.btn_c, action(ctx, WidgetActionReceiver.TIMER_CANCEL, 13) { putExtra(WidgetActionReceiver.EXTRA_ID, t.id) })
                rv.setViewVisibility(R.id.btn_c, View.VISIBLE)
            }
            else -> {
                rv.setViewVisibility(R.id.chrono, View.GONE); rv.setViewVisibility(R.id.static_time, View.VISIBLE)
                rv.setTextViewText(R.id.static_time, "--:--"); rv.setTextViewText(R.id.label, "No timer running")
                rv.setTextViewText(R.id.btn_a, "5 min"); rv.setTextViewText(R.id.btn_b, "10 min"); rv.setTextViewText(R.id.btn_c, "30 min")
                rv.setOnClickPendingIntent(R.id.btn_a, action(ctx, WidgetActionReceiver.TIMER_START, 15) { putExtra(WidgetActionReceiver.EXTRA_MINUTES, 5) })
                rv.setOnClickPendingIntent(R.id.btn_b, action(ctx, WidgetActionReceiver.TIMER_START, 16) { putExtra(WidgetActionReceiver.EXTRA_MINUTES, 10) })
                rv.setOnClickPendingIntent(R.id.btn_c, action(ctx, WidgetActionReceiver.TIMER_START, 17) { putExtra(WidgetActionReceiver.EXTRA_MINUTES, 30) })
                rv.setViewVisibility(R.id.btn_c, View.VISIBLE)
            }
        }
        rv.setOnClickPendingIntent(R.id.content, ctx.openAppIntent("timer", 100 + cfg.appWidgetId))
        return rv
    }
}
