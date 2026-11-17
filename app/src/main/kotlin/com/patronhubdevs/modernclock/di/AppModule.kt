package com.patronhubdevs.modernclock.di

import android.content.Context
import androidx.room.Room
import com.patronhubdevs.modernclock.alarm.AlarmManagerScheduler
import com.patronhubdevs.modernclock.core.time.SystemTimeProvider
import com.patronhubdevs.modernclock.core.time.TimeProvider
import com.patronhubdevs.modernclock.data.db.Migrations
import com.patronhubdevs.modernclock.data.db.ModernClockDatabase
import com.patronhubdevs.modernclock.data.repo.AlarmScheduling
import com.patronhubdevs.modernclock.data.repo.AndroidMonotonicClock
import com.patronhubdevs.modernclock.data.repo.MonotonicClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun database(@ApplicationContext ctx: Context): ModernClockDatabase =
        Room.databaseBuilder(ctx, ModernClockDatabase::class.java, ModernClockDatabase.NAME)
            .addMigrations(*Migrations.ALL) // never fallbackToDestructiveMigration
            .build()

    @Provides fun alarmDao(db: ModernClockDatabase) = db.alarmDao()
    @Provides fun historyDao(db: ModernClockDatabase) = db.historyDao()
    @Provides fun soundDao(db: ModernClockDatabase) = db.soundDao()
    @Provides fun timerDao(db: ModernClockDatabase) = db.timerDao()
    @Provides fun stopwatchDao(db: ModernClockDatabase) = db.stopwatchDao()
    @Provides fun worldClockDao(db: ModernClockDatabase) = db.worldClockDao()
    @Provides fun themeDao(db: ModernClockDatabase) = db.themeDao()
    @Provides fun widgetConfigDao(db: ModernClockDatabase) = db.widgetConfigDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun scheduling(impl: AlarmManagerScheduler): AlarmScheduling
    @Binds abstract fun monotonicClock(impl: AndroidMonotonicClock): MonotonicClock

    companion object {
        @Provides @Singleton
        fun timeProvider(): TimeProvider = SystemTimeProvider()
    }
}
