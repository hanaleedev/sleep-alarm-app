package com.scsa.sleepalarm.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TagEntity::class, AlarmEntity::class, AlarmTagEntity::class, SleepRecordEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tagDao(): TagDao
    abstract fun alarmDao(): AlarmDao
    abstract fun sleepDao(): SleepDao

    companion object {
        /** SleepAlarmApp에서 한 번만 만든다 */
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "sleep_alarm.db").build()
    }
}
