package com.patronhubdevs.modernclock.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.patronhubdevs.modernclock.MainActivity
import com.patronhubdevs.modernclock.core.time.ClockFormat
import com.patronhubdevs.modernclock.data.db.AlarmEntity
import kotlinx.coroutines.flow.first
import java.time.ZoneId

private fun Context.openAlarms() = actionStartActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "alarm").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))

/**
 * Shows the next enabled alarm (absolute day + time, so it never goes stale between refreshes) and opens the
 * Alarm tab on tap. Redrawn through [WidgetRefresher] whenever any alarm changes.
 */
class NextAlarmWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ep = context.widgetEntryPoint()
        val next = ep.alarms().observeNext().first()
        val use24 = ep.settings().current().use24Hour
        provideContent { GlanceTheme { NextAlarmContent(context, next, use24) } }
    }
}

@Composable
private fun NextAlarmContent(context: Context, next: AlarmEntity?, use24: Boolean) {
    val trigger = next?.nextTriggerEpochMs
    Row(
        GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(GlanceTheme.colors.widgetBackground).padding(12.dp).clickable(context.openAlarms()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(GlanceModifier.defaultWeightCompat()) {
            Text("Next alarm", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
            if (next == null || trigger == null) {
                Text("None", style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold))
            } else {
                Text(ClockFormat.alarmWhen(trigger, ZoneId.systemDefault(), use24), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold))
                if (next.label.isNotBlank()) Text(next.label, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
            }
        }
    }
}

private fun GlanceModifier.defaultWeightCompat(): GlanceModifier = this.fillMaxWidth()

val MinutesKey = ActionParameters.Key<Int>("minutes")

/** One-tap alarms: +5 / +15 / +30 / +60 minutes from now. Creates a normal one-time alarm you can edit in the app. */
class QuickAlarmWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 40.dp), DpSize(180.dp, 110.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme { QuickAlarmContent(context) } }
    }
}

@Composable
private fun QuickAlarmContent(context: Context) {
    Column(GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(GlanceTheme.colors.widgetBackground).padding(10.dp)) {
        Text("Quick alarm", modifier = GlanceModifier.clickable(context.openAlarms()), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(4.dp))
        Row(GlanceModifier.fillMaxWidth().padding(top = 6.dp)) {
            listOf(5, 15, 30, 60).forEach { m ->
                Button(text = if (m == 60) "1h" else "${m}m", onClick = actionRunCallback<QuickAlarmCallback>(actionParametersOf(MinutesKey to m)), modifier = GlanceModifier.padding(end = 4.dp))
            }
        }
    }
}

class QuickAlarmCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val minutes = parameters[MinutesKey] ?: return
        val ep = context.widgetEntryPoint()
        ep.alarms().createQuick(minutes)
        WidgetUpdater.refreshAll(context)
    }
}

class NextAlarmWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = NextAlarmWidget() }
class QuickAlarmWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = QuickAlarmWidget() }
