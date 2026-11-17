package com.patronhubdevs.modernclock.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

/** Immutable snapshot of every user setting that is not a theme/alarm/timer record. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val use24Hour: Boolean = true,
    val showSeconds: Boolean = true,
    val showDate: Boolean = true,
    val showWeekNumber: Boolean = false,
    /** 1..100, or -1 to leave the system brightness alone. Applied only while bedside mode is open. */
    val bedsideBrightnessPercent: Int = 20,
    val burnInProtection: Boolean = true,
    val confirmDisableRecurring: Boolean = true,
    val defaultSnoozeMinutes: Int = 9,
    val defaultMaxSnoozes: Int = 3,
    /** Ringing stops by itself after this many minutes and the alarm is recorded as missed. */
    val autoSilenceMinutes: Int = 10,
    val timerSoundId: String = "builtin:digital",
    /** Route alarm audio through the alarm stream (independent of media volume). */
    val onboardingDone: Boolean = false,
)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val store: DataStore<Preferences> get() = context.settingsStore

    val settings: Flow<AppSettings> = store.data.map { p ->
        val d = AppSettings()
        AppSettings(
            themeMode = p[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            dynamicColor = p[DYNAMIC] ?: d.dynamicColor,
            use24Hour = p[H24] ?: d.use24Hour,
            showSeconds = p[SECONDS] ?: d.showSeconds,
            showDate = p[DATE] ?: d.showDate,
            showWeekNumber = p[WEEK] ?: d.showWeekNumber,
            bedsideBrightnessPercent = p[BRIGHT] ?: d.bedsideBrightnessPercent,
            burnInProtection = p[BURNIN] ?: d.burnInProtection,
            confirmDisableRecurring = p[CONFIRM] ?: d.confirmDisableRecurring,
            defaultSnoozeMinutes = p[SNOOZE] ?: d.defaultSnoozeMinutes,
            defaultMaxSnoozes = p[MAXSNOOZE] ?: d.defaultMaxSnoozes,
            autoSilenceMinutes = p[SILENCE] ?: d.autoSilenceMinutes,
            timerSoundId = p[TIMERSOUND] ?: d.timerSoundId,
            onboardingDone = p[ONBOARD] ?: d.onboardingDone,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val new = transform(current())
        store.edit { p ->
            p[THEME] = new.themeMode.name
            p[DYNAMIC] = new.dynamicColor
            p[H24] = new.use24Hour
            p[SECONDS] = new.showSeconds
            p[DATE] = new.showDate
            p[WEEK] = new.showWeekNumber
            p[BRIGHT] = new.bedsideBrightnessPercent.coerceIn(-1, 100)
            p[BURNIN] = new.burnInProtection
            p[CONFIRM] = new.confirmDisableRecurring
            p[SNOOZE] = new.defaultSnoozeMinutes.coerceIn(1, 60)
            p[MAXSNOOZE] = new.defaultMaxSnoozes.coerceIn(-1, 20)
            p[SILENCE] = new.autoSilenceMinutes.coerceIn(1, 60)
            p[TIMERSOUND] = new.timerSoundId
            p[ONBOARD] = new.onboardingDone
        }
    }

    suspend fun resetToDefaults() = update { AppSettings(onboardingDone = it.onboardingDone) }

    private companion object {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val H24 = booleanPreferencesKey("use_24h")
        val SECONDS = booleanPreferencesKey("show_seconds")
        val DATE = booleanPreferencesKey("show_date")
        val WEEK = booleanPreferencesKey("show_week")
        val BRIGHT = intPreferencesKey("bedside_brightness")
        val BURNIN = booleanPreferencesKey("burn_in")
        val CONFIRM = booleanPreferencesKey("confirm_disable_recurring")
        val SNOOZE = intPreferencesKey("default_snooze")
        val MAXSNOOZE = intPreferencesKey("default_max_snoozes")
        val SILENCE = intPreferencesKey("auto_silence")
        val TIMERSOUND = stringPreferencesKey("timer_sound")
        val ONBOARD = booleanPreferencesKey("onboarding_done")
    }
}
