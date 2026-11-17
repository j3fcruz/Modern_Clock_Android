package com.patronhubdevs.modernclock.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.patronhubdevs.modernclock.core.widget.WidgetOptions
import com.patronhubdevs.modernclock.core.widget.WidgetStyle
import com.patronhubdevs.modernclock.core.widget.WidgetVariant
import com.patronhubdevs.modernclock.data.db.WidgetConfigurationEntity
import com.patronhubdevs.modernclock.ui.components.ChoiceChips
import com.patronhubdevs.modernclock.ui.components.ColorSwatchRow
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.components.SwitchRow
import com.patronhubdevs.modernclock.ui.theme.Dimens
import com.patronhubdevs.modernclock.ui.theme.ModernClockTheme
import com.patronhubdevs.modernclock.data.prefs.ThemeMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Configuration screen shown when a clock-type widget is placed (and from "reconfigure" on Android 12+).
 * Result protocol: RESULT_CANCELED by default so backing out removes the widget; RESULT_OK + the widget
 * id once saved. The widget is redrawn immediately.
 */
@AndroidEntryPoint
class WidgetConfigActivity : ComponentActivity() {
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val type = typeFor(AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className)
        lifecycleScope.launch {
            val dao = widgetEntryPoint().configDao()
            val initial = dao.get(appWidgetId) ?: defaultConfig(appWidgetId, type)
            setContent {
                ModernClockTheme(ThemeMode.SYSTEM, dynamicColor = true) {
                    Surface(Modifier.fillMaxSize()) {
                        ConfigScreen(initial, type) { saved ->
                            lifecycleScope.launch {
                                dao.upsert(saved)
                                WidgetUpdater.refreshOne(this@WidgetConfigActivity, appWidgetId)
                                setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                                finish()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun typeFor(className: String?): String = when (className?.substringAfterLast('.')) {
        "AnalogClockWidget" -> WidgetTypes.ANALOG
        "DateClockWidget" -> WidgetTypes.DATE
        "AmoledClockWidget" -> WidgetTypes.AMOLED
        "WorldClockWidget" -> WidgetTypes.WORLD
        "StopwatchWidget" -> WidgetTypes.STOPWATCH
        "TimerWidget" -> WidgetTypes.TIMER
        else -> WidgetTypes.DIGITAL
    }
}

private val Palette = listOf(0xFFFFFFFFL, 0xFF000000L, 0xFF111827L, 0xFF1E293BL, 0xFFF8FAFCL, 0xFF7DD3FCL, 0xFF4ADE80L, 0xFFFACC15L, 0xFFFFB347L, 0xFFF43F5EL, 0xFFC084FCL)

@Composable
private fun ConfigScreen(initial: WidgetConfigurationEntity, type: String, onSave: (WidgetConfigurationEntity) -> Unit) {
    var cfg by remember { mutableStateOf(initial) }
    val opts = WidgetOptions.parse(cfg.extra)
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = WidgetStyle.resolve(cfg.variant, cfg.foregroundArgb, cfg.backgroundArgb, cfg.transparentBackground, systemDark)
    val clockType = type in listOf(WidgetTypes.DIGITAL, WidgetTypes.DATE, WidgetTypes.AMOLED)

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.md)) {
        Text("Widget settings", style = MaterialTheme.typography.headlineMedium)
        // Approximate live preview (the real widget is drawn by the launcher).
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if (colors.transparentBackground) Color.Gray.copy(alpha = 0.25f) else Color(colors.background)).padding(Dimens.lg), contentAlignment = Alignment.Center) {
            Text(if (cfg.hour24) "13:45" else "1:45", color = Color(colors.foreground), fontSize = 44.sp)
        }
        SectionCard(title = "Look") {
            if (type != WidgetTypes.AMOLED) {
                ChoiceChips(WidgetVariant.ALL, cfg.variant, { it.lowercase().replaceFirstChar(Char::uppercase) }, { cfg = cfg.copy(variant = it) })
                SwitchRow("Transparent background", cfg.transparentBackground, { cfg = cfg.copy(transparentBackground = it) }, supporting = "Text color follows the chosen variant")
            }
            if (cfg.variant == WidgetVariant.CUSTOM || type == WidgetTypes.AMOLED) {
                Text("Text color", style = MaterialTheme.typography.bodyLarge)
                ColorSwatchRow(Palette, cfg.foregroundArgb, { cfg = cfg.copy(foregroundArgb = it, variant = if (type == WidgetTypes.AMOLED) WidgetVariant.CUSTOM else cfg.variant) }, description = "Text color")
                if (type != WidgetTypes.AMOLED) {
                    Text("Background color", style = MaterialTheme.typography.bodyLarge)
                    ColorSwatchRow(Palette, cfg.backgroundArgb, { cfg = cfg.copy(backgroundArgb = it) }, description = "Background color")
                }
            }
        }
        if (type != WidgetTypes.STOPWATCH && type != WidgetTypes.TIMER) SectionCard(title = "Time") {
            SwitchRow("24-hour format", cfg.hour24, { cfg = cfg.copy(hour24 = it) })
            if (clockType) SwitchRow("Show date", opts.bool(WidgetOptions.DATE, true), { cfg = cfg.copy(extra = opts.withBool(WidgetOptions.DATE, it).serialize()) })
        }
        if (type == WidgetTypes.DIGITAL) SectionCard(title = "Typography") {
            ChoiceChips(listOf("SANS", "SERIF", "MONO", "CONDENSED"), cfg.fontKey.takeIf { it in listOf("SANS", "SERIF", "MONO", "CONDENSED") } ?: "SANS", { it.lowercase().replaceFirstChar(Char::uppercase) }, { cfg = cfg.copy(fontKey = it) })
        }
        if (type == WidgetTypes.ANALOG) SectionCard(title = "Design") {
            ChoiceChips(listOf("classic", "minimal", "bold"), opts.str(WidgetOptions.DESIGN, "classic"), { it.replaceFirstChar(Char::uppercase) }, { cfg = cfg.copy(extra = opts.with(WidgetOptions.DESIGN, it).serialize()) })
            Text("Analog hands move once a minute: Android widgets cannot animate a second hand.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = { onSave(cfg) }, Modifier.fillMaxWidth()) { Text("Save") }
    }
}

