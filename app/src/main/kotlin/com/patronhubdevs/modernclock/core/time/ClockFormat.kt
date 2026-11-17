package com.patronhubdevs.modernclock.core.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.WeekFields
import java.util.Locale

data class TimeParts(val hours: String, val minutes: String, val seconds: String, val amPm: String?)

/** Pure formatting helpers shared by the app UI and the widgets. */
object ClockFormat {
    fun timeParts(t: ZonedDateTime, use24Hour: Boolean, locale: Locale = Locale.getDefault()): TimeParts {
        val mm = "%02d".format(t.minute)
        val ss = "%02d".format(t.second)
        return if (use24Hour) TimeParts("%02d".format(t.hour), mm, ss, null)
        else {
            val h12 = (t.hour % 12).let { if (it == 0) 12 else it }
            TimeParts(h12.toString(), mm, ss, DateTimeFormatter.ofPattern("a", locale).format(t))
        }
    }

    /** "13:05", "13:05:09", "1:05 PM", "1:05:09 PM". */
    fun timeText(t: ZonedDateTime, use24Hour: Boolean, seconds: Boolean, locale: Locale = Locale.getDefault()): String {
        val p = timeParts(t, use24Hour, locale)
        val core = if (seconds) "${p.hours}:${p.minutes}:${p.seconds}" else "${p.hours}:${p.minutes}"
        return if (p.amPm != null) "$core ${p.amPm}" else core
    }

    fun fullDate(t: ZonedDateTime, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(t)

    fun shortDate(t: ZonedDateTime, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("EEE d MMM", locale).format(t)

    fun weekNumber(t: ZonedDateTime, locale: Locale = Locale.getDefault()): Int =
        t.get(WeekFields.of(locale).weekOfWeekBasedYear())

    /** "in 8 h 12 min", "in 3 days 2 h", "in 5 min", "in under a minute". */
    fun untilText(from: Instant, to: Instant): String {
        val d = Duration.between(from, to)
        if (d.isNegative) return "now"
        val days = d.toDays(); val hours = d.toHours() % 24; val mins = d.toMinutes() % 60
        return when {
            days > 0 -> "in $days d $hours h"
            hours > 0 -> "in $hours h $mins min"
            mins > 0 -> "in $mins min"
            else -> "in under a minute"
        }
    }

    /** "Mon 07:30" / "Mon 7:30 AM" for the next-alarm display. */
    fun alarmWhen(triggerMs: Long, zone: ZoneId, use24Hour: Boolean, locale: Locale = Locale.getDefault()): String {
        val t = Instant.ofEpochMilli(triggerMs).atZone(zone)
        return DateTimeFormatter.ofPattern("EEE", locale).format(t) + " " + timeText(t, use24Hour, false, locale)
    }

    /** Formats a stored hour/minute (alarm rows) without a date. */
    fun hourMinute(hour: Int, minute: Int, use24Hour: Boolean, locale: Locale = Locale.getDefault()): TimeParts {
        val t = ZonedDateTime.of(2000, 1, 1, hour, minute, 0, 0, ZoneId.of("UTC"))
        return timeParts(t, use24Hour, locale)
    }
}
