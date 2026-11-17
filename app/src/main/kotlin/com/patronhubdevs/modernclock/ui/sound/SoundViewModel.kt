package com.patronhubdevs.modernclock.ui.sound

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.alarm.SoundPreviewer
import com.patronhubdevs.modernclock.data.repo.SoundImportException
import com.patronhubdevs.modernclock.data.repo.SoundOption
import com.patronhubdevs.modernclock.data.repo.SoundRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shared by every screen that lets the user choose / preview / import a sound. */
@HiltViewModel
class SoundViewModel @Inject constructor(
    private val repo: SoundRepository,
    private val previewer: SoundPreviewer,
) : ViewModel() {
    val options: StateFlow<List<SoundOption>> = repo.observeOptions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playingId: StateFlow<String?> = previewer.playingId
    val failedId: StateFlow<String?> = previewer.failed
    val importError = MutableStateFlow<String?>(null)
    val imported = MutableStateFlow<String?>(null)

    fun preview(id: String, volume: Float = 0.8f, fadeMs: Long = 0) = previewer.toggle(id, volume, fadeMs)
    fun stopPreview() = previewer.stop()

    fun import(uri: Uri) = viewModelScope.launch {
        try { imported.value = repo.import(uri).id; importError.value = null }
        catch (e: SoundImportException) { importError.value = e.message }
        catch (e: Exception) { importError.value = "Could not import this file." }
    }

    fun removeCustom(id: Long) = viewModelScope.launch { repo.removeCustom(id) }
    fun clearImportState() { importError.value = null; imported.value = null }
    override fun onCleared() { previewer.stop() }
}
