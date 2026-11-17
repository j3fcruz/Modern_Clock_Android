package com.patronhubdevs.modernclock.alarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class RingUiState(
    val alarmId: Long,
    val label: String,
    val description: String,
    val scheduledAtMs: Long,
    val challenge: String,
    val qrPayload: String,
    val snoozesUsed: Int,
    val maxSnoozes: Int,
    val snoozeMinutes: Int,
    val canSnooze: Boolean,
    /** True if the chosen custom sound was unavailable and the default built-in is playing instead. */
    val soundFellBack: Boolean,
)

/** Bridge between [RingService] (owner of audio/state) and the ring screen. */
@Singleton
class RingStateHolder @Inject constructor() {
    private val _state = MutableStateFlow<RingUiState?>(null)
    val state: StateFlow<RingUiState?> = _state
    fun set(s: RingUiState?) { _state.value = s }
}
