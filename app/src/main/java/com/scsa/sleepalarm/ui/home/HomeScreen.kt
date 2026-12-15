package com.scsa.sleepalarm.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.scsa.sleepalarm.core.SleepState

/** 초기 세팅용 홈 화면. A2/A6에서 비콘 정보, 감시 버튼, 기록 보기를 채운다. */
@Composable
fun HomeScreen(
    state: SleepState,
    permissionsOk: Boolean,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("수면 알람", style = MaterialTheme.typography.headlineMedium)
        Text("현재 상태: ${state.label()}", style = MaterialTheme.typography.titleLarge)
        if (!permissionsOk) {
            Text("필요한 권한이 허용되지 않아 비콘 감지와 알림이 동작하지 않습니다.", color = MaterialTheme.colorScheme.error)
        }
        OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
            Text("권한 및 기기 설정 확인")
        }
    }
}

fun SleepState.label(): String = when (this) {
    SleepState.IDLE -> "대기"
    SleepState.BEDTIME_WATCH -> "취침 감시 중"
    SleepState.SLEEPING -> "수면 중"
    SleepState.RINGING -> "알람 울림"
}
