package com.patronhubdevs.modernclock.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Procedural generator for every built-in sound. Nothing is sampled from recordings, so there is no
 * third-party copyright: each sound is original maths (oscillators, envelopes, filtered noise).
 * Output is mono float in [-1, 1], later quantised to 16-bit PCM. Deterministic (seeded noise).
 */
object SoundSynth {
    const val SAMPLE_RATE = 22_050

    fun generate(sound: BuiltInSound): FloatArray {
        val raw = when (sound) {
            BuiltInSound.CLASSIC -> classic()
            BuiltInSound.DIGITAL -> digital()
            BuiltInSound.GENTLE -> gentle()
            BuiltInSound.NATURE -> nature()
            BuiltInSound.RAIN -> rain()
            BuiltInSound.OCEAN -> ocean()
            BuiltInSound.BIRDS -> birds()
            BuiltInSound.PIANO -> piano()
            BuiltInSound.AMBIENT -> ambient()
            BuiltInSound.ELECTRONIC -> electronic()
            BuiltInSound.SUNRISE -> sunrise()
            BuiltInSound.DAWN_CHIMES -> dawnChimes()
        }
        return finish(raw)
    }

    fun toPcm16(f: FloatArray): ShortArray = ShortArray(f.size) { (f[it].coerceIn(-1f, 1f) * 32_000f).toInt().toShort() }

    fun wav(sound: BuiltInSound): ByteArray = WavWriter.encode(toPcm16(generate(sound)), SAMPLE_RATE)

    // ---------------------------------------------------------------- building blocks

    private fun buf(seconds: Double) = FloatArray((seconds * SAMPLE_RATE).toInt())
    private fun t(i: Int) = i.toDouble() / SAMPLE_RATE
    private fun freq(note: Int) = 440.0 * 2.0.pow((note - 69) / 12.0) // MIDI note -> Hz

    /** Normalises to 0.9 peak and applies a 10 ms fade at both ends so loops never click. */
    private fun finish(x: FloatArray): FloatArray {
        var peak = 0f
        for (v in x) peak = max(peak, abs(v))
        val g = if (peak > 1e-6f) 0.9f / peak else 1f
        val fade = (0.010 * SAMPLE_RATE).toInt()
        for (i in x.indices) {
            var v = x[i] * g
            if (i < fade) v *= i / fade.toFloat()
            if (i >= x.size - fade) v *= (x.size - 1 - i) / fade.toFloat()
            x[i] = v
        }
        return x
    }

    private class Rng(var s: Long) {
        fun next(): Float { s = s * 6364136223846793005L + 1442695040888963407L; return ((s ushr 33).toInt() / 1073741824f) - 1f }
    }

    private fun add(dst: FloatArray, startSec: Double, src: FloatArray, gain: Float = 1f) {
        val off = (startSec * SAMPLE_RATE).toInt()
        for (i in src.indices) { val j = off + i; if (j in dst.indices) dst[j] += src[i] * gain }
    }

    private fun tone(durSec: Double, f: Double, decay: Double = 0.0, harmonics: List<Pair<Int, Double>> = listOf(1 to 1.0)): FloatArray {
        val out = buf(durSec)
        for (i in out.indices) {
            val ti = t(i)
            var s = 0.0
            for ((h, a) in harmonics) s += a * sin(2 * PI * f * h * ti)
            val env = (if (decay > 0) exp(-decay * ti) else 1.0) * min(1.0, ti / 0.004) * min(1.0, (durSec - ti) / 0.01)
            out[i] = (s * env).toFloat()
        }
        return out
    }

    private fun lowpass(x: FloatArray, alpha: Float): FloatArray {
        val y = FloatArray(x.size); var p = 0f
        for (i in x.indices) { p += alpha * (x[i] - p); y[i] = p }
        return y
    }

    private fun highpass(x: FloatArray, alpha: Float): FloatArray {
        val lp = lowpass(x, alpha)
        return FloatArray(x.size) { x[it] - lp[it] }
    }

