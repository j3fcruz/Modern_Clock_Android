package com.patronhubdevs.modernclock.ui.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.modernclock.data.repo.HistoryEvent
import com.patronhubdevs.modernclock.ui.components.EmptyState
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.theme.Dimens
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onBack: () -> Unit, vm: AlarmListViewModel = hiltViewModel()) {
    val history by vm.history.collectAsStateWithLifecycle()
    val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Alarm history") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { if (history.isNotEmpty()) IconButton(onClick = vm::clearHistory) { Icon(Icons.Default.DeleteSweep, "Clear history") } },
        )
    }) { pad ->
        if (history.isEmpty()) EmptyState(Icons.Default.History, "Nothing yet", "Rung, snoozed, dismissed and missed alarms show up here.", Modifier.padding(pad))
        else LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            items(history, key = { it.id }) { h ->
                SectionCard {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxSize()) {
                        Column {
                            Text(h.labelSnapshot.ifBlank { "Alarm" }, style = MaterialTheme.typography.titleMedium)
                            Text("Scheduled ${fmt.format(Date(h.scheduledAtEpochMs))}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            h.event.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge,
                            color = if (h.event == HistoryEvent.MISSED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}
