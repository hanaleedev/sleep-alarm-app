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
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.beacon.basicReason
import com.scsa.sleepalarm.beacon.needsTag
import com.scsa.sleepalarm.core.HomeBeacon
import com.scsa.sleepalarm.core.HomeCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
        val app = application as SleepAlarmApp
        val ringing = app.stateStore.state.value == SleepState.RINGING

        // 프로세스가 죽었다가 재시작(intent == null)됐는데 이미 해제된 상태라면 다시 울리지 않는다
        if (intent == null && !ringing) {
            startInForeground(CHECK_ID, buildCheckingNotification(this))  // 5초 안에 불러야 한다
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        when {
            // 이미 울리는 중(재부팅, 프로세스 재시작)이면 다시 확인하지 않고 울린다
            ringing -> startRinging(app)
            // 확인 중에 또 불렸으면 기다린다
            checking -> Unit
            // 알람 시각 전 비콘 미리 찾기. 이미 찾는 중이면 그대로 둔다
            intent?.action == AndroidAlarmScheduler.ACTION_PRESCAN -> if (prescan == null) {
                startInForeground(CHECK_ID, buildCheckingNotification(this))
                val alarmAt = intent.getLongExtra(AndroidAlarmScheduler.EXTRA_ALARM_AT, 0L)
                startPrescan(app, alarmAt.takeIf { it > 0 } ?: (System.currentTimeMillis() + AppConfig.BEACON_PRESCAN_MS))
            }
            else -> {
                // 집 확인 동안에는 조용한 알림만 둔다. 전체 화면 알림은 울릴 때 띄운다
                startInForeground(CHECK_ID, buildCheckingNotification(this))
                checking = true
                scope.launch { checkHomeThenRing(app) }
            }
        }
        return START_STICKY
    }

    private var checking = false

    /** 알람 시각 전에 시작한 비콘 찾기. 알람 시각에 이 결과를 쓴다 */
    private var prescan: Deferred<HomeCheck>? = null
    private var prescanCleanup: Job? = null

    /** [alarmAtMillis]까지 비콘을 찾는다. 알람이 취소돼 오지 않으면 조금 뒤 서비스를 정리한다 */
    private fun startPrescan(app: SleepAlarmApp, alarmAtMillis: Long) {
        Log.d(AppConfig.LOG_TAG, "비콘 미리 찾기 시작, ${(alarmAtMillis - System.currentTimeMillis()) / 1000}초 뒤 알람")
        prescan = scope.async { scanUntil(app.homeBeacon, alarmAtMillis) }
        prescanCleanup = scope.launch {
            delay(alarmAtMillis - System.currentTimeMillis() + PRESCAN_GRACE_MS)
            if (!checking && app.stateStore.state.value != SleepState.RINGING) {
                Log.d(AppConfig.LOG_TAG, "미리 찾기 뒤 알람이 오지 않아 정리")
                prescan?.cancel()
                prescan = null
                stopSelf()
            }
        }
    }

    /**
     * [deadlineMillis]까지 비콘을 찾는다. 한 번 찾기가 최대 [AppConfig.BEACON_SCAN_TIMEOUT_MS]라 못 찾으면 다시 찾는다.
     * 잡히거나(HOME) 확인할 수 없으면(UNKNOWN: 블루투스·위치 꺼짐 등) 바로 끝낸다.
     */
    private suspend fun scanUntil(beacon: HomeBeacon, deadlineMillis: Long): HomeCheck {
        var result = HomeCheck.AWAY
        while (true) {
            val remaining = deadlineMillis - System.currentTimeMillis()
            if (remaining <= 0) return result
            result = withTimeoutOrNull(remaining) { checkHome(beacon) } ?: HomeCheck.AWAY
            if (result != HomeCheck.AWAY) return result
        }
    }

    private suspend fun checkHome(beacon: HomeBeacon): HomeCheck = runCatching { beacon.check() }
        .onFailure { Log.e(AppConfig.LOG_TAG, "집 확인 실패", it) }
        .getOrDefault(HomeCheck.UNKNOWN)

    /**
     * 비콘을 한 번 스캔한 뒤 항상 울린다. 비콘이 잡히면 기상 태그로만 끄고,
     * 안 잡히거나 블루투스·위치가 꺼져 확인할 수 없으면 끄기 버튼이 있는 기본 알람으로 울린다.
     * 태그 없이 설정한 알람이면 비콘을 보지 않고 바로 기본 알람으로 울린다.
     */
    private suspend fun checkHomeThenRing(app: SleepAlarmApp) {
        val pre = prescan
        prescan = null
        prescanCleanup?.cancel()

        // 소리는 집 확인을 기다리지 않고 알람 시각에 바로 낸다. 어느 경우든 울리므로 해제 방식만 나중에 정해진다.
        // 미리 찾기가 없으면(1분 안에 맞춘 알람 등) 비콘을 최대 30초 찾는데, 그동안 조용하지 않게 한다
        scope.launch {
            val chosen = withTimeoutOrNull(SOUND_LOOKUP_TIMEOUT_MS) { chosenSoundUri(app) }
            startSound(chosen)
        }

        val tagless = runCatching {
            isTaglessAlarm(app.alarmScheduler.ringingAlarmIds.mapNotNull { app.alarmRepository.get(it)?.tagIds })
        }.onFailure { Log.e(AppConfig.LOG_TAG, "울린 알람 읽기 실패", it) }
            .getOrDefault(false)

        val reason = if (tagless) {
            pre?.cancel()
            checking = false
            Log.d(AppConfig.LOG_TAG, "태그 없는 기본 알람 → 집 확인 생략")
            TAGLESS_REASON
        } else {
            val beacon = app.homeBeacon
            // 미리 찾았으면 그 결과를 쓴다(알람 시각에 끝나므로 거의 기다리지 않는다). 없으면 지금 찾는다
            val check = if (pre != null) {
                runCatching { pre.await() }.getOrDefault(HomeCheck.UNKNOWN)
                    .also { Log.d(AppConfig.LOG_TAG, "미리 찾은 결과 사용: $it") }
            } else {
                checkHome(beacon)
            }
            checking = false
            (if (needsTag(check)) null else basicReason(check, beacon.problem()))
                .also { Log.d(AppConfig.LOG_TAG, "집 확인 $check → ${it ?: "태그로만 해제"}") }
        }
        // 알람 화면이 RINGING을 보고 뜨므로 해제 방식을 먼저 저장한다
        runCatching { app.alarmScheduler.basicReason = reason }
            .onFailure { Log.e(AppConfig.LOG_TAG, "해제 방식 저장 실패", it) }
        RingingTags.reset()
        runCatching { app.stateStore.set(SleepState.RINGING) }
            .onFailure { Log.e(AppConfig.LOG_TAG, "울림 상태 저장 실패", it) }
        startRinging(app)
    }

    private fun startRinging(app: SleepAlarmApp) {
        val basic = runCatching { app.alarmScheduler.basicReason != null }.getOrDefault(false)
        val text = if (basic) "일어날 시간이에요. 끄기 버튼으로 끌 수 있어요."
        else "일어날 시간이에요. 기상 태그를 찍어 주세요."
        startInForeground(NOTIFICATION_ID, buildAlarmNotification(this, text))
        getSystemService(NotificationManager::class.java).cancel(CHECK_ID)
        // 알람에서 고른 알람음을 읽는다. 늦거나 실패하면 기본 알람음으로 울린다
        scope.launch {
            val chosen = withTimeoutOrNull(SOUND_LOOKUP_TIMEOUT_MS) { chosenSoundUri(app) }
            startSound(chosen)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        releaseSound()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startInForeground(id: Int, notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else {
            0
        }
        ServiceCompat.startForeground(this, id, notification, type)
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
        // 앱 아이콘 배지를 끄려고 채널을 새로 만든다. 만든 채널의 배지 설정은 나중에 바꿀 수 없다
        private const val CHANNEL_ID = "alarm_v2"
        private val OLD_CHANNEL_IDS = listOf("alarm", "alarm_check")
        private const val NOTIFICATION_ID = 1001
        private const val REMINDER_ID = 1002
        private const val CHECK_ID = 1003
        private const val CHECK_CHANNEL_ID = "alarm_check_v2"
        /** 해제하지 않아도 1시간 뒤에는 wake lock을 놓는다 */
        private const val WAKE_LOCK_TIMEOUT_MS = 60 * 60_000L
        /** 고른 알람음을 읽는 데 이보다 오래 걸리면 기본 알람음으로 울린다 */
        private const val SOUND_LOOKUP_TIMEOUT_MS = 2_000L
        /** 미리 찾기 뒤 이 시간이 지나도 알람이 오지 않으면(알람 취소 등) 서비스를 정리한다 */
        private const val PRESCAN_GRACE_MS = 60_000L

        /** 소리를 끄고 알림을 없앤다. 상태 변경과 기록은 AlarmDismisser가 맡는다. */
        fun stop(context: Context) {
            cancelReminder(context)
            context.stopService(Intent(context, AlarmService::class.java))
        }

        /**
         * 알람 화면이 뒤로 갔을 때(홈 버튼 등) 새 전체 화면 알림을 띄워 돌아오게 한다.
         * 화면이 꺼져 있거나 잠겨 있으면 알람 화면이 바로 뜨고, 사용 중이면 화면 위쪽 알림으로 뜬다.
         */
        fun showReminder(context: Context) {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.cancel(REMINDER_ID)  // 새 알림으로 올려야 다시 뜬다
            manager.notify(REMINDER_ID, buildAlarmNotification(context, "알람이 아직 울리고 있어요. 눌러서 돌아가세요."))
        }

        fun cancelReminder(context: Context) {
            context.getSystemService(NotificationManager::class.java).cancel(REMINDER_ID)
        }

        /** 배지가 켜진 예전 채널을 지우고 새 채널을 만든다 */
        private fun createChannel(context: Context, channel: NotificationChannel) {
            val manager = context.getSystemService(NotificationManager::class.java)
            OLD_CHANNEL_IDS.forEach { id ->
                if (manager.getNotificationChannel(id) != null) manager.deleteNotificationChannel(id)
            }
            manager.createNotificationChannel(channel)
        }

        /** 집 확인 중에 띄우는 조용한 알림(헤드업 없음) */
        private fun buildCheckingNotification(context: Context): Notification {
            val channel = NotificationChannel(CHECK_CHANNEL_ID, "알람 준비", NotificationManager.IMPORTANCE_LOW).apply {
                description = "알람 시각에 집에 있는지 확인하는 동안 잠깐 표시됩니다."
                setShowBadge(false)
            }
            createChannel(context, channel)
            return NotificationCompat.Builder(context, CHECK_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("알람 준비 중")
                .setContentText("집에 있는지 확인하고 있어요.")
                .setOngoing(true)
                .build()
        }

        private fun buildAlarmNotification(context: Context, text: String): Notification {
            val channel = NotificationChannel(CHANNEL_ID, "알람", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "기상 알람이 울릴 때 표시됩니다."
                setSound(null, null) // 소리는 MediaPlayer로 직접 재생한다
                setShowBadge(false)
            }
            createChannel(context, channel)

            // 잠금 화면이거나 화면이 꺼져 있으면 전체 화면으로, 사용 중이면 헤드업 알림으로 뜬다
            val openAlarm = PendingIntent.getActivity(
                context, 0,
                Intent(context, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("기상 알람")
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true)
                .setContentIntent(openAlarm)
                .setFullScreenIntent(openAlarm, true)
                .build()
        }
    }
}
