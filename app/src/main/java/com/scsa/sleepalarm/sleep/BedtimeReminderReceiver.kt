package com.scsa.sleepalarm.sleep

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.scsa.sleepalarm.MainActivity
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import java.time.LocalTime

/** 목표 취침 시각에 "잘 시간이에요" 알림을 보내고 다음 날로 다시 예약한다. 이미 수면 중이면 보내지 않는다. */
class BedtimeReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val schedule = BedtimeReminder.load(context)
        if (!schedule.enabled) return
        val state = (context.applicationContext as SleepAlarmApp).stateStore.state.value
        Log.d(AppConfig.LOG_TAG, "목표 취침 알림 수신: state=$state")

        if (state != SleepState.SLEEPING) notify(context, schedule)
        BedtimeReminder.reschedule(context, schedule, afterFire = true)
    }

    private fun notify(context: Context, schedule: BedtimeSchedule) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(AppConfig.LOG_TAG, "알림 권한 없음, 목표 취침 알림을 보내지 않음")
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "목표 취침 알림", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "목표 취침 시각이 되면 알려 줍니다."
            }
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tab_sleep)
            .setContentTitle("잘 시간이에요")
            .setContentText(
                "목표 취침 ${formatClock(LocalTime.of(schedule.hour, schedule.minute))}. 침대 태그를 찍고 잠자리에 들어요."
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL_ID = "bedtime"
        const val NOTIFICATION_ID = 2001
    }
}
