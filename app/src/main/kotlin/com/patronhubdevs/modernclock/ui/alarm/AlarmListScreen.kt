package com.patronhubdevs.modernclock.ui.alarm

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.modernclock.core.time.ClockFormat
import com.patronhubdevs.modernclock.core.time.DaysMask
import com.patronhubdevs.modernclock.data.db.AlarmEntity
import com.patronhubdevs.modernclock.ui.components.ConfirmDialog
import com.patronhubdevs.modernclock.ui.components.EmptyState
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.permissions.PermissionBanners
import com.patronhubdevs.modernclock.ui.theme.Dimens
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmListScreen(onEdit: (Long) -> Unit, onHistory: () -> Unit, vm: AlarmListViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDisable by remember { mutableStateOf<AlarmEntity?>(null) }
    var confirmDelete by remember { mutableStateOf<AlarmEntity?>(null) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Alarms") }, actions = { IconButton(onClick = onHistory) { Icon(Icons.Default.History, "Alarm history") } }) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { onEdit(0L) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New alarm") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            item { PermissionBanners() }
            if (state.loaded && state.alarms.isEmpty()) item { EmptyState(Icons.Default.Alarm, "No alarms yet", "Tap \"New alarm\" to create your first one.") }
            items(state.alarms, key = { it.id }) { a ->
                AlarmCard(
                    a, state.settings.use24Hour,
                    onToggle = { on -> if (!on && a.daysMask != 0 && state.settings.confirmDisableRecurring) confirmDisable = a else vm.setEnabled(a, on) },
                    onEdit = { onEdit(a.id) }, onDuplicate = { vm.duplicate(a) }, onSkip = { vm.skipNext(a) }, onDelete = { confirmDelete = a },
                )
            }
            item { Box(Modifier.padding(Dimens.xl * 2)) } // room under the FAB
        }
    }
    confirmDisable?.let { a ->
        ConfirmDialog("Turn off recurring alarm?", "\"${a.label.ifBlank { "This alarm" }}\" repeats ${DaysMask.summary(a.daysMask).lowercase()}. It won't ring again until you turn it back on.",
            "Turn off", { vm.setEnabled(a, false); confirmDisable = null }, { confirmDisable = null })
    }
    confirmDelete?.let { a ->
        ConfirmDialog("Delete alarm?", "This can't be undone.", "Delete", { vm.delete(a); confirmDelete = null }, { confirmDelete = null })
    }
}

@Composable
private fun AlarmCard(a: AlarmEntity, use24: Boolean, onToggle: (Boolean) -> Unit, onEdit: () -> Unit, onDuplicate: () -> Unit, onSkip: () -> Unit, onDelete: () -> Unit) {
    val parts = ClockFormat.hourMinute(a.hour, a.minute, use24)
    var menu by remember { mutableStateOf(false) }
    val descr = "Alarm ${parts.hours}:${parts.minutes} ${parts.amPm ?: ""}, ${DaysMask.summary(a.daysMask)}, ${if (a.enabled) "on" else "off"}"
    SectionCard(Modifier.clickable(role = Role.Button, onClick = onEdit).semantics { contentDescription = descr }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${parts.hours}:${parts.minutes}", style = MaterialTheme.typography.displayLarge.copy(fontSize = MaterialTheme.typography.displayLarge.fontSize * 0.7f),
                        color = if (a.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    parts.amPm?.let { Text(" $it", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = Dimens.sm)) }
                }
                Text(listOfNotNull(a.label.ifBlank { null }, DaysMask.summary(a.daysMask)).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val next = a.nextTriggerEpochMs
                if (a.enabled && next != null) Text(
                    ClockFormat.untilText(Instant.now(), Instant.ofEpochMilli(next)) + if (a.snoozedUntilEpochMs != null) " (snoozed)" else "",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary,
                )
            }
            Switch(checked = a.enabled, onCheckedChange = onToggle, modifier = Modifier.semantics { contentDescription = "Enable alarm" })
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More actions") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Edit") }, { menu = false; onEdit() }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                    DropdownMenuItem({ Text("Duplicate") }, { menu = false; onDuplicate() }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) })
                    if (a.enabled && a.nextTriggerEpochMs != null) DropdownMenuItem({ Text("Skip next occurrence") }, { menu = false; onSkip() }, leadingIcon = { Icon(Icons.Default.SkipNext, null) })
                    DropdownMenuItem({ Text("Delete") }, { menu = false; onDelete() }, leadingIcon = { Icon(Icons.Default.Delete, null) })
                }
            }
        }
    }
}
