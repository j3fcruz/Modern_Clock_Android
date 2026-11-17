package com.patronhubdevs.modernclock.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Sentinel stored in [AlarmEntity.oneTimeEpochDay] when the alarm is not bound to a date. */
const val NO_DATE = -1L

@Entity(
    tableName = "alarm",
    // Duplicate prevention. oneTimeEpochDay is NOT NULL (sentinel NO_DATE) because SQLite treats NULLs as distinct in unique indexes.
    indices = [Index(value = ["hour", "minute", "daysMask", "oneTimeEpochDay", "label"], unique = true)],
)
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    /** Bit 0 = Monday .. bit 6 = Sunday. 0 = one-time alarm. */
    val daysMask: Int = 0,
    val oneTimeEpochDay: Long = NO_DATE,
    /** "builtin:<key>" or "custom:<AlarmSoundEntity.id>". */
    val soundId: String = "builtin:classic",
    val volumePercent: Int = 80,
    val gradualVolume: Boolean = true,
    val fadeInSeconds: Int = 20,
    val vibrate: Boolean = true,
    val vibrationPattern: String = "standard",
    val vibrationEscalation: Boolean = false,
    val snoozeMinutes: Int = 9,
    /** 0 = snooze disabled, -1 = unlimited, N = at most N snoozes. */
    val maxSnoozes: Int = 3,
    /** NONE | MATH | TYPING | QR */
    val challenge: String = "NONE",
    /** Expected QR payload when challenge == QR. */
    val qrPayload: String = "",
    /** Next scheduled trigger (UTC epoch ms) or null when disabled/finished. Cache only; always recomputable. */
    val nextTriggerEpochMs: Long? = null,
    /** When snoozed: the time the snooze ends. */
    val snoozedUntilEpochMs: Long? = null,
    val snoozeCount: Int = 0,
    val createdAtEpochMs: Long = 0L,
)

/** Date-specific exception for an alarm (holiday or "skip next occurrence"). */
@Entity(
    tableName = "alarm_schedule",
    foreignKeys = [ForeignKey(AlarmEntity::class, ["id"], ["alarmId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["alarmId", "epochDay"], unique = true)],
)
data class AlarmScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alarmId: Long,
    val epochDay: Long,
    /** HOLIDAY | SKIP */
    val kind: String = "HOLIDAY",
)

@Entity(tableName = "alarm_sound")
data class AlarmSoundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** content:// URI with a persisted read permission. */
    val uri: String,
    val mimeType: String = "",
    val durationMs: Long = 0L,
    val addedAtEpochMs: Long = 0L,
)

@Entity(tableName = "timer")
data class TimerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String = "",
    val durationMs: Long,
    /** IDLE | RUNNING | PAUSED | FINISHED */
    val status: String = "IDLE",
    val endsAtEpochMs: Long = 0L,
    val remainingAtPauseMs: Long = durationMs,
    val soundId: String = "builtin:digital",
    val vibrate: Boolean = true,
    /** Cycles to run: 1 = once, N = repeat N times (interval timer), 0 = repeat until cancelled. */
    val repeatTotal: Int = 1,
    val cyclesDone: Int = 0,
    val isPreset: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(tableName = "stopwatch_session")
data class StopwatchSessionEntity(
    @PrimaryKey val id: Long = 1L, // single persistent session
    val running: Boolean = false,
    val accumulatedMs: Long = 0L,
    val startedElapsedRealtime: Long = 0L,
    val startedWallMs: Long = 0L,
)

@Entity(
    tableName = "stopwatch_lap",
    foreignKeys = [ForeignKey(StopwatchSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId")],
)
data class StopwatchLapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long = 1L,
    @ColumnInfo(name = "lapIndex") val lapIndex: Int,
    val lapMs: Long,
    val splitMs: Long,
)

@Entity(tableName = "world_clock", indices = [Index(value = ["zoneId"], unique = true)])
data class WorldClockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val zoneId: String,
    val displayName: String,
    val favorite: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(tableName = "clock_theme")
data class ClockThemeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** DIGITAL_BOLD | DIGITAL_THIN | DIGITAL_STACKED | ANALOG_CLASSIC | ANALOG_MINIMAL | ANALOG_BAR */
    val face: String = "DIGITAL_BOLD",
    val foregroundArgb: Long = 0xFFFFFFFF,
    val backgroundArgb: Long = 0xFF000000,
    val accentArgb: Long = 0xFF7DD3FC,
    /** SANS | SERIF | MONO | CONDENSED | ROUNDED */
    val fontKey: String = "SANS",
    val fontScale: Float = 1f,
    /** NONE | FADE | SLIDE */
    val animation: String = "FADE",
    /** SOLID | GRADIENT | NONE (follows app theme) */
    val background: String = "SOLID",
    val buttonStyle: String = "FILLED",
    val isPreset: Boolean = false,
    val isActive: Boolean = false,
)

@Entity(tableName = "widget_configuration")
data class WidgetConfigurationEntity(
    @PrimaryKey val appWidgetId: Int,
    val widgetType: String,
    /** SYSTEM | LIGHT | DARK | AMOLED */
    val variant: String = "SYSTEM",
    val transparentBackground: Boolean = false,
    val foregroundArgb: Long = 0xFFFFFFFF,
    val backgroundArgb: Long = 0xFF1B1B1F,
    val hour24: Boolean = true,
    val fontKey: String = "SANS",
    /** Widget-specific payload, e.g. a zone id for the world-clock widget. */
    val extra: String = "",
)

@Entity(tableName = "alarm_history", indices = [Index("alarmId"), Index("eventAtEpochMs")])
data class AlarmHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Plain column (no FK): history must outlive a deleted alarm. */
    val alarmId: Long,
    val labelSnapshot: String = "",
    val scheduledAtEpochMs: Long,
    /** RANG | SNOOZED | DISMISSED | MISSED | SKIPPED */
    val event: String,
    val eventAtEpochMs: Long,
)
