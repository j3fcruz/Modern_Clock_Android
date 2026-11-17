package com.patronhubdevs.modernclock.ui.stopwatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.core.time.StopwatchMath
import com.patronhubdevs.modernclock.data.repo.StopwatchRepository
import com.patronhubdevs.modernclock.data.repo.StopwatchState
import com.patronhubdevs.modernclock.data.db.StopwatchSessionEntity
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.theme.Dimens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StopwatchViewModel @Inject constructor(private val repo: StopwatchRepository) : ViewModel() {
    val state: StateFlow<StopwatchState> = repo.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StopwatchState(StopwatchSessionEntity(), emptyList()))
    fun start() = viewModelScope.launch { repo.start() }
    fun pause() = viewModelScope.launch { repo.pause() }
    fun reset() = viewModelScope.launch { repo.reset() }
    fun lap() = viewModelScope.launch { repo.lap() }
    fun elapsed(s: StopwatchState) = s.elapsedMs(repo.monotonicNow(), repo.wallNow())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopwatchScreen(vm: StopwatchViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    // Display ticker only; the elapsed value itself comes from the monotonic clock, so skipped frames or a
    // backgrounded app never lose time.
    val elapsed by produceState(vm.elapsed(state), state, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { value = vm.elapsed(state); if (state.running) withFrameMillis { } else break }
        }
    }
    val (best, worst) = StopwatchMath.bestAndWorst(state.laps)

    Scaffold(topBar = { TopAppBar(title = { Text("Stopwatch") }) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.md)) {
            Text(
                StopwatchMath.format(elapsed), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.displayLarge.copy(fontFamily = FontFamily.Monospace, fontSize = 52.sp, fontWeight = FontWeight.Light),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.sm), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = vm::reset, enabled = elapsed > 0 || state.laps.isNotEmpty(), modifier = Modifier.weight(1f).heightIn(min = Dimens.bigTouch)) { Icon(Icons.Default.Refresh, null); Text("  Reset") }
                if (state.running) Button(onClick = vm::pause, Modifier.weight(1.4f).heightIn(min = Dimens.bigTouch)) { Icon(Icons.Default.Pause, null); Text("  Pause") }
                else Button(onClick = vm::start, Modifier.weight(1.4f).heightIn(min = Dimens.bigTouch)) { Icon(Icons.Default.PlayArrow, null); Text(if (elapsed > 0) "  Resume" else "  Start") }
                FilledTonalButton(onClick = vm::lap, enabled = state.running, modifier = Modifier.weight(1f).heightIn(min = Dimens.bigTouch)) { Icon(Icons.Default.Flag, null); Text("  Lap") }
            }
            if (state.laps.isNotEmpty()) SectionCard(title = "Laps") {
                Row(Modifier.fillMaxWidth()) {
                    Text("#", Modifier.weight(0.5f), style = MaterialTheme.typography.labelLarge)
                    Text("Lap", Modifier.weight(1.3f), style = MaterialTheme.typography.labelLarge)
                    Text("Split", Modifier.weight(1.3f), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(state.laps.reversed(), key = { _, l -> l.index }) { _, l ->
                        val color = when (l.index) { best -> MaterialTheme.colorScheme.primary; worst -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.onSurface }
                        Row(Modifier.fillMaxWidth().padding(vertical = Dimens.xs)) {
                            Text("${l.index}", Modifier.weight(0.5f), color = color)
                            Text(StopwatchMath.format(l.lapMs), Modifier.weight(1.3f), color = color, fontFamily = FontFamily.Monospace)
                            Text(StopwatchMath.format(l.splitMs), Modifier.weight(1.3f), color = color, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
                        }
                    }
                }
            }
        }
    }
}

