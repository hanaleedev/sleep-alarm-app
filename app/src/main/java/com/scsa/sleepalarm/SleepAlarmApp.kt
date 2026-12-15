package com.scsa.sleepalarm

import android.app.Application
import com.scsa.sleepalarm.alarm.AndroidAlarmScheduler
import com.scsa.sleepalarm.core.FakeSleepRepository
import com.scsa.sleepalarm.core.PrefsSleepStateStore
import com.scsa.sleepalarm.core.SleepRepository
import com.scsa.sleepalarm.core.SleepStateStore

/** 공유 객체를 만드는 곳. 실제 구현이 생기면 Fake를 교체한다(M2). */
class SleepAlarmApp : Application() {

    lateinit var stateStore: SleepStateStore
        private set
    lateinit var sleepRepository: SleepRepository
        private set
    /** AlarmScheduler 구현. 다음 알람 시각(nextAlarm)도 여기서 읽는다. */
    lateinit var alarmScheduler: AndroidAlarmScheduler
        private set

    override fun onCreate() {
        super.onCreate()
        stateStore = PrefsSleepStateStore(this)
        sleepRepository = FakeSleepRepository()
        alarmScheduler = AndroidAlarmScheduler(this)
    }
}
