package com.patronhubdevs.modernclock.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.BuildConfig
import com.patronhubdevs.modernclock.core.about.AboutConfig
import com.patronhubdevs.modernclock.data.prefs.AppSettings
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.prefs.ThemeMode
import com.patronhubdevs.modernclock.ui.components.ChoiceChips
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.components.SliderRow
import com.patronhubdevs.modernclock.ui.components.SwitchRow
import com.patronhubdevs.modernclock.ui.permissions.PermissionBanners
import com.patronhubdevs.modernclock.ui.permissions.PermissionChecks
import com.patronhubdevs.modernclock.ui.permissions.rememberPermissionStatus
import com.patronhubdevs.modernclock.ui.theme.Dimens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repo: SettingsRepository) : ViewModel() {
    val settings: StateFlow<AppSettings> = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    fun update(t: (AppSettings) -> AppSettings) = viewModelScope.launch { repo.update(t) }
    fun reset() = viewModelScope.launch { repo.resetToDefaults() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onOpenAbout: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val perms = rememberPermissionStatus()
    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.md)) {
            SectionCard(title = "Appearance") {
                ChoiceChips(ThemeMode.entries, s.themeMode, { if (it == ThemeMode.AMOLED) "AMOLED black" else it.name.lowercase().replaceFirstChar(Char::uppercase) }, { m -> vm.update { it.copy(themeMode = m) } })
                SwitchRow("Dynamic color", s.dynamicColor, { v -> vm.update { it.copy(dynamicColor = v) } }, supporting = "Use wallpaper colors (Android 12+)")
            }
            SectionCard(title = "Clock") {
                SwitchRow("24-hour format", s.use24Hour, { v -> vm.update { it.copy(use24Hour = v) } })
                SwitchRow("Show seconds", s.showSeconds, { v -> vm.update { it.copy(showSeconds = v) } })
                SwitchRow("Show date", s.showDate, { v -> vm.update { it.copy(showDate = v) } })
                SwitchRow("Show week number", s.showWeekNumber, { v -> vm.update { it.copy(showWeekNumber = v) } })
            }
            SectionCard(title = "Bedside mode") {
                SliderRow("Screen brightness", s.bedsideBrightnessPercent.coerceAtLeast(1).toFloat(), 1f..100f, if (s.bedsideBrightnessPercent < 0) "System" else "${s.bedsideBrightnessPercent}%", { v -> vm.update { it.copy(bedsideBrightnessPercent = v.toInt()) } })
                SwitchRow("Use system brightness", s.bedsideBrightnessPercent < 0, { v -> vm.update { it.copy(bedsideBrightnessPercent = if (v) -1 else 20) } })
                SwitchRow("Burn-in protection", s.burnInProtection, { v -> vm.update { it.copy(burnInProtection = v) } }, supporting = "Slowly shifts and dims the clock")
            }
            SectionCard(title = "Alarm defaults") {
                SliderRow("Snooze length", s.defaultSnoozeMinutes.toFloat(), 1f..30f, "${s.defaultSnoozeMinutes} min", { v -> vm.update { it.copy(defaultSnoozeMinutes = v.toInt()) } })
                SliderRow("Stop ringing after", s.autoSilenceMinutes.toFloat(), 1f..30f, "${s.autoSilenceMinutes} min", { v -> vm.update { it.copy(autoSilenceMinutes = v.toInt()) } })
                SwitchRow("Confirm before turning off a repeating alarm", s.confirmDisableRecurring, { v -> vm.update { it.copy(confirmDisableRecurring = v) } })
            }
            SectionCard(title = "Permissions & reliability") {
                Text("Notifications: ${if (perms.notifications) "allowed" else "off"}\nExact alarms: ${if (perms.exactAlarms) "allowed" else "off"}\nFull-screen alarm: ${if (perms.fullScreen) "allowed" else "off"}\nBattery optimization: ${if (perms.batteryUnrestricted) "exempt" else "on"}",
                    style = MaterialTheme.typography.bodyMedium)
                PermissionBanners(includeBattery = true)
                OutlinedButton(onClick = { ctx.startActivity(PermissionChecks.appDetails(ctx)) }, Modifier.fillMaxWidth()) { Text("Open app settings") }
                Text("Alarms use the system alarm clock and the alarm volume. They respect silent mode and Do Not Disturb unless you allow alarms through in system settings. If the device is powered off at alarm time, the alarm is shown as missed after start-up.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard(title = "Widgets") {
                Text("Home-screen widgets refresh on the minute using the system's own clock views and on events such as reboot, time-zone or time changes. Android may delay refreshes in battery saver; data shown (next alarm, timers) updates immediately when you change it in the app.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = vm::reset, Modifier.fillMaxWidth()) { Text("Reset settings to defaults") }
            SectionCard(title = "About") {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.bigTouch).clickable(role = Role.Button, onClickLabel = "Open About", onClick = onOpenAbout),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("About", style = MaterialTheme.typography.bodyLarge)
                        Text("Version ${BuildConfig.VERSION_NAME} · ${AboutConfig.PUBLISHER_NAME}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Works fully offline. No account, no ads, no analytics, no network permission. All data stays on this device. Built-in sounds are generated by the app itself.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
