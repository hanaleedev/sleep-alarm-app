package com.scsa.sleepalarm.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 알람 탭 (B). B1에서 알람 목록(시각 순, 토글, 우상단 +)으로 바꾼다.
 * 그 전까지는 v1의 "1분 뒤 알람" 테스트 카드를 보여 준다.
 */
@Composable
fun AlarmTabScreen(scheduler: AndroidAlarmScheduler, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("알람", style = MaterialTheme.typography.headlineMedium)
        Text("알람 목록은 B1에서 만듭니다. 아래는 테스트용입니다.", style = MaterialTheme.typography.bodyMedium)
        AlarmSettingsSection(scheduler = scheduler)
    }
}
