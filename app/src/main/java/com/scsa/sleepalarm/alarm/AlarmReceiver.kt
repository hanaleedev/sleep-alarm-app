package com.scsa.sleepalarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState

/** 알람 시각에 AlarmManager가 호출한다. 무슨 일이 있어도 AlarmService는 시작한다. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(AppConfig.LOG_TAG, "AlarmReceiver.onReceive")
        val app = context.applicationContext as SleepAlarmApp

        runCatching {
            app.alarmScheduler.onFired()
            // BedtimeService는 상태가 BEDTIME_WATCH에서 바뀌면 스스로 멈춘다
            app.stateStore.set(SleepState.RINGING)
        }.onFailure { Log.e(AppConfig.LOG_TAG, "알람 수신 후 상태 저장 실패", it) }

        // setAlarmClock 알람으로 깨어난 경우라 백그라운드에서도 Foreground Service 시작이 허용된다
        context.startForegroundService(Intent(context, AlarmService::class.java))
    }
}
