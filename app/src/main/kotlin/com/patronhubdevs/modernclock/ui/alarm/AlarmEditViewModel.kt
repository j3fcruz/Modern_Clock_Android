package com.patronhubdevs.modernclock.ui.alarm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.data.db.AlarmEntity
import com.patronhubdevs.modernclock.data.db.AlarmScheduleEntity
import com.patronhubdevs.modernclock.data.prefs.AppSettings
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.AlarmRepository
import com.patronhubdevs.modernclock.data.repo.DuplicateAlarmException
import com.patronhubdevs.modernclock.data.repo.InvalidAlarmException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class AlarmEditUiState(
    val draft: AlarmEntity? = null,
    val settings: AppSettings = AppSettings(),
    val saving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
)

@HiltViewModel
class AlarmEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: AlarmRepository,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {
    private val alarmId: Long = savedState.get<Long>("id") ?: 0L
    private val _state = MutableStateFlow(AlarmEditUiState())
    val state: StateFlow<AlarmEditUiState> = _state.asStateFlow()

    val exceptions: StateFlow<List<AlarmScheduleEntity>> =
        MutableStateFlow(alarmId).flatMapLatest { repo.observeExceptions(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            val s = settingsRepo.current()
            val existing = if (alarmId != 0L) repo.get(alarmId) else null
            val draft = existing ?: AlarmEntity(hour = 7, minute = 0, snoozeMinutes = s.defaultSnoozeMinutes, maxSnoozes = s.defaultMaxSnoozes)
            _state.update { it.copy(draft = draft, settings = s) }
        }
    }

    val isNew get() = alarmId == 0L

    fun edit(transform: (AlarmEntity) -> AlarmEntity) = _state.update { st -> st.draft?.let { st.copy(draft = transform(it), error = null) } ?: st }

    fun save(hour: Int, minute: Int) {
        val d = _state.value.draft ?: return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                repo.save(d.copy(hour = hour, minute = minute))
                _state.update { it.copy(saving = false, saved = true) }
            } catch (e: DuplicateAlarmException) {
                _state.update { it.copy(saving = false, error = "An alarm with the same time, days and label already exists.") }
            } catch (e: InvalidAlarmException) {
                _state.update { it.copy(saving = false, error = e.message) }
            }
        }
    }

    fun addHoliday(date: LocalDate) = viewModelScope.launch { if (alarmId != 0L) repo.addHoliday(alarmId, date) }
    fun removeHoliday(epochDay: Long) = viewModelScope.launch { if (alarmId != 0L) repo.removeException(alarmId, LocalDate.ofEpochDay(epochDay)) }
}
