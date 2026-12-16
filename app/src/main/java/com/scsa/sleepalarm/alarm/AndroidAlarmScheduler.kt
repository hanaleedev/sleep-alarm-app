package com.scsa.sleepalarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.scsa.sleepalarm.MainActivity
import com.scsa.sleepalarm.core.AlarmScheduler
import com.scsa.sleepalarm.core.AppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/**
 * setAlarmClock()으로 알람을 예약한다. 다음 알람 시각은 SharedPreferences에 저장한다.
 * v1의 1회 예약(schedule/cancel)은 B1 전까지 테스트 카드에서만 쓴다. 반복 예약은 B3에서 rescheduleAll로 구현한다.
 */
class AndroidAlarmScheduler(context: Context) : AlarmScheduler {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _nextAlarm = MutableStateFlow(loadInstant(KEY_NEXT_ALARM))
    /** 예약된 다음 알람 시각. 없으면 null */
    val nextAlarm: StateFlow<Instant?> = _nextAlarm.asStateFlow()

    /** 지금 울리고 있는(또는 마지막으로 울린) 알람의 예정 시각. 기록 저장(B3)에 쓴다. */
    val ringingAlarmAt: Instant? get() = loadInstant(KEY_RINGING_ALARM)

    /** Android 12에서는 사용자가 정확한 알람을 허용해야 한다. 13 이상은 USE_EXACT_ALARM으로 항상 true. */
    fun canScheduleExact(): Boolean = alarmManager.canScheduleExactAlarms()

    // TODO(B3): 알람 저장소의 켜진 알람을 읽어 다음 시각을 예약한다
    override suspend fun rescheduleAll() {
        Log.d(AppConfig.LOG_TAG, "rescheduleAll: 아직 구현되지 않음(B3)")
    }

    fun schedule(at: Instant) {
        if (!canScheduleExact()) {
            Log.w(AppConfig.LOG_TAG, "정확한 알람 권한 없음, 예약 안 함")
            return
        }
        val info = AlarmManager.AlarmClockInfo(at.toEpochMilli(), showIntent())
        try {
            alarmManager.setAlarmClock(info, alarmIntent())
        } catch (e: SecurityException) {
            Log.e(AppConfig.LOG_TAG, "알람 예약 실패", e)
            return
        }
        saveInstant(KEY_NEXT_ALARM, at)
        _nextAlarm.value = at
        Log.d(AppConfig.LOG_TAG, "알람 예약: $at")
    }

    fun cancel() {
        alarmManager.cancel(alarmIntent())
        saveInstant(KEY_NEXT_ALARM, null)
        _nextAlarm.value = null
        Log.d(AppConfig.LOG_TAG, "알람 취소")
    }

    /** AlarmReceiver가 호출한다. 예약 시각을 '울리는 알람'으로 옮긴다. */
    fun onFired() {
        val at = _nextAlarm.value ?: Instant.now()
        saveInstant(KEY_RINGING_ALARM, at)
        saveInstant(KEY_NEXT_ALARM, null)
        _nextAlarm.value = null
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        appContext,
        0,
        Intent(appContext, AlarmReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** 상태 표시줄의 알람 아이콘을 누르면 열 화면 */
    private fun showIntent(): PendingIntent = PendingIntent.getActivity(
        appContext,
        0,
        Intent(appContext, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun loadInstant(key: String): Instant? =
        prefs.getLong(key, -1L).takeIf { it >= 0 }?.let(Instant::ofEpochMilli)

    private fun saveInstant(key: String, value: Instant?) {
        // 알람 수신 직후 프로세스가 죽어도 남도록 commit 사용
        prefs.edit().apply {
            if (value == null) remove(key) else putLong(key, value.toEpochMilli())
        }.commit()
    }

    private companion object {
        const val PREFS_NAME = "alarm"
        const val KEY_NEXT_ALARM = "next_alarm_at"
        const val KEY_RINGING_ALARM = "ringing_alarm_at"
    }
}
