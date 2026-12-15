package com.scsa.sleepalarm.alarm

import android.content.Intent
import android.net.Uri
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val alarmTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("M월 d일 a h:mm:ss", Locale.KOREAN)

/** 알람 설정 화면(B). B1: 1분 뒤 알람과 취소. 시각 선택은 B5에서 추가한다. */
@Composable
fun AlarmSettingsSection(scheduler: AndroidAlarmScheduler, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val nextAlarm by scheduler.nextAlarm.collectAsStateWithLifecycle()
    var canSchedule by remember { mutableStateOf(scheduler.canScheduleExact()) }

    // 설정 화면에서 돌아오면 권한을 다시 확인한다
    LifecycleResumeEffect(Unit) {
        canSchedule = scheduler.canScheduleExact()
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
        }
    }
}
