package com.patronhubdevs.modernclock.ui.sound

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.modernclock.core.audio.BuiltInSound
import com.patronhubdevs.modernclock.ui.theme.Dimens

/**
 * Sound chooser: built-in sounds, imported sounds, preview, and import from device storage through the
 * Storage Access Framework (ACTION_OPEN_DOCUMENT, so the URI can hold a persistable read grant).
 */
@Composable
fun SoundPickerDialog(selectedId: String, onSelect: (String) -> Unit, onDismiss: () -> Unit, previewVolume: Float = 0.8f, vm: SoundViewModel = hiltViewModel()) {
    val options by vm.options.collectAsStateWithLifecycle()
    val playing by vm.playingId.collectAsStateWithLifecycle()
    val failed by vm.failedId.collectAsStateWithLifecycle()
    val importError by vm.importError.collectAsStateWithLifecycle()
    val imported by vm.imported.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.import(uri) }
    LaunchedEffect(imported) { imported?.let { onSelect(it); vm.clearImportState() } }

    AlertDialog(
        onDismissRequest = { vm.stopPreview(); onDismiss() },
        title = { Text("Alarm sound") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(options, key = { it.id }) { o ->
                        Row(Modifier.fillMaxWidth().heightIn(min = Dimens.bigTouch).clickable(role = Role.RadioButton) { onSelect(o.id) }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = o.id == selectedId, onClick = null)
                            Column(Modifier.weight(1f).padding(start = Dimens.sm)) {
                                Text(o.name, style = MaterialTheme.typography.bodyLarge)
                                if (!o.available) Text("File missing — default sound will play", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                if (o.builtIn && BuiltInSound.fromId(o.id)?.gradual == true) Text("Starts soft and grows", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { vm.preview(o.id, previewVolume) }) {
                                if (playing == o.id) Icon(Icons.Default.Stop, "Stop preview of ${o.name}") else Icon(Icons.Default.PlayArrow, "Preview ${o.name}")
                            }
                            if (!o.builtIn) IconButton(onClick = { BuiltInSound.customIdOf(o.id)?.let(vm::removeCustom) }) { Icon(Icons.Default.Delete, "Remove ${o.name}") }
                        }
                    }
                }
                OutlinedButton(onClick = { picker.launch(arrayOf("audio/*", "application/ogg")) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FileUpload, null); Text("  Import from device (MP3, WAV, OGG…)")
                }
                (importError ?: failed?.let { "That sound could not be played." })?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = { TextButton(onClick = { vm.stopPreview(); onDismiss() }) { Text("Done") } },
    )
}