    private fun noise(seconds: Double, seed: Long): FloatArray { val r = Rng(seed); return FloatArray((seconds * SAMPLE_RATE).toInt()) { r.next() } }

    // ---------------------------------------------------------------- sounds

    /** Two-tone ringing bell: tremolo-modulated 880/1320 Hz bursts, ring-ring-pause. */
    private fun classic(): FloatArray {
        val out = buf(4.0)
        for (ring in 0 until 2) for (burst in 0 until 2) {
            val start = ring * 1.8 + burst * 0.42
            val b = tone(0.34, 880.0, 0.0, listOf(1 to 1.0, 2 to 0.5, 3 to 0.25))
            for (i in b.indices) b[i] *= (0.6 + 0.4 * sin(2 * PI * 28 * t(i))).toFloat()
            add(out, start, b)
        }
        return out
    }

    /** Four square-ish beeps at 1.2 kHz then a pause. */
    private fun digital(): FloatArray {
        val out = buf(2.0)
        repeat(4) { n ->
            val b = tone(0.11, 1200.0, 0.0, listOf(1 to 1.0, 3 to 0.33, 5 to 0.2))
            add(out, n * 0.2, b)
        }
        return out
    }

    /** Soft rising C-major arpeggio with long decays. */
    private fun gentle(): FloatArray {
        val out = buf(6.0)
        val notes = intArrayOf(60, 64, 67, 72, 76)
        notes.forEachIndexed { k, n -> add(out, k * 0.55, tone(3.0, freq(n), 1.6, listOf(1 to 1.0, 2 to 0.2)), 0.5f) }
        return out
    }

    /** Wind-like low-passed noise swelling slowly, with a few distant chirps. */
    private fun nature(): FloatArray {
        val out = buf(10.0)
        val wind = lowpass(noise(10.0, 11), 0.05f)
        for (i in out.indices) out[i] = wind[i] * (0.6f + 0.4f * sin(2 * PI * 0.12 * t(i)).toFloat()) * 2.2f
        for ((k, at) in doubleArrayOf(1.2, 3.8, 4.3, 7.1).withIndex()) add(out, at, chirp(0.18, 2600.0 + k * 300, 3600.0 + k * 200), 0.18f)
        return out
    }

    /** High-passed noise bed with random droplets. */
    private fun rain(): FloatArray {
        val bed = highpass(lowpass(noise(8.0, 21), 0.5f), 0.05f)
        val out = FloatArray(bed.size) { bed[it] * 0.5f }
        val r = Rng(22)
        repeat(90) {
            val at = (r.next() * 0.5 + 0.5) * 7.8
            add(out, at, tone(0.03, 1500.0 + (r.next() * 0.5 + 0.5) * 2500, 90.0), 0.35f)
        }
        return out
    }

    /** Slow swells of low-passed noise, ~0.12 Hz. */
    private fun ocean(): FloatArray {
        val n = lowpass(noise(12.0, 31), 0.08f)
        return FloatArray(n.size) { i ->
            val swell = (0.5 + 0.5 * sin(2 * PI * 0.12 * t(i) - PI / 2)).toFloat()
            n[i] * (0.15f + 0.85f * swell * swell) * 3f
        }
    }

    private fun chirp(dur: Double, f0: Double, f1: Double): FloatArray {
        val out = buf(dur); var phase = 0.0
        for (i in out.indices) {
            val p = t(i) / dur
            phase += 2 * PI * (f0 + (f1 - f0) * p) / SAMPLE_RATE
            out[i] = (sin(phase) * sin(PI * p)).toFloat()
        }
        return out
    }

    /** Overlapping chirp phrases. */
    private fun birds(): FloatArray {
        val out = buf(8.0)
        val r = Rng(41)
        var at = 0.2
        while (at < 7.5) {
            val phrase = 2 + ((r.next() * 0.5 + 0.5) * 3).toInt()
            repeat(phrase) { k ->
                val base = 2200.0 + (r.next() * 0.5 + 0.5) * 2200
                val up = r.next() > 0
                add(out, at + k * 0.14, chirp(0.1, if (up) base else base * 1.4, if (up) base * 1.4 else base), 0.5f)
            }
            at += 0.9 + (r.next() * 0.5 + 0.5) * 0.9
        }
        return out
    }

