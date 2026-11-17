package com.patronhubdevs.modernclock.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.patronhubdevs.modernclock.core.audio.VibrationPattern
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

sealed interface PlaybackSource {
    data class LocalFile(val file: File) : PlaybackSource
    data class ContentUri(val uri: Uri) : PlaybackSource
}

/**
 * Plays one sound on the ALARM audio stream (USAGE_ALARM), so its volume is governed by the
 * device's alarm volume, not the media volume. [targetVolume] is a 0..1 gain applied on top.
 * Always call [stop]; it releases the MediaPlayer and abandons audio focus.
 *
 * Must be used from the main thread (MediaPlayer + the coroutine scope are main-bound).
 */
class AlarmPlayer(private val context: Context, private val scope: CoroutineScope) {
    private var player: MediaPlayer? = null
    private var fadeJob: Job? = null
    private var focus: AudioFocusRequest? = null
    private val audioManager get() = context.getSystemService(AudioManager::class.java)

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_UNKNOWN)
        .build()

    val isPlaying: Boolean get() = player != null

    /**
     * @param fadeInMs 0 for full volume immediately, otherwise a quadratic ramp from silence.
     * @param onFailure called once if the source cannot be opened/decoded, so the caller can fall back.
     */
    fun play(source: PlaybackSource, targetVolume: Float, fadeInMs: Long, loop: Boolean = true, onFailure: () -> Unit = {}) {
        stop()
        val target = targetVolume.coerceIn(0f, 1f)
        requestFocus()
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(attrs)
            when (source) {
                is PlaybackSource.LocalFile -> mp.setDataSource(source.file.absolutePath)
                is PlaybackSource.ContentUri -> mp.setDataSource(context, source.uri)
            }
            mp.isLooping = loop
            mp.setVolume(if (fadeInMs > 0) 0f else target, if (fadeInMs > 0) 0f else target)
            mp.setOnPreparedListener {
                if (player !== it) return@setOnPreparedListener
                it.start()
                if (fadeInMs > 0) startFade(it, target, fadeInMs)
            }
            mp.setOnErrorListener { failed, _, _ ->
                if (player === failed) { stop(); onFailure() }
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) { // IOException, SecurityException, IllegalArgumentException, IllegalStateException
            stop(); onFailure()
        }
    }

    private fun startFade(mp: MediaPlayer, target: Float, fadeInMs: Long) {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val stepMs = 100L
            var elapsed = 0L
            while (elapsed < fadeInMs) {
                val p = elapsed.toFloat() / fadeInMs
                val v = target * p * p
                try { if (player === mp) mp.setVolume(v, v) else return@launch } catch (_: IllegalStateException) { return@launch }
                delay(stepMs); elapsed += stepMs
            }
            try { if (player === mp) mp.setVolume(target, target) } catch (_: IllegalStateException) { }
        }
    }

    fun stop() {
        fadeJob?.cancel(); fadeJob = null
        player?.let { mp ->
            player = null
            try { if (mp.isPlaying) mp.stop() } catch (_: IllegalStateException) { }
            mp.reset(); mp.release()
        }
        abandonFocus()
    }

    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener { /* an alarm keeps playing regardless of focus changes */ }.build()
            focus = req
            audioManager.requestAudioFocus(req)
        }
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) { focus?.let { audioManager.abandonAudioFocusRequest(it) }; focus = null }
    }
}

/** Vibration with fixed or escalating patterns, routed as an alarm-usage vibration. */
class VibrationController(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)

    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    fun start(pattern: VibrationPattern, escalate: Boolean) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val effect = if (escalate) {
            val steps = 6
            val t = pattern.escalated(steps)
            val cycle = pattern.timings.size - 1
            VibrationEffect.createWaveform(t, (t.size - cycle).coerceAtLeast(1)) // repeat the final, strongest cycle
        } else VibrationEffect.createWaveform(pattern.timings, 0)
        @Suppress("DEPRECATION") v.vibrate(effect, attrs)
    }

    fun stop() { vibrator?.cancel() }
}
