package com.scsa.sleepalarm.sleep

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import com.scsa.sleepalarm.core.AppConfig
import java.time.ZonedDateTime

/** 목표 취침 시각 설정(PRD F9). 기기 시간대 기준 하루 중 시각 */
data class BedtimeSchedule(val enabled: Boolean, val hour: Int, val minute: Int)

/** [now]보다 늦은 가장 가까운 hour:minute. Android에 의존하지 않는다. */
fun nextBedtimeTrigger(now: ZonedDateTime, hour: Int, minute: Int): ZonedDateTime {
    val today = now.toLocalDate().atTime(hour, minute).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(hour, minute).atZone(now.zone)
}

/** 재부팅 후 B의 BootReceiver가 호출한다. 켜져 있으면 다음 알림을 예약하고, 꺼져 있으면 예약을 지운다. */
fun rescheduleBedtimeReminder(context: Context) = BedtimeReminder.reschedule(context)

/**
 * 목표 취침 알림 저장·예약. setExactAndAllowWhileIdle()로 하루 한 번 예약하고,
 * 알림을 받으면 BedtimeReminderReceiver가 다음 날로 다시 예약한다.
 */
object BedtimeReminder {

    private const val PREFS_NAME = "bedtime"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_HOUR = "hour"
    private const val KEY_MINUTE = "minute"
    private const val DEFAULT_HOUR = 23
    private const val DEFAULT_MINUTE = 0
    private const val REQUEST_CODE = 2001

    fun load(context: Context): BedtimeSchedule {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return BedtimeSchedule(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            hour = prefs.getInt(KEY_HOUR, DEFAULT_HOUR),
            minute = prefs.getInt(KEY_MINUTE, DEFAULT_MINUTE),
        )
    }

    /** 저장하고 바로 다시 예약한다 */
    fun save(context: Context, schedule: BedtimeSchedule) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, schedule.enabled)
            putInt(KEY_HOUR, schedule.hour)
            putInt(KEY_MINUTE, schedule.minute)
        }
        reschedule(context, schedule)
    }

    /**
     * [afterFire]가 true면 방금 울린 알림의 다음 날로 예약한다.
     * (알림이 몇 밀리초 일찍 와도 같은 시각을 다시 예약하지 않도록 1분 뒤를 기준으로 계산)
     */
    fun reschedule(context: Context, schedule: BedtimeSchedule = load(context), afterFire: Boolean = false) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pending = pendingIntent(context)
        if (!schedule.enabled) {
            alarmManager.cancel(pending)
            Log.d(AppConfig.LOG_TAG, "목표 취침 알림 꺼짐, 예약 취소")
            return
        }
        val base = ZonedDateTime.now().let { if (afterFire) it.plusMinutes(1) else it }
        val at = nextBedtimeTrigger(base, schedule.hour, schedule.minute).toInstant().toEpochMilli()
        try {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                // Android 12에서 정확한 알람 권한이 없으면 조금 늦더라도 알림은 보낸다
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
            Log.d(AppConfig.LOG_TAG, "목표 취침 알림 예약: ${java.time.Instant.ofEpochMilli(at)}")
        } catch (e: SecurityException) {
            Log.e(AppConfig.LOG_TAG, "목표 취침 알림 예약 실패", e)
        }
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, BedtimeReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
