package com.patronhubdevs.modernclock

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.data.prefs.AppSettings
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.AlarmRepository
import com.patronhubdevs.modernclock.ui.AppNav
import com.patronhubdevs.modernclock.ui.theme.ModernClockTheme
import com.patronhubdevs.modernclock.widget.WidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    private val alarms: AlarmRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val ctx: android.content.Context,
) : ViewModel() {
    val settings: StateFlow<AppSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** User-initiated foreground open: heal alarm schedules (safe: has a grace window against live firing) and refresh widgets. */
    fun onForeground() = viewModelScope.launch { alarms.restoreAll(); WidgetUpdater.refreshAll(ctx) }
    fun markOnboarded() = viewModelScope.launch { settingsRepo.update { it.copy(onboardingDone = true) } }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var route by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        route = intent?.getStringExtra(EXTRA_ROUTE)
        setContent {
            val vm: MainViewModel = hiltViewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val s = settings ?: AppSettings()
            ModernClockTheme(s.themeMode, s.dynamicColor) {
                Surface(Modifier.fillMaxSize()) {
                    if (settings != null) {
                        // Ask for notifications once, right after the first launch, with context given by the Alarm screen banners.
                        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.markOnboarded() }
                        androidx.compose.runtime.LaunchedEffect(s.onboardingDone) {
                            if (!s.onboardingDone) {
                                if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.markOnboarded()
                            }
                        }
                        androidx.compose.runtime.LaunchedEffect(Unit) { vm.onForeground() }
                        AppNav(startRoute = route, onRouteConsumed = { route = null })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route = intent.getStringExtra(EXTRA_ROUTE)
    }

    companion object { const val EXTRA_ROUTE = "route" }
}
