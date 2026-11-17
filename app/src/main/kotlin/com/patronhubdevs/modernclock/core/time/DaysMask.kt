package com.patronhubdevs.modernclock.core.time

import java.time.DayOfWeek

/** Weekday set <-> bitmask (bit 0 = Monday ... bit 6 = Sunday). Persisted in the alarm table. */
object DaysMask {
    const val ALL = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKEND = 0b1100000

    fun toMask(days: Set<DayOfWeek>): Int = days.fold(0) { acc, d -> acc or (1 shl (d.value - 1)) }

    fun toSet(mask: Int): Set<DayOfWeek> =
        DayOfWeek.entries.filterTo(LinkedHashSet()) { mask and (1 shl (it.value - 1)) != 0 }

    /** "Once", "Every day", "Weekdays", "Weekends" or "Mon, Wed, Fri". */
    fun summary(mask: Int, oneTimeLabel: String = "Once", locale: java.util.Locale = java.util.Locale.getDefault()): String = when (mask) {
        0 -> oneTimeLabel
        ALL -> "Every day"
        WEEKDAYS -> "Weekdays"
        WEEKEND -> "Weekends"
        else -> toSet(mask).joinToString(", ") { it.getDisplayName(java.time.format.TextStyle.SHORT, locale) }
    }
}
