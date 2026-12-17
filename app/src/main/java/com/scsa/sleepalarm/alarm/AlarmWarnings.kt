package com.scsa.sleepalarm.alarm

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.beacon.DeviceStateEffect
import com.scsa.sleepalarm.beacon.beaconProblem
import com.scsa.sleepalarm.beacon.message
import com.scsa.sleepalarm.beacon.settingsIntent
import com.scsa.sleepalarm.core.BeaconProblem
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.ui.theme.WarningCard
import com.scsa.sleepalarm.ui.theme.WarningItem

/** Android 14 이상에서는 사용자가 전체 화면 알림을 끌 수 있다. 13 이하는 항상 true. */
fun Context.canUseFullScreenIntent(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

/**
 * 알람이 제대로 울리지 않게 만드는 설정을 알람 목록 위에 경고로 보여 준다.
 * 태그로 끄는 데 필요한 것(비콘 등록, 블루투스·위치·권한, NFC, 기상 태그)도 빠지면 알려 준다.
 * 비콘 등록은 [onOpenBeacon], 기상 태그 등록은 [onRegisterTag]로 앱 안의 설정 화면을 연다.
 * 블루투스·위치·NFC를 켜고 끄면 바로 다시 확인한다([DeviceStateEffect]). 모두 정상이면 아무것도 그리지 않는다.
 */
@Composable
fun AlarmWarnings(
    scheduler: AndroidAlarmScheduler,
    onOpenBeacon: () -> Unit,
    onRegisterTag: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext as SleepAlarmApp
    var canSchedule by remember { mutableStateOf(scheduler.canScheduleExact()) }
    var canFullScreen by remember { mutableStateOf(context.canUseFullScreenIntent()) }
    var canNotify by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val beacon by app.homeBeacon.beacon.collectAsState()
    // 비콘 등록 여부와 따로 본다. 등록 전에도 블루투스·위치·권한 문제를 알려 준다
    var beaconProblem by remember { mutableStateOf(context.beaconProblem(background = true)) }
    val nfcAdapter = remember { NfcAdapter.getDefaultAdapter(context) }
    var nfcOn by remember { mutableStateOf(nfcAdapter?.isEnabled == true) }
    // 불러오기 전(null)에는 "기상 태그 없음"을 보여 주지 않는다
    val tags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle<List<NfcTag>?>(null)
    val noWakeTag = tags?.none { it.type == TagType.WAKE } == true

    DeviceStateEffect {
        canSchedule = scheduler.canScheduleExact()
        canFullScreen = context.canUseFullScreenIntent()
        canNotify = NotificationManagerCompat.from(context).areNotificationsEnabled()
        beaconProblem = context.beaconProblem(background = true)
        nfcOn = nfcAdapter?.isEnabled == true
    }

    val problem = beaconProblem
    val warnings = buildList {
        if (!canSchedule) {
            add(WarningItem(
                text = "정확한 알람 권한이 꺼져 있어 알람을 예약할 수 없어요.",
                button = "알람 권한 설정",
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.packageUri()))
                },
            ))
        }
        if (!canNotify) {
            add(WarningItem(
                text = "알림이 꺼져 있어 알람이 울릴 때 화면이 뜨지 않을 수 있어요. 소리는 울려요.",
                button = "알림 설정",
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                },
            ))
        }
        if (nfcAdapter == null) {
            add(WarningItem("이 기기는 NFC를 지원하지 않아 태그로 알람을 끌 수 없어요."))
        } else if (!nfcOn) {
            add(WarningItem(
                text = "NFC가 꺼져 있어 기상 태그를 읽을 수 없어요.",
                button = "NFC 설정",
                onClick = { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
            ))
        }
        if (noWakeTag) {
            add(WarningItem(
                text = "등록된 기상 태그가 없어요. 태그를 등록해야 침대 밖에서 찍어 알람을 끌 수 있어요.",
                button = "기상 태그 등록",
                onClick = onRegisterTag,
            ))
        }
        if (beacon == null) {
            add(WarningItem(
                text = "집 비콘이 등록되지 않았어요. 이대로면 태그 없이 버튼으로 끄는 기본 알람으로 울려요.",
                button = "비콘 등록",
                onClick = onOpenBeacon,
            ))
        }
        if (problem != null) {
            add(WarningItem(
                text = "${problem.message()} 이대로면 태그 없이 버튼으로 끄는 기본 알람으로 울려요.",
                button = problem.settingsLabel().takeIf { problem != BeaconProblem.NOT_SUPPORTED },
                onClick = { context.startActivity(problem.settingsIntent(context)) },
            ))
        }
        if (!canFullScreen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            add(WarningItem(
                text = "전체 화면 알림 권한이 꺼져 있어 잠금 화면에 알람 화면이 뜨지 않아요. 소리는 울려요.",
                button = "전체 화면 알림 설정",
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, context.packageUri()))
                },
            ))
        }
    }

    WarningCard(warnings, modifier)
}

private fun Context.packageUri(): Uri = Uri.fromParts("package", packageName, null)

private fun BeaconProblem.settingsLabel(): String = when (this) {
    BeaconProblem.BLUETOOTH_OFF -> "블루투스 설정"
    BeaconProblem.LOCATION_OFF -> "위치 설정"
    else -> "앱 설정"
}
