package com.patronhubdevs.modernclock

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.patronhubdevs.modernclock.core.time.TimeProvider
import com.patronhubdevs.modernclock.data.db.AlarmEntity
import com.patronhubdevs.modernclock.data.db.ModernClockDatabase
import com.patronhubdevs.modernclock.data.db.WidgetConfigurationEntity
import com.patronhubdevs.modernclock.data.repo.AlarmRepository
import com.patronhubdevs.modernclock.data.repo.AlarmScheduling
import com.patronhubdevs.modernclock.widget.WidgetRefresher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId

/** Runs on a device/emulator: real Room (in-memory) + the real repository, with a recording scheduler. */
@RunWith(AndroidJUnit4::class)
class AlarmPersistenceInstrumentedTest {
    private class RecordingScheduler : AlarmScheduling {
        val alarms = mutableMapOf<Long, Long>()
        override fun canScheduleExact() = true
        override fun scheduleAlarm(alarmId: Long, triggerAtMs: Long) { alarms[alarmId] = triggerAtMs }
        override fun cancelAlarm(alarmId: Long) { alarms.remove(alarmId) }
        override fun scheduleTimer(timerId: Long, triggerAtMs: Long) {}
        override fun cancelTimer(timerId: Long) {}
    }

    private class FixedTime(var instant: Instant, var zone: ZoneId = ZoneId.of("UTC")) : TimeProvider {
        override fun now() = instant
        override fun zone() = zone
    }

    private lateinit var db: ModernClockDatabase
    private lateinit var scheduler: RecordingScheduler
    private lateinit var time: FixedTime
    private lateinit var repo: AlarmRepository

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, ModernClockDatabase::class.java).allowMainThreadQueries().build()
        scheduler = RecordingScheduler()
        time = FixedTime(Instant.parse("2026-03-02T06:00:00Z"))
        repo = AlarmRepository(db.alarmDao(), db.historyDao(), scheduler, time, WidgetRefresher(ctx))
    }

    @After fun tearDown() = db.close()

    @Test fun saveSchedulesNextTriggerAndPersists() = runBlocking {
        val id = repo.save(AlarmEntity(hour = 7, minute = 30, daysMask = 0b0011111))
        val stored = repo.get(id)
        assertNotNull(stored)
        assertEquals(Instant.parse("2026-03-02T07:30:00Z").toEpochMilli(), scheduler.alarms[id])
        assertEquals(scheduler.alarms[id], stored!!.nextTriggerEpochMs)
    }

    @Test fun disablingCancelsTheScheduledAlarm() = runBlocking {
        val id = repo.save(AlarmEntity(hour = 7, minute = 30))
        assertTrue(scheduler.alarms.containsKey(id))
        repo.setEnabled(id, false)
        assertNull(scheduler.alarms[id])
    }

    @Test fun deleteCancelsAndRemoves() = runBlocking {
        val id = repo.save(AlarmEntity(hour = 8, minute = 0))
        repo.delete(id)
        assertNull(repo.get(id))
        assertNull(scheduler.alarms[id])
    }

    @Test fun restoreAllReschedulesEnabledAlarmsAfterReboot() = runBlocking {
        val a = repo.save(AlarmEntity(hour = 7, minute = 30, daysMask = 0b1111111))
        val b = repo.save(AlarmEntity(hour = 9, minute = 0, daysMask = 0b1111111))
        scheduler.alarms.clear() // simulate AlarmManager losing everything on reboot
        repo.restoreAll()
        assertTrue(scheduler.alarms.containsKey(a))
        assertTrue(scheduler.alarms.containsKey(b))
    }

    @Test fun timezoneChangeMovesTriggerToSameWallClockTime() = runBlocking {
        val id = repo.save(AlarmEntity(hour = 7, minute = 30, daysMask = 0b1111111))
        val before = scheduler.alarms[id]
        time.zone = ZoneId.of("America/New_York")
        repo.restoreAll()
        val after = scheduler.alarms[id]
        assertNotNull(after)
        assertTrue("trigger must move with the zone", before != after)
    }

    @Test fun duplicateAlarmIsRejected() = runBlocking {
        repo.save(AlarmEntity(hour = 6, minute = 15, label = "Gym", daysMask = 0b0000001))
        val second = runCatching { repo.save(AlarmEntity(hour = 6, minute = 15, label = "Gym", daysMask = 0b0000001)) }
        assertTrue(second.exceptionOrNull() is com.patronhubdevs.modernclock.data.repo.DuplicateAlarmException)
    }

    @Test fun widgetConfigurationRoundTrips() = runBlocking {
        val dao = db.widgetConfigDao()
        dao.upsert(WidgetConfigurationEntity(appWidgetId = 42, widgetType = "DIGITAL", variant = "CUSTOM", hour24 = false, extra = "date=0"))
        val loaded = dao.get(42)
        assertEquals("CUSTOM", loaded?.variant)
        assertEquals(false, loaded?.hour24)
        dao.delete(42)
        assertNull(dao.get(42))
    }
}
