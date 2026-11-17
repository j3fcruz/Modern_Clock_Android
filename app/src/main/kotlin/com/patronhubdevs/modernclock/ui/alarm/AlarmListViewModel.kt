package com.patronhubdevs.modernclock.ui.alarm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.data.db.AlarmEntity
import com.patronhubdevs.modernclock.data.db.AlarmHistoryEntity
import com.patronhubdevs.modernclock.data.prefs.AppSettings
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.AlarmRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlarmListUiState(val alarms: List<AlarmEntity> = emptyList(), val settings: AppSettings = AppSettings(), val loaded: Boolean = false)

@HiltViewModel
class AlarmListViewModel @Inject constructor(
    private val repo: AlarmRepository,
    settingsRepo: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<AlarmListUiState> =
        kotlinx.coroutines.flow.combine(repo.observeAll(), settingsRepo.settings) { a, s -> AlarmListUiState(a, s, true) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlarmListUiState())

    val history: StateFlow<List<AlarmHistoryEntity>> = repo.observeHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun setEnabled(a: AlarmEntity, enabled: Boolean) = viewModelScope.launch { repo.setEnabled(a.id, enabled) }
    fun delete(a: AlarmEntity) = viewModelScope.launch { repo.delete(a.id); _messages.send("Alarm deleted") }
    fun duplicate(a: AlarmEntity) = viewModelScope.launch {
        runCatching { repo.duplicate(a.id) }.onFailure { _messages.send(it.message ?: "Could not duplicate") }.onSuccess { _messages.send("Alarm duplicated") }
    }
    fun skipNext(a: AlarmEntity) = viewModelScope.launch {
        _messages.send(if (repo.skipNext(a.id)) "Next occurrence skipped" else "Nothing to skip")
    }
    fun clearHistory() = viewModelScope.launch { repo.clearHistory() }
}
