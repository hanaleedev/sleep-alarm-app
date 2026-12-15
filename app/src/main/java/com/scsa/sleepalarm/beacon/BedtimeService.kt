package com.scsa.sleepalarm.beacon

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.scsa.sleepalarm.MainActivity
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.SleepStateStore
import com.scsa.sleepalarm.core.ZoneState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * 취침 감시 서비스. 비콘 존을 판정하고, 침대 근처에서 화면이 켜져 있으면 취침 경고를 보낸다.
 *
 * - 앱이 화면에 보일 때 [start]로 시작한다(location 타입은 백그라운드에서 시작할 수 없음).
 * - 상태가 BEDTIME_WATCH가 아니게 되면(감시 중지, NFC #1, 알람 울림) 스스로 멈춘다.
 */
class BedtimeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val warningPolicy = BedtimeWarningPolicy()

    private var watching = false
    private var screenOn = false
    private var status = BeaconStatus()
    private var notificationText = ""
    private var screenReceiver: BroadcastReceiver? = null

    private val stateStore: SleepStateStore
        get() = (application as SleepAlarmApp).stateStore

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Log.d(AppConfig.LOG_TAG, "알림에서 감시 중지")
            if (stateStore.state.value == SleepState.BEDTIME_WATCH) stateStore.set(SleepState.IDLE)
            stopWatching()
            return START_NOT_STICKY
        }

        // startForegroundService로 시작했으므로 가장 먼저 startForeground를 부른다
        if (!startInForeground()) {
            stopWatching()
            return START_NOT_STICKY
        }
        if (watching) return START_NOT_STICKY

        val state = stateStore.state.value
        if (state != SleepState.IDLE && state != SleepState.BEDTIME_WATCH) {
            Log.d(AppConfig.LOG_TAG, "현재 상태($state)에서는 감시하지 않음")
            stopWatching()
            return START_NOT_STICKY
        }

        startWatching()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        screenReceiver?.let { unregisterReceiver(it) }
        screenReceiver = null
        watching = false
        isRunning = false
        Log.d(AppConfig.LOG_TAG, "취침 감시 종료")
        super.onDestroy()
    }

    private fun startWatching() {
        watching = true
        isRunning = true
        stateStore.set(SleepState.BEDTIME_WATCH)
        screenOn = getSystemService(PowerManager::class.java).isInteractive
        registerScreenReceiver()
        Log.d(AppConfig.LOG_TAG, "취침 감시 시작 (화면 켜짐=$screenOn)")

        scope.launch {
            stateStore.state.collect { state ->
                if (state != SleepState.BEDTIME_WATCH) {
                    Log.d(AppConfig.LOG_TAG, "상태가 $state(으)로 바뀌어 감시를 멈춤")
                    stopWatching()
                }
            }
        }
        scope.launch {
            BeaconScanner(this@BedtimeService).statusFlow().collect { onStatus(it) }
        }
    }

    private fun stopWatching() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun onStatus(new: BeaconStatus) {
        if (new.zone != status.zone) Log.d(AppConfig.LOG_TAG, "존: ${status.zone} -> ${new.zone}")
        status = new
        updateWatchNotification()
        maybeWarn()
    }

    private fun maybeWarn() {
        if (warningPolicy.shouldWarn(stateStore.state.value, status.zone, screenOn, Instant.now())) {
            showWarning()
        }
    }

    // 화면 켜짐은 매니페스트가 아니라 여기서 등록한다. 스캔은 화면 상태와 관계없이 계속한다
    private fun registerScreenReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                screenOn = intent.action == Intent.ACTION_SCREEN_ON
                if (screenOn) maybeWarn()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiver = receiver
    }

    // ---- 알림 ----

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(WATCH_CHANNEL_ID, "취침 감시", NotificationManager.IMPORTANCE_LOW).apply {
                description = "취침 감시 중에 표시됩니다."
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(WARNING_CHANNEL_ID, "취침 경고", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "침대에서 휴대폰을 쓰면 알려 줍니다."
            }
        )
    }

    private fun startInForeground(): Boolean = try {
        notificationText = statusText()
        ServiceCompat.startForeground(
            this,
            WATCH_NOTIFICATION_ID,
            buildWatchNotification(notificationText),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
        true
    } catch (e: SecurityException) {
        Log.e(AppConfig.LOG_TAG, "감시 서비스 시작 실패: 권한 없음", e)
        false
    } catch (e: IllegalStateException) {
        // 백그라운드에서 시작하려 한 경우(ForegroundServiceStartNotAllowedException)
        Log.e(AppConfig.LOG_TAG, "감시 서비스 시작 실패", e)
        false
    }

    private fun statusText(): String = when (val scan = status.scan) {
        is BeaconScanState.Unavailable -> "${scan.reason} 해결한 뒤 감시를 다시 시작하세요."
        is BeaconScanState.Failed -> "비콘 검색 실패 (오류 ${scan.errorCode}). 감시를 다시 시작하세요."
        else -> when (status.zone) {
            ZoneState.INSIDE -> "침대 근처에 있어요"
            ZoneState.OUTSIDE -> "침대에서 벗어나 있어요"
            ZoneState.UNKNOWN -> "침대 비콘을 찾는 중"
        }
    }

    private fun updateWatchNotification() {
        val text = statusText()
        if (text == notificationText) return
        notificationText = text
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(this).notify(WATCH_NOTIFICATION_ID, buildWatchNotification(text))
    }

    private fun buildWatchNotification(text: String): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, BedtimeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, WATCH_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("취침 감시 중")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(0, "감시 중지", stop)
            .build()
    }

    private fun showWarning() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(AppConfig.LOG_TAG, "알림 권한이 없어 취침 경고를 보내지 못함")
            return
        }
        val notification = NotificationCompat.Builder(this, WARNING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("잘 시간이에요")
            .setContentText("휴대폰을 내려놓고 침대 옆 태그를 찍어 취침을 시작하세요.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        NotificationManagerCompat.from(this).notify(WARNING_NOTIFICATION_ID, notification)
        Log.d(AppConfig.LOG_TAG, "취침 경고 알림")
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val WATCH_CHANNEL_ID = "bedtime_watch"
        private const val WARNING_CHANNEL_ID = "bedtime_warning"
        private const val WATCH_NOTIFICATION_ID = 2001
        private const val WARNING_NOTIFICATION_ID = 2002
        private const val ACTION_STOP = "com.scsa.sleepalarm.action.STOP_BEDTIME_WATCH"

        /** 같은 프로세스 안에서 서비스가 감시 중인지 */
        @Volatile
        var isRunning = false
            private set

        /** 감시를 시작할 수 없는 이유. 시작할 수 있으면 null */
        fun startProblem(context: Context): String? {
            BeaconScanner(context).unavailableReason()?.let { return it }
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                return "알림이 꺼져 있어 취침 경고를 보낼 수 없습니다."
            }
            return null
        }

        /** 앱이 화면에 보일 때만 호출한다. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, BedtimeService::class.java))
        }
    }
}
