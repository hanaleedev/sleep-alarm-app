package com.scsa.sleepalarm.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 테스트 카드의 빠른 알람. M3 전에 카드와 함께 없앤다 */
private const val TEST_ALARM_DELAY_SECONDS = 5L

private val alarmTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("M월 d일 hh:mm:ss a", Locale.US)

/** 알람 탭 아래의 테스트 카드(B). 다음 예약 시각, 5초 뒤 알람, 취소. 권한 경고는 AlarmWarnings로 옮겼다. TODO(M3 전): 제거 */
@Composable
fun AlarmSettingsSection(scheduler: AndroidAlarmScheduler, modifier: Modifier = Modifier) {
    val nextAlarm by scheduler.nextAlarm.collectAsStateWithLifecycle()

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("테스트 (시연 전 제거)", style = MaterialTheme.typography.titleMedium)
            Text(
                nextAlarm?.let { "다음 알람: ${it.atZone(ZoneId.systemDefault()).format(alarmTimeFormat)}" }
                    ?: "예약된 알람이 없습니다."
            )
            Button(
                onClick = { scheduler.scheduleTest(Instant.now().plusSeconds(TEST_ALARM_DELAY_SECONDS)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("${TEST_ALARM_DELAY_SECONDS}초 뒤 알람 (테스트)") }
            OutlinedButton(
                onClick = { scheduler.cancelTest() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("테스트 알람 취소") }
        }
    }
}
