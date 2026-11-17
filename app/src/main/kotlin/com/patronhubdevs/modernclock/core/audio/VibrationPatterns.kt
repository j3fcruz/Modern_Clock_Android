package com.patronhubdevs.modernclock.core.audio

/**
 * Vibration waveforms as alternating off/on millisecond timings (Android's [long[]] format:
 * index 0 = initial delay, then on, off, on, ...). Patterns repeat when played with repeat index 0.
 */
enum class VibrationPattern(val key: String, val displayName: String, val timings: LongArray) {
    STANDARD("standard", "Standard", longArrayOf(0, 600, 400)),
    HEARTBEAT("heartbeat", "Heartbeat", longArrayOf(0, 120, 120, 120, 700)),
    PULSE("pulse", "Pulse", longArrayOf(0, 250, 250)),
    RAPID("rapid", "Rapid", longArrayOf(0, 80, 80)),
    LONG("long", "Long buzz", longArrayOf(0, 1200, 600)),
    SOS("sos", "SOS", longArrayOf(0, 150, 100, 150, 100, 150, 250, 450, 100, 450, 100, 450, 250, 150, 100, 150, 100, 150, 900));

    companion object {
        fun fromKey(key: String): VibrationPattern = entries.firstOrNull { it.key == key } ?: STANDARD
    }

    /**
     * Escalating variant: the "on" segments grow from 40 % to 100 % of their length across [steps]
     * repetitions, so vibration strength ramps up gradually without needing amplitude control.
     */
    fun escalated(steps: Int = 6): LongArray {
        val out = ArrayList<Long>()
        out += 0L
        for (s in 1..steps) {
            val k = 0.4 + 0.6 * s / steps
            var i = 1
            while (i < timings.size) {
                val on = timings[i]; val off = timings.getOrElse(i + 1) { 300L }
                out += (on * k).toLong().coerceAtLeast(20); out += off
                i += 2
            }
        }
        return out.toLongArray()
    }
}
