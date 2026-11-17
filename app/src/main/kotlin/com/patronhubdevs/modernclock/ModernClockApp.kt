package com.patronhubdevs.modernclock

import android.app.Application
import com.patronhubdevs.modernclock.alarm.NotificationHelper
import com.patronhubdevs.modernclock.data.repo.ThemeRepository
import com.patronhubdevs.modernclock.data.repo.TimerRepository
import com.patronhubdevs.modernclock.data.repo.WorldClockRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class ModernClockApp : Application() {
    @Inject lateinit var notifications: NotificationHelper
    @Inject lateinit var timers: TimerRepository
    @Inject lateinit var worldClocks: WorldClockRepository
    @Inject lateinit var themes: ThemeRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        notifications.ensureChannels()
        // First-run content only. NOTE: alarm recovery is intentionally NOT run here: this process may have
        // been started *by* an alarm broadcast and restoring now could race the ring service.
        appScope.launch {
            timers.seedPresetsIfEmpty()
            worldClocks.seedDefaultsIfEmpty()
            themes.seedPresetsIfEmpty()
        }
    }
}
