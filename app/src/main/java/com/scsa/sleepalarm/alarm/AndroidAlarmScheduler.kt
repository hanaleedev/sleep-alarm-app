package com.scsa.sleepalarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.scsa.sleepalarm.MainActivity
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AlarmScheduler
import com.scsa.sleepalarm.core.AppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZonedDateTime

/**
 * setAlarmClock()으로 알람을 예약한다.
 *
 * 켜진 알람 중 가장 가까운 시각 하나만 예약하고, 그 시각에 울릴 알람 ID들을 인텐트에 넣는다.
 * 알람이 울리면 AlarmReceiver가 다시 [rescheduleAll]을 불러 다음 시각을 예약한다.
 * 다음 알람 시각과 울리는 알람 ID는 SharedPreferences에 저장한다.
 */
class AndroidAlarmScheduler(context: Context) : AlarmScheduler {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val alarmRepository get() = (appContext as SleepAlarmApp).alarmRepository

    // 저장·토글·수신·재부팅이 동시에 부를 수 있어 한 번에 하나씩 예약한다
    private val mutex = Mutex()

    private val _nextAlarm = MutableStateFlow(loadInstant(KEY_NEXT_ALARM))
    /** 예약된 다음 알람 시각. 없으면 null */
    val nextAlarm: StateFlow<Instant?> = _nextAlarm.asStateFlow()

    /** 지금 울리고 있는(또는 마지막으로 울린) 알람 ID들. 테스트 알람이면 비어 있다. 해제 태그 표시·기록(B5)에 쓴다 */
    val ringingAlarmIds: List<Long>
        get() = prefs.getString(KEY_RINGING_IDS, null).toIds()

    /**
     * 지금 울리는 알람이 기본 알람(끄기 버튼으로 해제)이면 그 이유, 태그로만 끄는 알람이면 null.
     * AlarmService가 비콘 확인 뒤 RINGING으로 바꾸기 전에 저장한다. 재부팅해도 유지된다.
     */
    var basicReason: String?
        get() = prefs.getString(KEY_BASIC_REASON, null)
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_BASIC_REASON) else putString(KEY_BASIC_REASON, value)
            }.commit()
        }

    /** Android 12에서는 사용자가 정확한 알람을 허용해야 한다. 13 이상은 USE_EXACT_ALARM으로 항상 true. */
    fun canScheduleExact(): Boolean = alarmManager.canScheduleExactAlarms()

    /** 켜진 알람의 다음 시각을 계산해 가장 가까운 하나를 예약한다. 켜진 알람이 없으면 예약을 지운다. */
    override suspend fun rescheduleAll() = mutex.withLock {
        val next = findNextAlarm(alarmRepository.alarms().first(), ZonedDateTime.now())
        if (next == null) {
            alarmManager.cancel(alarmIntent(emptyList()))
            saveNext(null)
            Log.d(AppConfig.LOG_TAG, "예약할 알람 없음")
            return@withLock
        }
        if (!canScheduleExact()) {
            Log.w(AppConfig.LOG_TAG, "정확한 알람 권한 없음, 예약 안 함")
            return@withLock
        }
        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(next.at.toEpochMilli(), showIntent()),
                alarmIntent(next.alarmIds),
            )
        } catch (e: SecurityException) {
            Log.e(AppConfig.LOG_TAG, "알람 예약 실패", e)
            return@withLock
        }
        saveNext(next.at)
        Log.d(AppConfig.LOG_TAG, "알람 예약: ${next.at} ${next.alarmIds}")
    }

    /** 테스트 카드의 "5초 뒤 알람". 실제 알람 예약과 겹치지 않게 따로 예약한다. TODO(M3 전): 제거 */
    fun scheduleTest(at: Instant) {
        if (!canScheduleExact()) {
            Log.w(AppConfig.LOG_TAG, "정확한 알람 권한 없음, 테스트 알람 예약 안 함")
            return
        }
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at.toEpochMilli(), showIntent()), testIntent())
            Log.d(AppConfig.LOG_TAG, "테스트 알람 예약: $at")
        } catch (e: SecurityException) {
            Log.e(AppConfig.LOG_TAG, "테스트 알람 예약 실패", e)
        }
    }

    fun cancelTest() {
        alarmManager.cancel(testIntent())
        Log.d(AppConfig.LOG_TAG, "테스트 알람 취소")
    }

    /** AlarmReceiver가 호출한다. 울린 알람 ID를 저장한다. 다음 예약은 [rescheduleAll]이 한다. */
    fun onFired(alarmIds: List<Long>) {
        // 알람 수신 직후 프로세스가 죽어도 남도록 commit 사용
        prefs.edit().putString(KEY_RINGING_IDS, alarmIds.joinToString(",")).commit()
        if (alarmIds.isNotEmpty()) saveNext(null)
    }

    private fun alarmIntent(alarmIds: List<Long>): PendingIntent = PendingIntent.getBroadcast(
        appContext,
        REQUEST_ALARM,
        Intent(appContext, AlarmReceiver::class.java).putExtra(EXTRA_ALARM_IDS, alarmIds.toLongArray()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun testIntent(): PendingIntent = PendingIntent.getBroadcast(
        appContext,
        REQUEST_TEST,
        Intent(appContext, AlarmReceiver::class.java).putExtra(EXTRA_ALARM_IDS, LongArray(0)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** 상태 표시줄의 알람 아이콘을 누르면 열 화면 */
    private fun showIntent(): PendingIntent = PendingIntent.getActivity(
        appContext,
        0,
        Intent(appContext, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun saveNext(at: Instant?) {
        prefs.edit().apply {
            if (at == null) remove(KEY_NEXT_ALARM) else putLong(KEY_NEXT_ALARM, at.toEpochMilli())
        }.commit()
        _nextAlarm.value = at
    }

    private fun loadInstant(key: String): Instant? =
        prefs.getLong(key, -1L).takeIf { it >= 0 }?.let(Instant::ofEpochMilli)

    private fun String?.toIds(): List<Long> =
        this?.split(",")?.mapNotNull { it.toLongOrNull() } ?: emptyList()

    companion object {
        /** 울린 알람 ID들(LongArray). 테스트 알람은 빈 배열 */
        const val EXTRA_ALARM_IDS = "alarm_ids"

        private const val PREFS_NAME = "alarm"
        private const val KEY_NEXT_ALARM = "next_alarm_at"
        private const val KEY_RINGING_IDS = "ringing_alarm_ids"
        private const val KEY_BASIC_REASON = "basic_reason"
        private const val REQUEST_ALARM = 0
        private const val REQUEST_TEST = 1
    }
}
