package com.patronhubdevs.modernclock.ui.ring

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.modernclock.alarm.RingService
import com.patronhubdevs.modernclock.alarm.RingStateHolder
import com.patronhubdevs.modernclock.alarm.RingUiState
import com.patronhubdevs.modernclock.core.challenge.Challenges
import com.patronhubdevs.modernclock.core.time.ClockFormat
import com.patronhubdevs.modernclock.data.prefs.AppSettings
import com.patronhubdevs.modernclock.data.prefs.SettingsRepository
import com.patronhubdevs.modernclock.data.repo.ThemeRepository
import com.patronhubdevs.modernclock.ui.clock.rememberNow
import com.patronhubdevs.modernclock.ui.theme.Dimens
import com.patronhubdevs.modernclock.ui.theme.ModernClockTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class RingScreenModel(val ring: RingUiState?, val settings: AppSettings, val buttonStyle: String)

@HiltViewModel
class RingViewModel @Inject constructor(holder: RingStateHolder, settings: SettingsRepository, themes: ThemeRepository) : ViewModel() {
    val model: StateFlow<RingScreenModel?> = combine(holder.state, settings.settings, themes.observeActive()) { r, s, t -> RingScreenModel(r, s, t?.buttonStyle ?: "FILLED") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/**
 * Full-screen alarm UI. Shown over the lock screen (setShowWhenLocked + setTurnScreenOn). Back is
 * disabled while ringing: the only exits are Snooze (if allowed) and a successful Dismiss.
 */
@AndroidEntryPoint
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val vm: RingViewModel = hiltViewModel()
            val model by vm.model.collectAsStateWithLifecycle()
            val m = model
            ModernClockTheme(m?.settings?.themeMode ?: com.patronhubdevs.modernclock.data.prefs.ThemeMode.AMOLED, dynamicColor = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val ring = m?.ring
                    // Once the service stops (snoozed, dismissed, timed out) there is nothing left to show.
                    LaunchedEffect(ring == null && m != null) { if (ring == null && m != null) finish() }
                    BackHandler(enabled = true) { /* intentionally blocked while ringing */ }
                    if (m != null && ring != null) RingScreen(ring, m.settings.use24Hour, m.buttonStyle,
                        onSnooze = { RingService.send(this, RingService.ACTION_SNOOZE) },
                        onDismiss = { RingService.send(this, RingService.ACTION_DISMISS, passed = true) })
                }
            }
        }
    }
}

@Composable
private fun StyledButton(style: String, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) = when (style) {
    "OUTLINED" -> OutlinedButton(onClick, modifier.heightIn(min = Dimens.bigTouch * 1.2f)) { content() }
    "TONAL" -> FilledTonalButton(onClick, modifier.heightIn(min = Dimens.bigTouch * 1.2f)) { content() }
    else -> Button(onClick, modifier.heightIn(min = Dimens.bigTouch * 1.2f)) { content() }
}

@Composable
fun RingScreen(ring: RingUiState, use24: Boolean, buttonStyle: String, onSnooze: () -> Unit, onDismiss: () -> Unit) {
    val now by rememberNow()
    val noChallenge = ring.challenge == "NONE"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(ClockFormat.timeText(now, use24, false), style = MaterialTheme.typography.displayLarge)
        Text(ring.label.ifBlank { "Alarm" }, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (ring.description.isNotBlank()) Text(ring.description, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ring.soundFellBack) Text("Your chosen sound is unavailable; playing the default.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Dimens.xl))

        if (!noChallenge) {
            ChallengePanel(ring, onSolved = onDismiss)
        } else {
            StyledButton(buttonStyle, onDismiss, Modifier.fillMaxWidth()) { Text("Dismiss", style = MaterialTheme.typography.titleLarge) }
        }
        Spacer(Modifier.height(Dimens.md))
        if (ring.canSnooze) OutlinedButton(onSnooze, Modifier.fillMaxWidth().heightIn(min = Dimens.bigTouch)) {
            Text("Snooze ${ring.snoozeMinutes} min" + if (ring.maxSnoozes > 0) "  (${(ring.maxSnoozes - ring.snoozesUsed).coerceAtLeast(0)} left)" else "")
        } else if (ring.maxSnoozes != 0) Text("No snoozes left", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChallengePanel(ring: RingUiState, onSolved: () -> Unit) {
    val level = Challenges.levelFor(ring.snoozesUsed)
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    when (ring.challenge) {
        "MATH" -> {
            var problem by remember(level) { mutableStateOf(Challenges.math(level)) }
            Text("Solve to dismiss", style = MaterialTheme.typography.titleMedium)
            Text(problem.text + " = ?", style = MaterialTheme.typography.displayLarge.copy(fontSize = MaterialTheme.typography.headlineMedium.fontSize * 1.6f))
            OutlinedTextField(input, { input = it.filter { c -> c.isDigit() || c == '-' }.take(6) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), label = { Text("Answer") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                if (Challenges.checkMath(problem, input)) onSolved() else { message = "Not quite — here's a new one."; input = ""; problem = Challenges.math(level) }
            }, Modifier.fillMaxWidth().heightIn(min = Dimens.bigTouch)) { Text("Check") }
        }
        "TYPING" -> {
            val phrase = remember(level) { Challenges.typingPhrase(level) }
            Text("Type this exactly to dismiss", style = MaterialTheme.typography.titleMedium)
            Text(phrase, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            OutlinedTextField(input, { input = it; if (Challenges.checkTyping(phrase, it)) onSolved() }, label = { Text("Type here") }, modifier = Modifier.fillMaxWidth())
        }
        "QR" -> {
            Text("Scan your QR code to dismiss", style = MaterialTheme.typography.titleMedium)
            QrScanner(onResult = { text -> if (Challenges.checkQr(ring.qrPayload, text)) onSolved() else message = "That's not the right code." })
        }
    }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}
