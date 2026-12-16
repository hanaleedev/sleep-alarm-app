package com.scsa.sleepalarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.sleep.rescheduleBedtimeReminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 재부팅하면 AlarmManager 예약이 모두 사라지므로 다시 예약한다.
 * 알람이 울리는 중에 재부팅했다면 소리를 다시 켠다(재부팅으로 알람을 피하지 못하게).
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Log.d(AppConfig.LOG_TAG, "BootReceiver: 재부팅 후 재예약")
        val app = context.applicationContext as SleepAlarmApp

        if (app.stateStore.state.value == SleepState.RINGING) {
            runCatching { context.startForegroundService(Intent(context, AlarmService::class.java)) }
                .onFailure { Log.e(AppConfig.LOG_TAG, "재부팅 후 알람 소리 재시작 실패", it) }
        }

        runCatching { rescheduleBedtimeReminder(context) }
            .onFailure { Log.e(AppConfig.LOG_TAG, "재부팅 후 목표 취침 알림 재예약 실패", it) }

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.alarmScheduler.rescheduleAll()
            } catch (e: Exception) {
                Log.e(AppConfig.LOG_TAG, "재부팅 후 알람 재예약 실패", e)
            } finally {
                pending.finish()
            }
        }
    }
}
