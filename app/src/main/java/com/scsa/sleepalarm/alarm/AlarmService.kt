package com.scsa.sleepalarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState

/**
 * 알람 소리를 USAGE_ALARM으로 반복 재생한다.
 * 화면을 닫거나 알림을 지워도 서비스가 살아 있으므로 소리는 계속 난다.
 */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarm()
            return START_NOT_STICKY
        }

        // 서비스가 시작되면 5초 안에 startForeground를 불러야 하므로 가장 먼저 호출한다
        startInForeground()

        val app = application as SleepAlarmApp
        // 프로세스가 죽었다가 재시작(intent == null)됐는데 이미 해제된 상태라면 다시 울리지 않는다
        if (intent == null && app.stateStore.state.value != SleepState.RINGING) {
            stopAlarm()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        startSound()
        return START_STICKY
    }

    override fun onDestroy() {
        releaseSound()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startInForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "알람", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "기상 알람이 울릴 때 표시됩니다."
            setSound(null, null) // 소리는 MediaPlayer로 직접 재생한다
        }
        manager.createNotificationChannel(channel)

        // 잠금 화면이거나 화면이 꺼져 있으면 전체 화면으로, 사용 중이면 헤드업 알림으로 뜬다
        val openAlarm = PendingIntent.getActivity(
            this, 0,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // TODO(B3): NFC #2로 해제가 가능해지면 이 테스트용 중지 버튼을 지운다
        val stop = PendingIntent.getService(
            this, 1, Intent(this, AlarmService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("기상 알람")
            .setContentText("일어날 시간이에요. 화장실(현관) 태그를 찍어 주세요.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(openAlarm)
            .setFullScreenIntent(openAlarm, true)
            .addAction(0, "중지(테스트용)", stop)
            .build()
    }

    private fun startSound() {
        if (player?.isPlaying == true) return
        releaseSound()

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // 기본 알람음이 없거나 열리지 않으면 다음 후보로 넘어간다
        for (uri in soundCandidates()) {
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(this@AlarmService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                Log.d(AppConfig.LOG_TAG, "알람 소리 재생: $uri")
                return
            } catch (e: Exception) {
                Log.w(AppConfig.LOG_TAG, "알람 소리 재생 실패: $uri", e)
                releaseSound()
            }
        }
        Log.e(AppConfig.LOG_TAG, "재생할 수 있는 알람 소리가 없음")
    }

    private fun soundCandidates(): List<Uri> = listOfNotNull(
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        Settings.System.DEFAULT_ALARM_ALERT_URI,
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
    ).distinct()

    private fun releaseSound() {
        player?.run {
            runCatching { stop() }
            release()
        }
        player = null
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SleepAlarm:alarm")
            .apply { acquire(WAKE_LOCK_TIMEOUT_MS) }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun stopAlarm() {
        Log.d(AppConfig.LOG_TAG, "알람 중지")
        releaseSound()
        releaseWakeLock()
        runCatching { (application as SleepAlarmApp).stateStore.set(SleepState.IDLE) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "alarm"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.scsa.sleepalarm.action.STOP_ALARM"
        /** 해제하지 않아도 1시간 뒤에는 wake lock을 놓는다 */
        private const val WAKE_LOCK_TIMEOUT_MS = 60 * 60_000L
    }
}
