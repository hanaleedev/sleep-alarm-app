package com.scsa.sleepalarm.alarm

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.beacon.message
import com.scsa.sleepalarm.beacon.settingsIntent
import com.scsa.sleepalarm.core.BeaconProblem

/** Android 14 이상에서는 사용자가 전체 화면 알림을 끌 수 있다. 13 이하는 항상 true. */
fun Context.canUseFullScreenIntent(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

/**
 * 알람이 제대로 울리지 않게 만드는 설정을 알람 목록 위에 경고로 보여 준다.
 * 설정 화면에서 돌아오면 다시 확인한다. 모두 정상이면 아무것도 그리지 않는다.
 */
@Composable
fun AlarmWarnings(scheduler: AndroidAlarmScheduler, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var canSchedule by remember { mutableStateOf(scheduler.canScheduleExact()) }
    var canFullScreen by remember { mutableStateOf(context.canUseFullScreenIntent()) }
    var canNotify by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val homeBeacon = (context.applicationContext as SleepAlarmApp).homeBeacon
    var beaconProblem by remember { mutableStateOf(homeBeacon.problem()) }

    LifecycleResumeEffect(Unit) {
        canSchedule = scheduler.canScheduleExact()
        canFullScreen = context.canUseFullScreenIntent()
        canNotify = NotificationManagerCompat.from(context).areNotificationsEnabled()
        beaconProblem = homeBeacon.problem()
        onPauseOrDispose { }
    }

    val beaconWarning = beaconProblem
    if (canSchedule && canFullScreen && canNotify && beaconWarning == null) return

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!canSchedule) {
                Warning(
                    text = "정확한 알람 권한이 꺼져 있어 알람을 예약할 수 없어요.",
                    button = "알람 권한 설정",
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.packageUri())
                        )
                    },
                )
            }
            if (!canNotify) {
                Warning(
                    text = "알림이 꺼져 있어 알람이 울릴 때 화면이 뜨지 않을 수 있어요. 소리는 울려요.",
                    button = "알림 설정",
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        )
                    },
                )
            }
            if (beaconWarning != null) {
                Warning(
                    text = "${beaconWarning.message()} 이대로면 태그 없이 버튼으로 끄는 기본 알람으로 울려요.",
                    button = beaconWarning.settingsLabel(),
                    onClick = {
                        // 비콘 등록은 앱 설정 탭에서 한다
                        if (beaconWarning == BeaconProblem.NOT_REGISTERED) onOpenSettings()
                        else context.startActivity(beaconWarning.settingsIntent(context))
                    },
                )
            }
            if (!canFullScreen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Warning(
                    text = "전체 화면 알림 권한이 꺼져 있어 잠금 화면에 알람 화면이 뜨지 않아요. 소리는 울려요.",
                    button = "전체 화면 알림 설정",
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, context.packageUri())
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun Warning(text: String, button: String, onClick: () -> Unit) {
    Text(text, color = MaterialTheme.colorScheme.onErrorContainer)
    TextButton(onClick = onClick) { Text(button) }
}

private fun Context.packageUri(): Uri = Uri.fromParts("package", packageName, null)

private fun BeaconProblem.settingsLabel(): String = when (this) {
    BeaconProblem.BLUETOOTH_OFF -> "블루투스 설정"
    BeaconProblem.LOCATION_OFF -> "위치 설정"
    BeaconProblem.NOT_REGISTERED -> "비콘 등록하러 가기"
    else -> "앱 설정"
}