    /** Karplus-Strong plucked strings playing a pentatonic phrase (piano-like). */
    private fun pluck(f: Double, dur: Double, seed: Long): FloatArray {
        val period = (SAMPLE_RATE / f).toInt().coerceAtLeast(2)
        val delay = FloatArray(period); val r = Rng(seed)
        for (i in delay.indices) delay[i] = r.next()
        val out = buf(dur)
        var idx = 0
        for (i in out.indices) {
            val next = (idx + 1) % period
            val v = 0.498f * (delay[idx] + delay[next])
            delay[idx] = v; out[i] = v; idx = next
        }
        return out
    }

    private fun piano(): FloatArray {
        val out = buf(7.0)
        val phrase = intArrayOf(60, 64, 67, 69, 72, 69, 67, 64)
        phrase.forEachIndexed { k, n -> add(out, k * 0.6, pluck(freq(n), 2.4, 50L + k), 0.9f) }
        return out
    }

    /** Slowly beating detuned pad on a Cmaj9 chord. */
    private fun ambient(): FloatArray {
        val out = buf(10.0)
        val notes = intArrayOf(48, 55, 59, 62, 64)
        for (i in out.indices) {
            val ti = t(i); var s = 0.0
            for (n in notes) {
                val f = freq(n)
                s += sin(2 * PI * f * ti) + sin(2 * PI * f * 1.004 * ti)
            }
            out[i] = (s * (0.55 + 0.45 * sin(2 * PI * 0.1 * ti))).toFloat() * 0.15f
        }
        return out
    }

    /** 8-step arpeggiated synth at 120 BPM (saw-ish via harmonics). */
    private fun electronic(): FloatArray {
        val out = buf(4.0)
        val seq = intArrayOf(57, 64, 69, 72, 69, 64, 76, 72)
        repeat(2) { bar ->
            seq.forEachIndexed { k, n ->
                add(out, bar * 2.0 + k * 0.25, tone(0.22, freq(n), 6.0, listOf(1 to 1.0, 2 to 0.5, 3 to 0.33, 4 to 0.25)), 0.7f)
            }
        }
        return out
    }

    /** 30 s gradual wake-up: a pad that fades in and brightens, joined by sparse then dense soft notes. */
    private fun sunrise(): FloatArray {
        val dur = 30.0
        val out = buf(dur)
        val notes = intArrayOf(48, 55, 60, 64)
        for (i in out.indices) {
            val ti = t(i); val p = ti / dur
            var s = 0.0
            for (n in notes) s += sin(2 * PI * freq(n) * ti) + 0.4 * p * sin(2 * PI * freq(n + 12) * ti)
            out[i] = (s * p * p * 0.2).toFloat()
        }
        val scale = intArrayOf(72, 76, 79, 81, 84)
        var at = 6.0; var k = 0
        while (at < dur - 2) {
            add(out, at, tone(2.0, freq(scale[k % scale.size]), 2.2), (0.15 + 0.5 * at / dur).toFloat())
            at += 4.0 - 3.0 * (at / dur); k++
        }
        return out
    }

    /** 24 s chime sequence that starts rarely/softly and becomes continuous. */
    private fun dawnChimes(): FloatArray {
        val dur = 24.0
        val out = buf(dur)
        val scale = intArrayOf(72, 74, 76, 79, 81, 84)
        var at = 0.5; var k = 0
        while (at < dur - 3) {
            val p = at / dur
            add(out, at, tone(2.8, freq(scale[(k * 5) % scale.size]), 1.8, listOf(1 to 1.0, 3 to 0.15, 5 to 0.05)), (0.08 + 0.92 * p * p).toFloat())
            at += 2.6 - 2.1 * p; k++
        }
        return out
    }
}
