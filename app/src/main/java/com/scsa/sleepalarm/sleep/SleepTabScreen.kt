package com.scsa.sleepalarm.sleep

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
import com.scsa.sleepalarm.core.SleepState

/** 수면 탭 (A). A6에서 상태, 내 스케줄, 통계·그래프, 기록 목록을 채운다. */
@Composable
fun SleepTabScreen(state: SleepState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("수면", style = MaterialTheme.typography.headlineMedium)
        Text("현재 상태: ${state.label()}", style = MaterialTheme.typography.titleLarge)
        Text("수면 통계와 기록은 A5·A6에서 만듭니다.", style = MaterialTheme.typography.bodyMedium)
    }
}

fun SleepState.label(): String = when (this) {
    SleepState.IDLE -> "대기"
    SleepState.SLEEPING -> "수면 중"
    SleepState.RINGING -> "알람 울림"
}
