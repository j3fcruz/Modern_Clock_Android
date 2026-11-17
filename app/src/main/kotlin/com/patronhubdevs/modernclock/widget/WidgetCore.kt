package com.patronhubdevs.modernclock.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import android.app.PendingIntent
import androidx.glance.appwidget.updateAll
import com.patronhubdevs.modernclock.MainActivity
import com.patronhubdevs.modernclock.R
import com.patronhubdevs.modernclock.core.widget.WidgetColors
import com.patronhubdevs.modernclock.core.widget.WidgetStyle
import com.patronhubdevs.modernclock.data.db.WidgetConfigDao
import com.patronhubdevs.modernclock.data.db.WidgetConfigurationEntity
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.AlarmRepository
import com.patronhubdevs.modernclock.data.repo.StopwatchRepository
import com.patronhubdevs.modernclock.data.repo.TimerRepository
import com.patronhubdevs.modernclock.data.db.WorldClockDao
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Hilt access for classes the framework instantiates (AppWidgetProvider, Glance callbacks). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun configDao(): WidgetConfigDao
    fun alarms(): AlarmRepository
    fun timers(): TimerRepository
    fun stopwatch(): StopwatchRepository
    fun worldClockDao(): WorldClockDao
    fun settings(): SettingsRepository
}

fun Context.widgetEntryPoint(): WidgetEntryPoint = EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/** Debounced "data changed, redraw the widgets" signal used by every repository. No polling, no service. */
@Singleton
class WidgetRefresher @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    @Synchronized fun request() {
        job?.cancel()
        job = scope.launch { delay(250); WidgetUpdater.refreshAll(ctx) }
    }
}

object WidgetUpdater {
    private val remoteViewsProviders: List<Class<out AppWidgetProvider>> = listOf(
        DigitalClockWidget::class.java, AnalogClockWidget::class.java, DateClockWidget::class.java, AmoledClockWidget::class.java,
        WorldClockWidget::class.java, StopwatchWidget::class.java, TimerWidget::class.java,
    )

    /** Asks every provider to redraw all of its instances. Safe to call with no widgets placed. */
    suspend fun refreshAll(ctx: Context) {
        val app = ctx.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        remoteViewsProviders.forEach { cls ->
            val ids = mgr.getAppWidgetIds(ComponentName(app, cls))
            if (ids.isNotEmpty()) app.sendBroadcast(Intent(app, cls).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
        runCatching { NextAlarmWidget().updateAll(app) }
        runCatching { QuickAlarmWidget().updateAll(app) }
    }

    fun refreshOne(ctx: Context, appWidgetId: Int) {
        val app = ctx.applicationContext
        val info = AppWidgetManager.getInstance(app).getAppWidgetInfo(appWidgetId) ?: return
        app.sendBroadcast(Intent().setComponent(info.provider).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(appWidgetId)))
    }
}

/** Opens the app on [route] when the widget is tapped. */
fun Context.openAppIntent(route: String, requestCode: Int): PendingIntent = PendingIntent.getActivity(
    this, requestCode, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

fun Context.isSystemDark(): Boolean = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** Paints the rounded background image: recolored with the widget color, or fully transparent. */
fun RemoteViews.applyBackground(colors: WidgetColors) {
    if (colors.transparentBackground) setInt(R.id.bg, "setImageAlpha", 0)
    else { setInt(R.id.bg, "setImageAlpha", 255); setInt(R.id.bg, "setColorFilter", colors.background) }
}

fun defaultConfig(id: Int, type: String) = WidgetConfigurationEntity(
    appWidgetId = id, widgetType = type,
    variant = if (type == WidgetTypes.AMOLED) "AMOLED" else "SYSTEM",
)

object WidgetTypes {
    const val DIGITAL = "DIGITAL"; const val ANALOG = "ANALOG"; const val DATE = "DATE"; const val AMOLED = "AMOLED"
    const val WORLD = "WORLD"; const val STOPWATCH = "STOPWATCH"; const val TIMER = "TIMER"
}

/**
 * Base for the RemoteViews widgets. These use the platform's self-updating TextClock / AnalogClock /
 * Chronometer views, so the clock face advances by itself with no polling, no service and no wake-ups
 * from us. We only rebuild when the user changes configuration, the widget is resized, or data changes.
 * Limitation (platform): TextClock/AnalogClock in a widget tick once per minute, so widgets have no seconds.
 */
abstract class RemoteViewsWidget(private val type: String) : AppWidgetProvider() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    protected abstract suspend fun build(ctx: Context, cfg: WidgetConfigurationEntity, widthDp: Int, heightDp: Int, colors: WidgetColors): RemoteViews

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) = async { ids.forEach { update(context, mgr, it) } }
    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) = async { update(context, mgr, id) }
    override fun onDeleted(context: Context, ids: IntArray) = async { ids.forEach { context.widgetEntryPoint().configDao().delete(it) } }

    private fun async(block: suspend () -> Unit) {
        val pending = goAsync()
        scope.launch { try { block() } finally { pending.finish() } }
    }

    private suspend fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val dao = ctx.widgetEntryPoint().configDao()
        val cfg = dao.get(id) ?: defaultConfig(id, type)
        val opts = mgr.getAppWidgetOptions(id)
        val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
        val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 55)
        val colors = WidgetStyle.resolve(cfg.variant, cfg.foregroundArgb, cfg.backgroundArgb, cfg.transparentBackground, ctx.isSystemDark())
        mgr.updateAppWidget(id, build(ctx, cfg, w, h, colors))
    }
}
