package com.patronhubdevs.modernclock.ui.worldclock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.core.time.ClockFormat
import com.patronhubdevs.modernclock.core.time.WorldTime
import com.patronhubdevs.modernclock.core.time.ZoneCatalog
import com.patronhubdevs.modernclock.data.db.WorldClockEntity
import com.patronhubdevs.modernclock.data.prefs.AppSettings
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.WorldClockRepository
import com.patronhubdevs.modernclock.ui.clock.rememberNow
import com.patronhubdevs.modernclock.ui.components.EmptyState
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.theme.Dimens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class WorldClockViewModel @Inject constructor(private val repo: WorldClockRepository, settingsRepo: SettingsRepository) : ViewModel() {
    val clocks: StateFlow<List<WorldClockEntity>> = repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings: StateFlow<AppSettings> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    fun add(zoneId: String) = viewModelScope.launch { repo.add(zoneId) }
    fun remove(id: Long) = viewModelScope.launch { repo.remove(id) }
    fun favorite(c: WorldClockEntity) = viewModelScope.launch { repo.setFavorite(c.id, !c.favorite) }

    /** Moves within the visible list; the visible order is persisted in full. */
    fun move(list: List<WorldClockEntity>, index: Int, delta: Int) = viewModelScope.launch {
        val target = index + delta
        if (target !in list.indices || list[index].favorite != list[target].favorite) return@launch
        val ids = list.map { it.id }.toMutableList().also { java.util.Collections.swap(it, index, target) }
        repo.reorder(ids)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldClockScreen(vm: WorldClockViewModel = hiltViewModel()) {
    val clocks by vm.clocks.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val now by rememberNow()
    val home = ZoneId.systemDefault()
    var adding by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("World clock") }) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { adding = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add city") }) },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            item {
                SectionCard(title = "Local time") {
                    Text(ClockFormat.timeText(now, settings.use24Hour, settings.showSeconds), style = MaterialTheme.typography.headlineMedium)
                    Text("${home.id} · ${WorldTime.offsetLabel(home, now.toInstant())}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (clocks.isEmpty()) item { EmptyState(Icons.Default.Public, "No cities", "Add a city or time zone to compare times.") }
            items(clocks.size, key = { clocks[it].id }) { i ->
                val c = clocks[i]
                val zone = ZoneId.of(c.zoneId)
                val t = now.withZoneSameInstant(zone)
                val diff = WorldTime.dayDifference(home, zone, now.toInstant())
                val hours = WorldTime.hoursAhead(home, zone, now.toInstant())
                val hoursText = if (hours == 0.0) "Same time" else "%+.1f h".format(hours).replace(".0 h", " h")
                SectionCard(Modifier.semantics { contentDescription = "${c.displayName}, ${ClockFormat.timeText(t, settings.use24Hour, false)}, ${WorldTime.dayLabel(diff)}" }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (WorldTime.isDaytime(t)) Icons.Default.LightMode else Icons.Default.NightsStay, if (WorldTime.isDaytime(t)) "Daytime" else "Night", tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = Dimens.md)) {
                            Text(c.displayName, style = MaterialTheme.typography.titleMedium)
                            Text("${WorldTime.dayLabel(diff)} · $hoursText · ${WorldTime.offsetLabel(zone, now.toInstant())}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(ClockFormat.timeText(t, settings.use24Hour, settings.showSeconds), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { vm.move(clocks, i, -1) }, enabled = i > 0 && clocks[i - 1].favorite == c.favorite) { Icon(Icons.Default.ArrowUpward, "Move up") }
                        IconButton(onClick = { vm.move(clocks, i, 1) }, enabled = i < clocks.lastIndex && clocks[i + 1].favorite == c.favorite) { Icon(Icons.Default.ArrowDownward, "Move down") }
                        IconButton(onClick = { vm.favorite(c) }) { Icon(if (c.favorite) Icons.Default.Star else Icons.Default.StarBorder, if (c.favorite) "Remove from favorites" else "Add to favorites") }
                        IconButton(onClick = { vm.remove(c.id) }) { Icon(Icons.Default.Delete, "Remove ${c.displayName}") }
                    }
                }
            }
            item { androidx.compose.foundation.layout.Spacer(Modifier.padding(Dimens.xl * 2)) }
        }
    }
    if (adding) AddZoneDialog({ adding = false }) { vm.add(it); adding = false }
}

@Composable
private fun AddZoneDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val results = remember(query) { ZoneCatalog.search(query, 40) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Add city or time zone") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Search (e.g. Tokyo, UTC, Europe)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(results, key = { it.id }) { z ->
                        Column(Modifier.fillMaxWidth().heightIn(min = Dimens.bigTouch).clickable { onPick(z.id) }.padding(vertical = Dimens.sm), verticalArrangement = Arrangement.Center) {
                            Text(z.city, style = MaterialTheme.typography.bodyLarge)
                            Text("${z.region} · ${z.id}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (results.isEmpty()) item { Text("No matches", Modifier.padding(Dimens.md)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
