package com.patronhubdevs.modernclock.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.patronhubdevs.modernclock.ui.alarm.AlarmEditScreen
import com.patronhubdevs.modernclock.ui.alarm.AlarmListScreen
import com.patronhubdevs.modernclock.ui.alarm.HistoryScreen
import com.patronhubdevs.modernclock.ui.clock.BedsideScreen
import com.patronhubdevs.modernclock.ui.clock.ClockScreen
import com.patronhubdevs.modernclock.ui.customization.StudioScreen
import com.patronhubdevs.modernclock.ui.settings.AboutScreen
import com.patronhubdevs.modernclock.ui.settings.SettingsScreen
import com.patronhubdevs.modernclock.ui.stopwatch.StopwatchScreen
import com.patronhubdevs.modernclock.ui.timer.TimerScreen
import com.patronhubdevs.modernclock.ui.worldclock.WorldClockScreen

object Routes {
    const val CLOCK = "clock"; const val ALARM = "alarm"; const val WORLD = "world"; const val STOPWATCH = "stopwatch"
    const val TIMER = "timer"; const val SETTINGS = "settings"; const val STUDIO = "studio"; const val BEDSIDE = "bedside"
    const val HISTORY = "alarm/history"; const val EDIT = "alarm/edit/{id}"; const val ABOUT = "settings/about"
    fun edit(id: Long) = "alarm/edit/$id"
}

private data class TopLevel(val route: String, val label: String, val icon: ImageVector)
private val TopLevels = listOf(
    TopLevel(Routes.CLOCK, "Clock", Icons.Default.AccessTime),
    TopLevel(Routes.ALARM, "Alarm", Icons.Default.Alarm),
    TopLevel(Routes.WORLD, "World", Icons.Default.Public),
    TopLevel(Routes.STOPWATCH, "Stopwatch", Icons.Default.Timer),
    TopLevel(Routes.TIMER, "Timer", Icons.Default.HourglassBottom),
    TopLevel(Routes.SETTINGS, "Settings", Icons.Default.Settings),
)

@Composable
fun AppNav(startRoute: String?, onRouteConsumed: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val showChrome = TopLevels.any { t -> dest?.hierarchy?.any { it.route == t.route } == true }
    val wide = LocalConfiguration.current.screenWidthDp >= 600

    LaunchedEffect(startRoute) {
        if (startRoute != null && TopLevels.any { it.route == startRoute }) { nav.navigate(startRoute) { launchSingleTop = true }; onRouteConsumed() }
    }
    fun go(route: String) = nav.navigate(route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }

    Row(Modifier.fillMaxSize()) {
        if (wide && showChrome) NavigationRail {
            TopLevels.forEach { t ->
                NavigationRailItem(dest?.hierarchy?.any { it.route == t.route } == true, { go(t.route) }, { Icon(t.icon, null) }, label = { Text(t.label) })
            }
        }
        Scaffold(
            Modifier.weight(1f),
            bottomBar = {
                if (!wide && showChrome) NavigationBar {
                    TopLevels.forEach { t ->
                        NavigationBarItem(dest?.hierarchy?.any { it.route == t.route } == true, { go(t.route) }, { Icon(t.icon, t.label) }, label = { Text(t.label, maxLines = 1) }, alwaysShowLabel = false)
                    }
                }
            },
        ) { pad ->
            NavHost(nav, startDestination = Routes.CLOCK, modifier = Modifier.padding(if (showChrome) pad else androidx.compose.foundation.layout.PaddingValues())) {
                composable(Routes.CLOCK) { ClockScreen({ nav.navigate(Routes.BEDSIDE) }, { nav.navigate(Routes.STUDIO) }, { go(Routes.ALARM) }) }
                composable(Routes.ALARM) { AlarmListScreen({ id -> nav.navigate(Routes.edit(id)) }, { nav.navigate(Routes.HISTORY) }) }
                composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { AlarmEditScreen({ nav.popBackStack() }) }
                composable(Routes.HISTORY) { HistoryScreen({ nav.popBackStack() }) }
                composable(Routes.WORLD) { WorldClockScreen() }
                composable(Routes.STOPWATCH) { StopwatchScreen() }
                composable(Routes.TIMER) { TimerScreen() }
                composable(Routes.SETTINGS) { SettingsScreen({ nav.navigate(Routes.ABOUT) }) }
                composable(Routes.ABOUT) { AboutScreen({ nav.popBackStack() }) }
                composable(Routes.STUDIO) { StudioScreen({ nav.popBackStack() }) }
                composable(Routes.BEDSIDE) { BedsideScreen({ nav.popBackStack() }) }
            }
        }
    }
}
