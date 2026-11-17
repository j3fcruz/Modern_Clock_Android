package com.patronhubdevs.modernclock.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarm ORDER BY hour, minute, id")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarm ORDER BY hour, minute, id")
    suspend fun getAll(): List<AlarmEntity>

    @Query("SELECT * FROM alarm WHERE id = :id")
    suspend fun get(id: Long): AlarmEntity?

    @Query("SELECT * FROM alarm WHERE id = :id")
    fun observe(id: Long): Flow<AlarmEntity?>

    @Query("SELECT * FROM alarm WHERE enabled = 1 AND nextTriggerEpochMs IS NOT NULL ORDER BY nextTriggerEpochMs LIMIT 1")
    fun observeNext(): Flow<AlarmEntity?>

    /** IGNORE => returns -1 when the unique (duplicate-prevention) index rejects the row. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(alarm: AlarmEntity): Long

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun update(alarm: AlarmEntity)

    @Query("DELETE FROM alarm WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE alarm SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE alarm SET nextTriggerEpochMs = :next, snoozedUntilEpochMs = :snoozedUntil, snoozeCount = :snoozeCount WHERE id = :id")
    suspend fun setSchedule(id: Long, next: Long?, snoozedUntil: Long?, snoozeCount: Int)

    // ---- exceptions ----
    @Query("SELECT epochDay FROM alarm_schedule WHERE alarmId = :alarmId")
    suspend fun exceptionDays(alarmId: Long): List<Long>

    @Query("SELECT * FROM alarm_schedule WHERE alarmId = :alarmId ORDER BY epochDay")
    fun observeExceptions(alarmId: Long): Flow<List<AlarmScheduleEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addException(e: AlarmScheduleEntity): Long

    @Query("DELETE FROM alarm_schedule WHERE alarmId = :alarmId AND epochDay = :epochDay")
    suspend fun removeException(alarmId: Long, epochDay: Long)

    /** Exceptions in the past are meaningless; keep the table small. */
    @Query("DELETE FROM alarm_schedule WHERE epochDay < :epochDay")
    suspend fun pruneExceptionsBefore(epochDay: Long)
}

@Dao
interface AlarmHistoryDao {
    @Query("SELECT * FROM alarm_history ORDER BY eventAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<AlarmHistoryEntity>>

    @Insert suspend fun insert(h: AlarmHistoryEntity): Long

    @Query("DELETE FROM alarm_history")
    suspend fun clear()

    @Query("DELETE FROM alarm_history WHERE eventAtEpochMs < :before")
    suspend fun pruneBefore(before: Long)

    @Query("SELECT COUNT(*) FROM alarm_history WHERE alarmId = :alarmId AND scheduledAtEpochMs = :scheduled")
    suspend fun countFor(alarmId: Long, scheduled: Long): Int
}

@Dao
interface SoundDao {
    @Query("SELECT * FROM alarm_sound ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<AlarmSoundEntity>>

    @Query("SELECT * FROM alarm_sound ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<AlarmSoundEntity>

    @Query("SELECT * FROM alarm_sound WHERE id = :id")
    suspend fun get(id: Long): AlarmSoundEntity?

    @Insert suspend fun insert(s: AlarmSoundEntity): Long

    @Query("DELETE FROM alarm_sound WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface TimerDao {
    @Query("SELECT * FROM timer ORDER BY isPreset, sortOrder, id")
    fun observeAll(): Flow<List<TimerEntity>>

    @Query("SELECT * FROM timer WHERE id = :id")
    suspend fun get(id: Long): TimerEntity?

    @Query("SELECT * FROM timer WHERE status = 'RUNNING'")
    suspend fun running(): List<TimerEntity>

    @Insert suspend fun insert(t: TimerEntity): Long
    @Update suspend fun update(t: TimerEntity)

    @Query("DELETE FROM timer WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM timer WHERE isPreset = 1")
    suspend fun presetCount(): Int
}

@Dao
interface StopwatchDao {
    @Query("SELECT * FROM stopwatch_session WHERE id = 1")
    fun observeSession(): Flow<StopwatchSessionEntity?>

    @Query("SELECT * FROM stopwatch_session WHERE id = 1")
    suspend fun session(): StopwatchSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(s: StopwatchSessionEntity)

    @Query("SELECT * FROM stopwatch_lap WHERE sessionId = 1 ORDER BY lapIndex")
    fun observeLaps(): Flow<List<StopwatchLapEntity>>

    @Query("SELECT * FROM stopwatch_lap WHERE sessionId = 1 ORDER BY lapIndex")
    suspend fun laps(): List<StopwatchLapEntity>

    @Insert suspend fun insertLap(l: StopwatchLapEntity)

    @Query("DELETE FROM stopwatch_lap WHERE sessionId = 1")
    suspend fun clearLaps()
}

@Dao
interface WorldClockDao {
    @Query("SELECT * FROM world_clock ORDER BY favorite DESC, sortOrder, id")
    fun observeAll(): Flow<List<WorldClockEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM world_clock")
    suspend fun maxOrder(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(c: WorldClockEntity): Long

    @Query("DELETE FROM world_clock WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE world_clock SET favorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: Long, fav: Boolean)

    @Query("UPDATE world_clock SET sortOrder = :order WHERE id = :id")
    suspend fun setOrder(id: Long, order: Int)

    @Query("SELECT COUNT(*) FROM world_clock")
    suspend fun count(): Int
}

@Dao
interface ThemeDao {
    @Query("SELECT * FROM clock_theme ORDER BY isPreset DESC, id")
    fun observeAll(): Flow<List<ClockThemeEntity>>

    @Query("SELECT * FROM clock_theme WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<ClockThemeEntity?>

    @Query("SELECT * FROM clock_theme WHERE isActive = 1 LIMIT 1")
    suspend fun active(): ClockThemeEntity?

    @Insert suspend fun insert(t: ClockThemeEntity): Long
    @Update suspend fun update(t: ClockThemeEntity)

    @Query("DELETE FROM clock_theme WHERE id = :id AND isPreset = 0")
    suspend fun deleteCustom(id: Long)

    @Query("UPDATE clock_theme SET isActive = (id = :id)")
    suspend fun activate(id: Long)

    @Query("SELECT COUNT(*) FROM clock_theme")
    suspend fun count(): Int

    @Query("SELECT * FROM clock_theme ORDER BY id")
    suspend fun allOnce(): List<ClockThemeEntity>

    @Query("DELETE FROM clock_theme WHERE isPreset = 1")
    suspend fun deletePresets()
}

@Dao
interface WidgetConfigDao {
    @Query("SELECT * FROM widget_configuration WHERE appWidgetId = :id")
    suspend fun get(id: Int): WidgetConfigurationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(c: WidgetConfigurationEntity)

    @Query("DELETE FROM widget_configuration WHERE appWidgetId = :id")
    suspend fun delete(id: Int)

    @Query("SELECT appWidgetId FROM widget_configuration")
    suspend fun allIds(): List<Int>
}
