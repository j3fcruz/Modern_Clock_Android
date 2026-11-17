package com.patronhubdevs.modernclock.core

import com.patronhubdevs.modernclock.core.audio.BuiltInSound
import com.patronhubdevs.modernclock.core.audio.SoundSynth
import com.patronhubdevs.modernclock.core.audio.VibrationPattern
import com.patronhubdevs.modernclock.core.audio.WavWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class SoundSynthTest {
    @Test fun everyBuiltInSound_isValidAudible_andBounded() {
        for (s in BuiltInSound.entries) {
            val x = SoundSynth.generate(s)
            assertTrue("${s.key} too short", x.size > SoundSynth.SAMPLE_RATE) // > 1 s
            var peak = 0f; var sumSq = 0.0
            for (v in x) {
                assertTrue("${s.key} has NaN/inf", v.isFinite())
                peak = maxOf(peak, abs(v)); sumSq += v * v
            }
            val rms = sqrt(sumSq / x.size)
            assertTrue("${s.key} peak $peak", peak in 0.5f..0.91f)
            assertTrue("${s.key} is near-silent (rms $rms)", rms > 0.005)
            assertEquals("${s.key} must start at silence", 0f, x.first(), 0.001f)
            assertEquals("${s.key} must end at silence", 0f, x.last(), 0.001f)
        }
    }

    @Test fun generation_isDeterministic() {
        assertTrue(SoundSynth.generate(BuiltInSound.RAIN).contentEquals(SoundSynth.generate(BuiltInSound.RAIN)))
    }

    @Test fun gradualSounds_areQuietAtStartAndLouderLater() {
        for (s in BuiltInSound.entries.filter { it.gradual }) {
            val x = SoundSynth.generate(s)
            fun rms(from: Int, to: Int): Double { var a = 0.0; for (i in from until to) a += x[i] * x[i]; return sqrt(a / (to - from)) }
            val q = x.size / 4
            assertTrue("${s.key} should ramp up", rms(3 * q, 4 * q) > 3 * rms(0, q))
        }
    }

    @Test fun wav_headerIsCorrect() {
        val pcm = ShortArray(1000) { (it % 100).toShort() }
        val w = WavWriter.encode(pcm, 22_050)
        assertEquals(44 + 2000, w.size)
        assertEquals("RIFF", String(w, 0, 4)); assertEquals("WAVE", String(w, 8, 4))
        assertEquals("fmt ", String(w, 12, 4)); assertEquals("data", String(w, 36, 4))
    }

    @Test fun ids_resolve() {
        assertEquals(BuiltInSound.RAIN, BuiltInSound.fromId("builtin:rain"))
        assertNull(BuiltInSound.fromId("builtin:nope"))
        assertNull(BuiltInSound.fromId("custom:5"))
        assertEquals(5L, BuiltInSound.customIdOf("custom:5"))
        assertNull(BuiltInSound.customIdOf("custom:abc"))
        assertEquals("builtin:classic", BuiltInSound.DEFAULT.id)
        assertEquals(12, BuiltInSound.entries.size)
    }

    @Test fun vibration_patterns() {
        assertEquals(VibrationPattern.STANDARD, VibrationPattern.fromKey("unknown"))
        for (p in VibrationPattern.entries) {
            assertEquals("${p.key} must start with 0 delay", 0L, p.timings[0])
            assertTrue(p.timings.all { it >= 0 })
            val e = p.escalated(4)
            assertTrue(e.size > p.timings.size)
            assertTrue("escalation grows", e[1] < e[e.size - 2] || p.timings.size <= 3)
        }
    }
}

class SoundSelectionTest {
    @Test fun builtIn_isKept() {
        assertEquals("builtin:rain", com.patronhubdevs.modernclock.core.audio.SoundSelection.resolveId("builtin:rain") { false })
    }
    @Test fun customAvailable_isKept_missing_fallsBack() {
        val sel = com.patronhubdevs.modernclock.core.audio.SoundSelection
        assertEquals("custom:7", sel.resolveId("custom:7") { it == 7L })
        assertEquals("builtin:classic", sel.resolveId("custom:7") { false })
    }
    @Test fun garbage_fallsBack() {
        val sel = com.patronhubdevs.modernclock.core.audio.SoundSelection
        assertEquals("builtin:classic", sel.resolveId("") { true })
        assertEquals("builtin:classic", sel.resolveId("builtin:unknown") { true })
        assertEquals("builtin:classic", sel.resolveId("custom:xyz") { true })
    }
}
