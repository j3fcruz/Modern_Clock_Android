package com.patronhubdevs.modernclock.ui.timer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.core.time.TimerMath
import com.patronhubdevs.modernclock.core.time.TimerStatus
import com.patronhubdevs.modernclock.data.db.TimerEntity
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.InvalidTimerException
import com.patronhubdevs.modernclock.data.repo.TimerRepository
import com.patronhubdevs.modernclock.data.repo.snapshot
import com.patronhubdevs.modernclock.ui.clock.rememberNow
import com.patronhubdevs.modernclock.ui.components.ChoiceChips
import com.patronhubdevs.modernclock.ui.components.EmptyState
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.components.SwitchRow
import com.patronhubdevs.modernclock.ui.permissions.PermissionBanners
import com.patronhubdevs.modernclock.ui.sound.SoundPickerDialog
import com.patronhubdevs.modernclock.ui.theme.Dimens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TimerViewModel @Inject constructor(private val repo: TimerRepository, private val settings: SettingsRepository) : ViewModel() {
    val timers: StateFlow<List<TimerEntity>> = repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val error = MutableStateFlow<String?>(null)

    fun startPreset(p: TimerEntity) = viewModelScope.launch { repo.startFromPreset(p.id) }
    fun start(t: TimerEntity) = viewModelScope.launch { repo.start(t.id) }
    fun pause(t: TimerEntity) = viewModelScope.launch { repo.pause(t.id) }
    fun resume(t: TimerEntity) = viewModelScope.launch { repo.resume(t.id) }
    fun cancel(t: TimerEntity) = viewModelScope.launch { repo.cancel(t.id) }
    fun restart(t: TimerEntity) = viewModelScope.launch { repo.restart(t.id) }
    fun delete(t: TimerEntity) = viewModelScope.launch { repo.delete(t.id) }

    fun create(label: String, durationMs: Long, repeat: Int, soundId: String, vibrate: Boolean, startNow: Boolean, asPreset: Boolean, onDone: () -> Unit) = viewModelScope.launch {
        try {
            val id = repo.create(label, durationMs, repeat, soundId, vibrate, preset = asPreset)
            if (startNow && !asPreset) repo.start(id)
            error.value = null; onDone()
        } catch (e: InvalidTimerException) { error.value = e.message }
    }
    suspend fun defaultSound() = settings.current().timerSoundId
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerScreen(vm: TimerViewModel = hiltViewModel()) {
    val timers by vm.timers.collectAsStateWithLifecycle()
    val now by rememberNow()
    var creating by remember { mutableStateOf(false) }
    val presets = timers.filter { it.isPreset }
    val active = timers.filter { !it.isPreset }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Timers") }) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New timer") }) },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            item { PermissionBanners() }
            if (presets.isNotEmpty()) item {
                SectionCard(title = "Quick start") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                        items(presets, key = { it.id }) { p -> AssistChip(onClick = { vm.startPreset(p) }, label = { Text(p.label.ifBlank { fmt(p.durationMs) }) }, modifier = Modifier.padding(vertical = Dimens.xs)) }
                    }
                }
            }
            if (active.isEmpty()) item { EmptyState(Icons.Default.Timer, "No timers running", "Pick a quick-start preset or create a custom timer.") }
            items(active, key = { it.id }) { t ->
                val snap = t.snapshot()
                val remaining = TimerMath.remainingMs(snap, now.toInstant().toEpochMilli())
                val progress = if (t.durationMs > 0) 1f - remaining.toFloat() / t.durationMs else 0f
                SectionCard(Modifier.semantics { contentDescription = "Timer ${t.label}, ${fmt(remaining)} remaining" }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(fmt(remaining), style = MaterialTheme.typography.displayLarge.copy(fontSize = MaterialTheme.typography.displayLarge.fontSize * 0.6f))
                            Text(
                                listOfNotNull(t.label.ifBlank { null }, if (t.repeatTotal != 1) "cycle ${t.cyclesDone + 1}${if (t.repeatTotal == 0) "" else "/${t.repeatTotal}"}" else null, if (snap.status == TimerStatus.FINISHED) "Finished" else null).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when (snap.status) {
                            TimerStatus.RUNNING -> IconButton(onClick = { vm.pause(t) }) { Icon(Icons.Default.Pause, "Pause") }
                            TimerStatus.PAUSED -> IconButton(onClick = { vm.resume(t) }) { Icon(Icons.Default.PlayArrow, "Resume") }
                            TimerStatus.IDLE -> IconButton(onClick = { vm.start(t) }) { Icon(Icons.Default.PlayArrow, "Start") }
                            TimerStatus.FINISHED -> {}
                        }
                        IconButton(onClick = { vm.restart(t) }) { Icon(Icons.Default.Refresh, "Restart") }
                        if (snap.status == TimerStatus.RUNNING || snap.status == TimerStatus.PAUSED) IconButton(onClick = { vm.cancel(t) }) { Icon(Icons.Default.Close, "Cancel") }
                        else IconButton(onClick = { vm.delete(t) }) { Icon(Icons.Default.Delete, "Delete") }
                    }
                    LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                }
            }
            item { androidx.compose.foundation.layout.Spacer(Modifier.padding(Dimens.xl * 2)) }
        }
    }
    if (creating) NewTimerDialog(vm, onDismiss = { creating = false })
}

private fun fmt(ms: Long): String { val (h, m, s) = TimerMath.hms(ms); return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s) }

@Composable
private fun NewTimerDialog(vm: TimerViewModel, onDismiss: () -> Unit) {
    var h by remember { mutableStateOf("0") }; var m by remember { mutableStateOf("5") }; var s by remember { mutableStateOf("0") }
    var label by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf(1) }
    var vibrate by remember { mutableStateOf(true) }
    var sound by remember { mutableStateOf("builtin:digital") }
    var soundDialog by remember { mutableStateOf(false) }
    val error by vm.error.collectAsStateWithLifecycle()
    val total = ((h.toLongOrNull() ?: 0) * 3600 + (m.toLongOrNull() ?: 0) * 60 + (s.toLongOrNull() ?: 0)) * 1000

    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("New timer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    NumField("Hours", h, { h = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f))
                    NumField("Min", m, { m = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
                    NumField("Sec", s, { s = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
                }
                OutlinedTextField(label, { label = it.take(60) }, label = { Text("Label (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Repeat (interval timer)", style = MaterialTheme.typography.bodyLarge)
                ChoiceChips(listOf(1, 2, 3, 5, 10, 0), repeat, { when (it) { 1 -> "Once"; 0 -> "Until stopped"; else -> "$it×" } }, { repeat = it })
                OutlinedButton(onClick = { soundDialog = true }, Modifier.fillMaxWidth()) { Icon(Icons.Default.MusicNote, null); Text("  Completion sound") }
                SwitchRow("Vibrate", vibrate, { vibrate = it })
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { vm.create(label, total, repeat, sound, vibrate, startNow = true, asPreset = false, onDone = onDismiss) }) { Text("Start") } },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.create(label, total, repeat, sound, vibrate, startNow = false, asPreset = true, onDone = onDismiss) }) { Text("Save as preset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
    if (soundDialog) SoundPickerDialog(sound, { sound = it }, { soundDialog = false })
}

@Composable
private fun NumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = modifier)
}
