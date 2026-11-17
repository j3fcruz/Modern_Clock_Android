package com.patronhubdevs.modernclock.core.time

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class ZoneEntry(val id: String, val city: String, val region: String) {
    val label: String get() = if (region.isEmpty()) city else "$city, $region"
}

/** Searchable catalog of IANA zones from the JDK's tzdata (so DST rules are always the platform's). */
object ZoneCatalog {
    val all: List<ZoneEntry> by lazy {
        val zones = ZoneId.getAvailableZoneIds()
            .filter { it.contains('/') && !it.startsWith("Etc/") && !it.startsWith("SystemV/") && !it.startsWith("US/") }
            .map { id ->
                val parts = id.split('/')
                ZoneEntry(id, parts.last().replace('_', ' '), parts.first().replace('_', ' '))
            }
            .sortedBy { it.city }
        listOf(ZoneEntry("UTC", "UTC", "Coordinated Universal Time")) + zones
    }

    fun entry(id: String): ZoneEntry = all.firstOrNull { it.id == id }
        ?: ZoneEntry(id, id.substringAfterLast('/').replace('_', ' '), "")

    /** Case-insensitive search over city, region and id. City-prefix matches rank first. */
    fun search(query: String, limit: Int = 40): List<ZoneEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all.take(limit)
        val scored = all.mapNotNull { e ->
            val city = e.city.lowercase()
            val score = when {
                city == q -> 0
                city.startsWith(q) -> 1
                city.contains(q) -> 2
                e.id.lowercase().contains(q) || e.region.lowercase().contains(q) -> 3
                else -> return@mapNotNull null
            }
            score to e
        }
        return scored.sortedWith(compareBy({ it.first }, { it.second.city })).map { it.second }.take(limit)
    }
}

object WorldTime {
    /** "UTC+05:30", "UTC-08:00", "UTC". Evaluated at [at] so DST is reflected. */
    fun offsetLabel(zone: ZoneId, at: Instant): String {
        val total = zone.rules.getOffset(at).totalSeconds
        if (total == 0) return "UTC"
        val sign = if (total < 0) "-" else "+"
        val a = abs(total)
        return "UTC%s%02d:%02d".format(sign, a / 3600, (a / 60) % 60)
    }

    /** Whole calendar days [other] is ahead of [home] right now (-1 yesterday, 0 same date, +1 tomorrow). */
    fun dayDifference(home: ZoneId, other: ZoneId, at: Instant): Int =
        ChronoUnit.DAYS.between(at.atZone(home).toLocalDate(), at.atZone(other).toLocalDate()).toInt()

    fun dayLabel(diff: Int): String = when (diff) {
        0 -> "Today"; 1 -> "Tomorrow"; -1 -> "Yesterday"
        else -> if (diff > 0) "+$diff days" else "$diff days"
    }

    /** Hours [other] is ahead of [home] at [at]; fractional for zones like India (+5.5). */
    fun hoursAhead(home: ZoneId, other: ZoneId, at: Instant): Double =
        (other.rules.getOffset(at).totalSeconds - home.rules.getOffset(at).totalSeconds) / 3600.0

    /** Simple day/night heuristic: local hour 06:00-17:59 is day. (Not astronomical sunrise/sunset.) */
    fun isDaytime(t: ZonedDateTime): Boolean = t.hour in 6..17

    /** Converts a wall-clock time in [from] to the same instant in [to]. */
    fun convert(local: LocalDateTime, from: ZoneId, to: ZoneId): ZonedDateTime =
        ZonedDateTime.of(local, from).withZoneSameInstant(to)

    fun utcOffset(zone: ZoneId, at: Instant): ZoneOffset = zone.rules.getOffset(at)
}
