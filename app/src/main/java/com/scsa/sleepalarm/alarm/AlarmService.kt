package com.scsa.sleepalarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 알람 소리를 USAGE_ALARM으로 반복 재생한다.
 * 화면을 닫거나 알림을 지워도 서비스가 살아 있으므로 소리는 계속 난다.
 */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 서비스가 시작되면 5초 안에 startForeground를 불러야 하므로 가장 먼저 호출한다
        startInForeground()

        val app = application as SleepAlarmApp
        // 프로세스가 죽었다가 재시작(intent == null)됐는데 이미 해제된 상태라면 다시 울리지 않는다
        if (intent == null && app.stateStore.state.value != SleepState.RINGING) {
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        // 알람에서 고른 알람음을 읽는다. 늦거나 실패하면 기본 알람음으로 울린다
        scope.launch {
            val chosen = withTimeoutOrNull(SOUND_LOOKUP_TIMEOUT_MS) { chosenSoundUri(app) }
            startSound(chosen)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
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

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("기상 알람")
            .setContentText("일어날 시간이에요. 기상 태그를 찍어 주세요.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(openAlarm)
            .setFullScreenIntent(openAlarm, true)
            .build()
    }

    /** 울린 알람 중 알람음을 고른 첫 알람의 URI. 없으면 null(기본 알람음) */
    private suspend fun chosenSoundUri(app: SleepAlarmApp): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            app.alarmScheduler.ringingAlarmIds.firstNotNullOfOrNull { app.alarmRepository.get(it)?.soundUri }
        }.onFailure { Log.w(AppConfig.LOG_TAG, "알람음 읽기 실패", it) }
            .getOrNull()
            ?.let(Uri::parse)
    }

    private fun startSound(chosen: Uri?) {
        if (player?.isPlaying == true) return
        releaseSound()

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // 기본 알람음이 없거나 열리지 않으면 다음 후보로 넘어간다
        for (uri in (listOfNotNull(chosen) + soundCandidates()).distinct()) {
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

    companion object {
        private const val CHANNEL_ID = "alarm"
        private const val NOTIFICATION_ID = 1001
        /** 해제하지 않아도 1시간 뒤에는 wake lock을 놓는다 */
        private const val WAKE_LOCK_TIMEOUT_MS = 60 * 60_000L
        /** 고른 알람음을 읽는 데 이보다 오래 걸리면 기본 알람음으로 울린다 */
        private const val SOUND_LOOKUP_TIMEOUT_MS = 2_000L

        /** 소리를 끄고 알림을 없어다. 상태 변경과 기록은 AlarmDismisser가 맡는다. */
        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
        }
    }
}
