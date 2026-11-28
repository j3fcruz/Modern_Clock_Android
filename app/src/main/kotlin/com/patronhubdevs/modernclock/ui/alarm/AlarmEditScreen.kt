package com.patronhubdevs.modernclock.ui.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.modernclock.core.audio.VibrationPattern
import com.patronhubdevs.modernclock.core.time.DaysMask
import com.patronhubdevs.modernclock.core.time.SnoozeCalculator
import com.patronhubdevs.modernclock.data.db.AlarmEntity
import com.patronhubdevs.modernclock.data.db.NO_DATE
import com.patronhubdevs.modernclock.ui.components.ChoiceChips
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.components.SliderRow
import com.patronhubdevs.modernclock.ui.components.SwitchRow
import com.patronhubdevs.modernclock.ui.ring.QrScanner
import com.patronhubdevs.modernclock.ui.sound.SoundPickerDialog
import com.patronhubdevs.modernclock.ui.sound.SoundViewModel
import com.patronhubdevs.modernclock.ui.theme.Dimens
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditScreen(onClose: () -> Unit, vm: AlarmEditViewModel = hiltViewModel(), sounds: SoundViewModel = hiltViewModel()) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val exceptions by vm.exceptions.collectAsStateWithLifecycle()
    val soundOptions by sounds.options.collectAsStateWithLifecycle()
    val draft = ui.draft
    LaunchedEffect(ui.saved) { if (ui.saved) onClose() }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (vm.isNew) "New alarm" else "Edit alarm") },
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel") } },
        )
    }) { pad ->
        if (draft == null) return@Scaffold
        val timeState = rememberTimePickerState(draft.hour, draft.minute, ui.settings.use24Hour)
        var soundDialog by remember { mutableStateOf(false) }
        var dateDialog by remember { mutableStateOf(false) }
        var holidayDialog by remember { mutableStateOf(false) }
        var qrDialog by remember { mutableStateOf(false) }

        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(Dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                TimePicker(timeState)
                // Explicit AM/PM control, shown in both 12-hour and 24-hour mode (the built-in selector is small and
                // easy to miss, and the 24-hour dial has none). It moves the hour by 12, so it stays in sync with the dial.
                val isPm = timeState.hour >= 12
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(selected = !isPm, onClick = { if (isPm) timeState.hour = timeState.hour - 12 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("AM") }
                    SegmentedButton(selected = isPm, onClick = { if (!isPm) timeState.hour = timeState.hour + 12 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("PM") }
                }
                // Plain-language summary: time with AM/PM (24-hour mode shows e.g. "18:43 PM") and the time until it rings.
                val summary = remember(timeState.hour, timeState.minute, ui.settings.use24Hour) {
                    val zone = java.time.ZoneId.systemDefault()
                    val now = java.time.ZonedDateTime.now(zone)
                    var at = now.toLocalDate().atTime(timeState.hour, timeState.minute).atZone(zone)
                    if (!at.isAfter(now)) at = now.toLocalDate().plusDays(1).atTime(timeState.hour, timeState.minute).atZone(zone)
                    val fmt = if (ui.settings.use24Hour) "HH:mm a" else "h:mm a"
                    val day = if (at.toLocalDate() == now.toLocalDate()) "today" else "tomorrow"
                    "${at.format(java.time.format.DateTimeFormatter.ofPattern(fmt, java.util.Locale.getDefault()))} $day · " +
                        com.patronhubdevs.modernclock.core.time.ClockFormat.untilText(now.toInstant(), at.toInstant())
                }
                Text(summary, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }

            SectionCard(title = "Details") {
                OutlinedTextField(draft.label, { v -> vm.edit { it.copy(label = v.take(60)) } }, label = { Text("Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(draft.description, { v -> vm.edit { it.copy(description = v.take(200)) } }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
            }

            SectionCard(title = "Repeat") {
                ChoiceChips(listOf(0, DaysMask.ALL, DaysMask.WEEKDAYS, DaysMask.WEEKEND), selected = draft.daysMask.takeIf { it in setOf(0, DaysMask.ALL, DaysMask.WEEKDAYS, DaysMask.WEEKEND) } ?: -1,
                    label = { DaysMask.summary(it) }, onSelect = { m -> vm.edit { it.copy(daysMask = m) } })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DayOfWeek.entries.forEach { d ->
                        val on = draft.daysMask and (1 shl (d.value - 1)) != 0
                        FilterChip(on, { vm.edit { it.copy(daysMask = it.daysMask xor (1 shl (d.value - 1))) } },
                            label = { Text(d.getDisplayName(TextStyle.NARROW, Locale.getDefault())) }, modifier = Modifier.weight(1f))
                    }
                }
                if (draft.daysMask == 0) {
                    OutlinedButton(onClick = { dateDialog = true }) {
                        Text(if (draft.oneTimeEpochDay == NO_DATE) "Next occurrence (tap to pick a date)" else "On ${LocalDate.ofEpochDay(draft.oneTimeEpochDay)}")
                    }
                    if (draft.oneTimeEpochDay != NO_DATE) TextButton(onClick = { vm.edit { it.copy(oneTimeEpochDay = NO_DATE) } }) { Text("Clear date") }
                }
            }

            SectionCard(title = "Sound") {
                val name = soundOptions.firstOrNull { it.id == draft.soundId }?.name ?: "Classic alarm"
                OutlinedButton(onClick = { soundDialog = true }, Modifier.fillMaxWidth()) { Icon(Icons.Default.MusicNote, null); Text("  $name") }
                SliderRow("Volume", draft.volumePercent.toFloat(), 0f..100f, "${draft.volumePercent}%", { v -> vm.edit { it.copy(volumePercent = v.toInt()) } })
                SwitchRow("Gradual volume increase", draft.gradualVolume, { v -> vm.edit { it.copy(gradualVolume = v) } }, supporting = "Starts silent and fades in")
                if (draft.gradualVolume) SliderRow("Fade-in time", draft.fadeInSeconds.toFloat(), 5f..120f, "${draft.fadeInSeconds} s", { v -> vm.edit { it.copy(fadeInSeconds = v.toInt()) } })
                OutlinedButton(onClick = { sounds.preview(draft.soundId, draft.volumePercent / 100f, if (draft.gradualVolume) minOf(draft.fadeInSeconds, 6) * 1000L else 0L) }) {
                    Icon(Icons.Default.PlayArrow, null); Text("  Test sound")
                }
                Text("Plays on the alarm volume, which is separate from media volume. Silent mode and Do Not Disturb are respected.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            SectionCard(title = "Vibration") {
                SwitchRow("Vibrate", draft.vibrate, { v -> vm.edit { it.copy(vibrate = v) } })
                if (draft.vibrate) {
                    ChoiceChips(VibrationPattern.entries, VibrationPattern.fromKey(draft.vibrationPattern), { it.displayName }, { p -> vm.edit { it.copy(vibrationPattern = p.key) } })
                    SwitchRow("Escalate vibration", draft.vibrationEscalation, { v -> vm.edit { it.copy(vibrationEscalation = v) } }, supporting = "Pulses grow stronger over time")
                }
            }

            SectionCard(title = "Snooze") {
                SliderRow("Snooze length", draft.snoozeMinutes.toFloat(), 1f..30f, "${draft.snoozeMinutes} min", { v -> vm.edit { it.copy(snoozeMinutes = v.toInt()) } })
                Text("Snooze limit", style = MaterialTheme.typography.bodyLarge)
                ChoiceChips(listOf(0, 1, 3, 5, 10, SnoozeCalculator.UNLIMITED), draft.maxSnoozes,
                    { when (it) { 0 -> "Off"; SnoozeCalculator.UNLIMITED -> "Unlimited"; else -> "$it×" } }, { n -> vm.edit { it.copy(maxSnoozes = n) } })
            }

            SectionCard(title = "Dismiss challenge") {
                ChoiceChips(listOf("NONE", "MATH", "TYPING", "QR"), draft.challenge, { it.lowercase().replaceFirstChar { c -> c.uppercase() } }, { c -> vm.edit { it.copy(challenge = c) } })
                Text(
                    when (draft.challenge) {
                        "MATH" -> "Solve an arithmetic problem. It gets harder with every snooze."
                        "TYPING" -> "Type a phrase exactly. It gets longer with every snooze."
                        "QR" -> "Scan a QR code you've chosen, for example one stuck to the bathroom mirror."
                        else -> "Dismiss with a single tap."
                    }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (draft.challenge == "QR") {
                    OutlinedButton(onClick = { qrDialog = true }) {
                        Icon(Icons.Default.QrCodeScanner, null)
                        Text(if (draft.qrPayload.isBlank()) "  Scan the QR code to use" else "  QR code set — scan again to replace")
                    }
                }
            }

            if (!vm.isNew) SectionCard(title = "Holidays & exceptions") {
                Text("The alarm stays silent on these dates.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                exceptions.forEach { e ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${LocalDate.ofEpochDay(e.epochDay)}${if (e.kind == "SKIP") " (skipped)" else ""}")
                        IconButton(onClick = { vm.removeHoliday(e.epochDay) }) { Icon(Icons.Default.Close, "Remove exception") }
                    }
                }
                OutlinedButton(onClick = { holidayDialog = true }) { Text("Add a date") }
            }

            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { vm.save(timeState.hour, timeState.minute) }, enabled = !ui.saving, modifier = Modifier.fillMaxWidth().padding(bottom = Dimens.xl)) { Text("Save alarm") }
        }

        if (soundDialog) SoundPickerDialog(draft.soundId, { id -> vm.edit { it.copy(soundId = id) } }, { soundDialog = false }, draft.volumePercent / 100f)
        if (dateDialog) DateDialog(initial = draft.oneTimeEpochDay.takeIf { it != NO_DATE }?.let { LocalDate.ofEpochDay(it) }, minToday = true, onDismiss = { dateDialog = false }) { d -> vm.edit { it.copy(oneTimeEpochDay = d.toEpochDay()) } }
        if (holidayDialog) DateDialog(initial = null, minToday = true, onDismiss = { holidayDialog = false }) { d -> vm.addHoliday(d) }
        if (qrDialog) androidx.compose.material3.AlertDialog(
            onDismissRequest = { qrDialog = false }, title = { Text("Scan your QR code") },
            text = { QrScanner(onResult = { text -> vm.edit { it.copy(qrPayload = text) }; qrDialog = false }) },
            confirmButton = { TextButton(onClick = { qrDialog = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate?, minToday: Boolean, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { ms ->
                    val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate() // picker returns UTC midnight
                    if (!minToday || !picked.isBefore(LocalDate.now())) onPick(picked)
                }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}
