package com.patronhubdevs.modernclock.ui.customization

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.data.db.ClockThemeEntity
import com.patronhubdevs.modernclock.data.repo.ThemeRepository
import com.patronhubdevs.modernclock.ui.clock.ClockFace
import com.patronhubdevs.modernclock.ui.clock.faceBackground
import com.patronhubdevs.modernclock.ui.clock.rememberNow
import com.patronhubdevs.modernclock.ui.clock.toStyle
import com.patronhubdevs.modernclock.ui.components.ChoiceChips
import com.patronhubdevs.modernclock.ui.components.ColorSwatchRow
import com.patronhubdevs.modernclock.ui.components.ConfirmDialog
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.components.SliderRow
import com.patronhubdevs.modernclock.ui.theme.Dimens
import com.patronhubdevs.modernclock.ui.theme.FontKeys
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StudioViewModel @Inject constructor(private val repo: ThemeRepository) : ViewModel() {
    val themes: StateFlow<List<ClockThemeEntity>> = repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val active: StateFlow<ClockThemeEntity?> = repo.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun activate(t: ClockThemeEntity) = viewModelScope.launch { repo.activate(t.id) }
    fun save(t: ClockThemeEntity) = viewModelScope.launch { repo.save(t) }
    fun delete(t: ClockThemeEntity) = viewModelScope.launch { repo.deleteCustom(t.id) }
    fun reset() = viewModelScope.launch { repo.resetToDefault() }
}

private val Palette = listOf(
    0xFFFFFFFFL, 0xFFEDEDEDL, 0xFF000000L, 0xFF0B1220L, 0xFF10233FL, 0xFFF5F2EAL, 0xFF1F1B16L,
    0xFF7DD3FCL, 0xFF5EEAD4L, 0xFF4ADE80L, 0xFFFACC15L, 0xFFFFB347L, 0xFFFF8A00L, 0xFFF43F5EL, 0xFFC084FCL, 0xFFC2410CL,
)
private val Faces = listOf("DIGITAL_BOLD", "DIGITAL_THIN", "DIGITAL_STACKED", "ANALOG_CLASSIC", "ANALOG_MINIMAL", "ANALOG_BAR")

private fun pretty(s: String) = s.lowercase().split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(onBack: () -> Unit, vm: StudioViewModel = hiltViewModel()) {
    val themes by vm.themes.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf<ClockThemeEntity?>(null) }
    var name by remember { mutableStateOf("My theme") }
    var confirmReset by remember { mutableStateOf(false) }
    // Start editing a copy of whatever is active; presets fork into a custom theme on save.
    LaunchedEffect(active?.id) { if (draft == null || draft?.id != active?.id) { draft = active; name = active?.let { if (it.isPreset) it.name + " (custom)" else it.name } ?: "My theme" } }
    val now by rememberNow(perFrame = false)

    Scaffold(topBar = {
        TopAppBar(title = { Text("Customization studio") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        val d = draft
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.md)) {
            if (d != null) {
                val style = d.toStyle()
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.cardRadius)).faceBackground(style).padding(Dimens.lg), contentAlignment = Alignment.Center) {
                    ClockFace(style, now, true, true, Modifier.fillMaxWidth(0.9f))
                }
            }
            SectionCard(title = "Presets & saved themes") {
                ChoiceChips(themes, themes.firstOrNull { it.id == active?.id }, { it.name }, { vm.activate(it) })
                if (active?.isPreset == false) TextButton(onClick = { active?.let(vm::delete) }) { Text("Delete this custom theme") }
            }
            if (d != null) {
                SectionCard(title = "Face & layout") {
                    ChoiceChips(Faces, d.face, ::pretty, { f -> draft = d.copy(face = f) })
                    Text("Animation", style = MaterialTheme.typography.bodyLarge)
                    ChoiceChips(listOf("NONE", "FADE", "SLIDE"), d.animation, ::pretty, { draft = d.copy(animation = it) })
                    Text("Background", style = MaterialTheme.typography.bodyLarge)
                    ChoiceChips(listOf("SOLID", "GRADIENT", "NONE"), d.background, { if (it == "NONE") "Follow app theme" else pretty(it) }, { draft = d.copy(background = it) })
                }
                SectionCard(title = "Colors") {
                    Text("Clock color", style = MaterialTheme.typography.bodyLarge)
                    ColorSwatchRow(Palette, d.foregroundArgb, { draft = d.copy(foregroundArgb = it) }, description = "Clock color")
                    Text("Background color", style = MaterialTheme.typography.bodyLarge)
                    ColorSwatchRow(Palette, d.backgroundArgb, { draft = d.copy(backgroundArgb = it) }, description = "Background color")
                    Text("Accent color", style = MaterialTheme.typography.bodyLarge)
                    ColorSwatchRow(Palette, d.accentArgb, { draft = d.copy(accentArgb = it) }, description = "Accent color")
                }
                SectionCard(title = "Typography") {
                    ChoiceChips(FontKeys, d.fontKey, ::pretty, { draft = d.copy(fontKey = it) })
                    SliderRow("Size", d.fontScale, 0.6f..1.4f, "%.0f%%".format(d.fontScale * 100), { draft = d.copy(fontScale = it) })
                }
                SectionCard(title = "Buttons (alarm screen)") {
                    ChoiceChips(listOf("FILLED", "TONAL", "OUTLINED"), d.buttonStyle, ::pretty, { draft = d.copy(buttonStyle = it) })
                }
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Theme name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { vm.save(d.copy(name = name.ifBlank { "My theme" })) }, Modifier.fillMaxWidth()) { Text("Save and use") }
            }
            OutlinedButton(onClick = { confirmReset = true }, Modifier.fillMaxWidth()) { Text("Reset presets to default") }
        }
    }
    if (confirmReset) ConfirmDialog("Reset to default?", "Presets return to their original look and \"Midnight\" becomes active. Your own saved themes are kept.", "Reset", { vm.reset(); draft = null; confirmReset = false }, { confirmReset = false })
}
