package com.patronhubdevs.modernclock.core.widget

object WidgetVariant {
    const val SYSTEM = "SYSTEM"; const val LIGHT = "LIGHT"; const val DARK = "DARK"; const val AMOLED = "AMOLED"; const val CUSTOM = "CUSTOM"
    val ALL = listOf(SYSTEM, LIGHT, DARK, AMOLED, CUSTOM)
}

/** ARGB ints ready for RemoteViews. */
data class WidgetColors(val foreground: Int, val background: Int, val transparentBackground: Boolean, val isDark: Boolean)

object WidgetStyle {
    private const val LIGHT_FG = 0xFF111827.toInt(); private const val LIGHT_BG = 0xFFF8FAFC.toInt()
    private const val DARK_FG = 0xFFF1F5F9.toInt(); private const val DARK_BG = 0xFF1E293B.toInt()
    private const val BLACK = 0xFF000000.toInt(); private const val WHITE = 0xFFFFFFFF.toInt()

    /**
     * Resolves a stored widget variant to concrete colors. SYSTEM follows the device's current dark mode;
     * AMOLED is pure black (pixels off); CUSTOM uses the user's colors. With a transparent background the
     * foreground still follows the variant so text remains legible over the wallpaper (white on dark
     * variants, near-black on light).
     */
    fun resolve(variant: String, customFg: Long, customBg: Long, transparent: Boolean, systemDark: Boolean): WidgetColors {
        val effective = if (variant == WidgetVariant.SYSTEM) (if (systemDark) WidgetVariant.DARK else WidgetVariant.LIGHT) else variant
        return when (effective) {
            WidgetVariant.LIGHT -> WidgetColors(LIGHT_FG, LIGHT_BG, transparent, false)
            WidgetVariant.AMOLED -> WidgetColors(WHITE, BLACK, transparent, true)
            WidgetVariant.CUSTOM -> WidgetColors(customFg.toInt(), customBg.toInt(), transparent, luminance(customBg.toInt()) < 0.5)
            else -> WidgetColors(DARK_FG, DARK_BG, transparent, true)
        }
    }

    fun luminance(argb: Int): Double {
        val r = (argb shr 16 and 0xFF) / 255.0; val g = (argb shr 8 and 0xFF) / 255.0; val b = (argb and 0xFF) / 255.0
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /**
     * Time text size (sp) that fits [widthDp] x [heightDp] for a string of [chars] characters.
     * Average glyph advance is ~0.58 em; keep 8% padding and never exceed 55% of the height.
     */
    fun timeTextSizeSp(widthDp: Int, heightDp: Int, chars: Int, hasSecondLine: Boolean): Float {
        val byWidth = widthDp * 0.92f / (chars * 0.58f)
        val byHeight = heightDp * (if (hasSecondLine) 0.46f else 0.62f)
        return minOf(byWidth, byHeight).coerceIn(14f, 96f)
    }
}

/**
 * Widget-specific options stored in WidgetConfigurationEntity.extra as "key=value;key=value".
 * Unknown keys are preserved on round-trip; malformed pairs are ignored.
 */
data class WidgetOptions(val map: Map<String, String> = emptyMap()) {
    fun bool(key: String, default: Boolean) = map[key]?.let { it == "1" } ?: default
    fun str(key: String, default: String) = map[key]?.takeIf { it.isNotBlank() } ?: default
    fun with(key: String, value: String) = copy(map = map + (key to value))
    fun withBool(key: String, value: Boolean) = with(key, if (value) "1" else "0")

    fun serialize(): String = map.entries.joinToString(";") { "${it.key}=${it.value.replace(";", "").replace("=", "")}" }

    companion object {
        fun parse(raw: String): WidgetOptions = WidgetOptions(
            raw.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 && it[0].isNotBlank() }?.let { it[0] to it[1] } }.toMap()
        )
        const val SECONDS = "seconds"; const val DATE = "date"; const val DESIGN = "design"
    }
}
