package com.scsa.sleepalarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 알람 시각에 AlarmManager가 호출한다. 무슨 일이 있어도 AlarmService는 시작한다.
 * 그다음 1회 알람을 끄고 다음 시각을 다시 예약한다.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AndroidAlarmScheduler.ACTION_PRESCAN) {
            // 알람 시각 전 비콘 미리 찾기. 실패해도 알람 시각에 다시 찾고 울린다
            Log.d(AppConfig.LOG_TAG, "AlarmReceiver 비콘 미리 찾기")
            runCatching {
                context.startForegroundService(
                    Intent(context, AlarmService::class.java)
                        .setAction(AndroidAlarmScheduler.ACTION_PRESCAN)
                        .putExtra(
                            AndroidAlarmScheduler.EXTRA_ALARM_AT,
                            intent.getLongExtra(AndroidAlarmScheduler.EXTRA_ALARM_AT, 0L),
                        )
                )
            }.onFailure { Log.e(AppConfig.LOG_TAG, "비콘 미리 찾기 시작 실패", it) }
            return
        }

        val app = context.applicationContext as SleepAlarmApp
        val alarmIds = intent.getLongArrayExtra(AndroidAlarmScheduler.EXTRA_ALARM_IDS)?.toList().orEmpty()
        Log.d(AppConfig.LOG_TAG, "AlarmReceiver.onReceive $alarmIds")

        runCatching {
            app.alarmScheduler.onFired(alarmIds)
        }.onFailure { Log.e(AppConfig.LOG_TAG, "알람 수신 후 상태 저장 실패", it) }

        // 집 확인과 RINGING 설정은 AlarmService가 한다(집이 아니면 울리지 않는다)
        // setAlarmClock 알람으로 깨어난 경우라 백그라운드에서도 Foreground Service 시작이 허용된다
        context.startForegroundService(Intent(context, AlarmService::class.java))

        if (alarmIds.isEmpty()) return  // 테스트 알람은 다시 예약할 것이 없다

        // DB 작업이 있어 비동기로 처리한다. 실패해도 소리는 이미 나고 있다
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 1회 알람은 울린 뒤 끈다
                alarmIds.forEach { id ->
                    val alarm = app.alarmRepository.get(id)
                    if (alarm != null && alarm.days.isEmpty()) app.alarmRepository.setEnabled(id, false)
                }
                app.alarmScheduler.rescheduleAll()
            } catch (e: Exception) {
                Log.e(AppConfig.LOG_TAG, "알람 수신 후 다시 예약 실패", e)
            } finally {
                pending.finish()
            }
        }
    }
}
