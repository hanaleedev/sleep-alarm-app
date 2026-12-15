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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.nfc.TagRegisterActivity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val alarmTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("M월 d일 a h:mm:ss", Locale.KOREAN)

/** Android 14 이상에서는 사용자가 전체 화면 알림을 끌 수 있다. 13 이하는 항상 true. */
fun Context.canUseFullScreenIntent(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

private fun Context.openFullScreenIntentSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startActivity(
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.fromParts("package", packageName, null))
        )
    }
}

/** 알람 설정 화면(B). B1: 1분 뒤 알람과 취소. 시각 선택은 B5에서 추가한다. */
@Composable
fun AlarmSettingsSection(scheduler: AndroidAlarmScheduler, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val nextAlarm by scheduler.nextAlarm.collectAsStateWithLifecycle()
    var canSchedule by remember { mutableStateOf(scheduler.canScheduleExact()) }
    var canFullScreen by remember { mutableStateOf(context.canUseFullScreenIntent()) }

    // 설정 화면에서 돌아오면 권한을 다시 확인한다
    LifecycleResumeEffect(Unit) {
        canSchedule = scheduler.canScheduleExact()
        canFullScreen = context.canUseFullScreenIntent()
        onPauseOrDispose { }
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("알람", style = MaterialTheme.typography.titleLarge)
            Text(
                nextAlarm?.let { "다음 알람: ${it.atZone(ZoneId.systemDefault()).format(alarmTimeFormat)}" }
                    ?: "예약된 알람이 없습니다."
            )

            if (!canSchedule) {
                Text("정확한 알람 권한이 꺼져 있어 알람을 예약할 수 없습니다.", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))
                    )
                }) { Text("알람 권한 설정") }
            }

            if (!canFullScreen) {
                Text(
                    "전체 화면 알림 권한이 꺼져 있어 잠금 화면에 알람 화면이 뜨지 않습니다. 소리는 울립니다.",
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = {
                    context.openFullScreenIntentSettings()
                }) { Text("전체 화면 알림 설정") }
            }

            Button(
                onClick = { scheduler.schedule(Instant.now().plusSeconds(60)) },
                enabled = canSchedule,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("1분 뒤 알람") }
            OutlinedButton(
                onClick = { scheduler.cancel() },
                enabled = nextAlarm != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("알람 취소") }
            TextButton(
                onClick = { context.startActivity(Intent(context, TagRegisterActivity::class.java)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("NFC 태그 등록") }
        }
    }
}
