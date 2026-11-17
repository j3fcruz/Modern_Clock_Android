package com.patronhubdevs.modernclock.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [
        AlarmEntity::class, AlarmScheduleEntity::class, AlarmSoundEntity::class, TimerEntity::class,
        StopwatchSessionEntity::class, StopwatchLapEntity::class, WorldClockEntity::class,
        ClockThemeEntity::class, WidgetConfigurationEntity::class, AlarmHistoryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ModernClockDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun historyDao(): AlarmHistoryDao
    abstract fun soundDao(): SoundDao
    abstract fun timerDao(): TimerDao
    abstract fun stopwatchDao(): StopwatchDao
    abstract fun worldClockDao(): WorldClockDao
    abstract fun themeDao(): ThemeDao
    abstract fun widgetConfigDao(): WidgetConfigDao

    companion object {
        const val NAME = "modern_clock.db"
    }
}

/**
 * Add one [Migration] per schema bump here and register it in [ALL]. The database is built
 * WITHOUT fallbackToDestructiveMigration, so a missing migration fails loudly instead of wiping
 * user alarms. Exported schemas live in app/schemas and are used by MigrationTestHelper.
 */
object Migrations {
    val ALL: Array<Migration> = emptyArray() // v1 is the first release schema.
}
