package com.scsa.sleepalarm

import android.app.Application
import com.scsa.sleepalarm.alarm.AndroidAlarmScheduler
import com.scsa.sleepalarm.beacon.AndroidHomeBeacon
import com.scsa.sleepalarm.core.HomeBeacon
import com.scsa.sleepalarm.core.AlarmRepository
import com.scsa.sleepalarm.core.PrefsSleepStateStore
import com.scsa.sleepalarm.core.SleepRepository
import com.scsa.sleepalarm.core.SleepStateStore
import com.scsa.sleepalarm.core.TagRepository
import com.scsa.sleepalarm.data.AppDatabase
import com.scsa.sleepalarm.data.RoomAlarmRepository
import com.scsa.sleepalarm.data.RoomSleepRepository
import com.scsa.sleepalarm.data.RoomTagRepository

/** 공유 객체를 만드는 곳. 저장소는 Room(A1) 구현을 쓴다(M1). */
class SleepAlarmApp : Application() {

    lateinit var stateStore: SleepStateStore
        private set
    lateinit var tagRepository: TagRepository
        private set
    lateinit var alarmRepository: AlarmRepository
        private set
    lateinit var sleepRepository: SleepRepository
        private set
    /** AlarmScheduler 구현(B). */
    lateinit var alarmScheduler: AndroidAlarmScheduler
        private set
    /** 비콘으로 집 확인(B, PRD F11). */
    lateinit var homeBeacon: HomeBeacon
        private set

    override fun onCreate() {
        super.onCreate()
        stateStore = PrefsSleepStateStore(this)
        val db = AppDatabase.create(this)
        tagRepository = RoomTagRepository(db)
        alarmRepository = RoomAlarmRepository(db)
        sleepRepository = RoomSleepRepository(db)
        alarmScheduler = AndroidAlarmScheduler(this)
        homeBeacon = AndroidHomeBeacon(this)
    }
}
