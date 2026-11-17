package com.patronhubdevs.modernclock.alarm

import android.content.Context
import com.patronhubdevs.modernclock.data.repo.ResolvedSound
import com.patronhubdevs.modernclock.data.repo.SoundRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** App-wide sound preview / alarm test playback. One sound at a time; auto-stops after 8 seconds. */
@Singleton
class SoundPreviewer @Inject constructor(
    @ApplicationContext context: Context,
    private val sounds: SoundRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val player = AlarmPlayer(context, scope)
    private var stopJob: Job? = null

    private val _playingId = MutableStateFlow<String?>(null)
    val playingId: StateFlow<String?> = _playingId
    private val _failed = MutableStateFlow<String?>(null)
    /** Id of the last sound that could not be played (drives an error message in the UI). */
    val failed: StateFlow<String?> = _failed

    /** Toggles: previewing the sound that is already playing stops it. */
    fun toggle(soundId: String, volume: Float = 0.8f, fadeInMs: Long = 0) {
        if (_playingId.value == soundId) { stop(); return }
        scope.launch {
            stop(); _failed.value = null
            val source = when (val r = sounds.resolve(soundId)) {
                is ResolvedSound.BuiltIn -> {
                    if (r.fellBack) { _failed.value = soundId; return@launch } // custom file missing: tell the user, don't silently play another sound
                    PlaybackSource.LocalFile(sounds.builtInFile(r.sound))
                }
                is ResolvedSound.Custom -> PlaybackSource.ContentUri(r.uri)
            }
            _playingId.value = soundId
            player.play(source, volume, fadeInMs, loop = true) { _failed.value = soundId; _playingId.value = null }
            stopJob = launch { delay(8_000); stop() }
        }
    }

    fun stop() {
        stopJob?.cancel(); stopJob = null
        player.stop(); _playingId.value = null
    }
}
