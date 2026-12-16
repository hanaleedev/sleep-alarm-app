package com.scsa.sleepalarm

import android.app.Application
import com.scsa.sleepalarm.alarm.AndroidAlarmScheduler
import com.scsa.sleepalarm.core.AlarmRepository
import com.scsa.sleepalarm.core.FakeAlarmRepository
import com.scsa.sleepalarm.core.FakeSleepRepository
import com.scsa.sleepalarm.core.FakeTagRepository
import com.scsa.sleepalarm.core.PrefsSleepStateStore
import com.scsa.sleepalarm.core.SleepRepository
import com.scsa.sleepalarm.core.SleepStateStore
import com.scsa.sleepalarm.core.TagRepository

/** 공유 객체를 만드는 곳. A1(Room)이 끝나면 Fake를 교체한다(M1). */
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

    override fun onCreate() {
        super.onCreate()
        stateStore = PrefsSleepStateStore(this)
        val alarms = FakeAlarmRepository()
        alarmRepository = alarms
        tagRepository = FakeTagRepository(alarms)
        sleepRepository = FakeSleepRepository()
        alarmScheduler = AndroidAlarmScheduler(this)
    }
}
