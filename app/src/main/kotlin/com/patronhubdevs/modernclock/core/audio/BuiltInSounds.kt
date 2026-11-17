package com.patronhubdevs.modernclock.core.audio

/** Catalog of the built-in, procedurally generated sounds. All are original (see [SoundSynth]). */
enum class BuiltInSound(val key: String, val displayName: String, val gradual: Boolean = false) {
    CLASSIC("classic", "Classic alarm"),
    DIGITAL("digital", "Digital alarm"),
    GENTLE("gentle", "Gentle morning"),
    NATURE("nature", "Nature"),
    RAIN("rain", "Rain"),
    OCEAN("ocean", "Ocean waves"),
    BIRDS("birds", "Birds"),
    PIANO("piano", "Piano"),
    AMBIENT("ambient", "Ambient"),
    ELECTRONIC("electronic", "Electronic tones"),
    SUNRISE("sunrise", "Sunrise (gradual wake-up)", gradual = true),
    DAWN_CHIMES("dawn_chimes", "Dawn chimes (gradual wake-up)", gradual = true);

    val id: String get() = PREFIX + key

    companion object {
        const val PREFIX = "builtin:"
        const val CUSTOM_PREFIX = "custom:"
        val DEFAULT = CLASSIC

        fun fromId(id: String): BuiltInSound? =
            if (id.startsWith(PREFIX)) entries.firstOrNull { it.key == id.removePrefix(PREFIX) } else null

        fun customIdOf(id: String): Long? =
            if (id.startsWith(CUSTOM_PREFIX)) id.removePrefix(CUSTOM_PREFIX).toLongOrNull() else null
    }
}

/** Pure sound-selection rules (no Android). */
object SoundSelection {
    /**
     * Returns [requestedId] if it is usable, otherwise the default built-in id. A custom sound is
     * usable only if [customAvailable] says its file is still readable, so a deleted/revoked file
     * never leaves an alarm silent.
     */
    fun resolveId(requestedId: String, customAvailable: (Long) -> Boolean): String {
        BuiltInSound.fromId(requestedId)?.let { return it.id }
        val custom = BuiltInSound.customIdOf(requestedId)
        if (custom != null && customAvailable(custom)) return requestedId
        return BuiltInSound.DEFAULT.id
    }
}
