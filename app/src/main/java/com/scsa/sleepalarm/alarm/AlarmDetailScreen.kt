package com.scsa.sleepalarm.alarm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * 알람 상세 (B, F3). [alarmId]가 0이면 새 알람.
 *
 * TODO(B2): 휠 시각 선택, 요일(월~일 복수 선택), 레이블, 알람음
 * TODO(B4): 기상 태그 선택(1개 이상 필수)
 * 지금은 목록을 확인할 수 있도록 현재 시각과 첫 번째 기상 태그로 저장만 한다.
 */
@Composable
fun AlarmDetailScreen(alarmId: Long, onClose: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onClose)

    val app = LocalContext.current.applicationContext as SleepAlarmApp
    val tags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val wakeTags = tags.filter { it.type == TagType.WAKE }
    val scope = rememberCoroutineScope()
    val isNew = alarmId == 0L

    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(if (isNew) "알람 추가" else "알람 수정", style = MaterialTheme.typography.headlineMedium)
        Text(
            "시각·요일·알람음 선택(B2)과 태그 선택(B4)은 다음 단계에서 만듭니다. " +
                "지금은 현재 시각과 첫 번째 기상 태그로 저장합니다.",
            style = MaterialTheme.typography.bodyMedium,
        )

        Button(
            onClick = {
                scope.launch {
                    val now = LocalTime.now()
                    val old = if (isNew) null else app.alarmRepository.get(alarmId)
                    app.alarmRepository.save(
                        Alarm(
                            id = alarmId,
                            hour = now.hour,
                            minute = now.minute,
                            days = old?.days ?: emptySet(),
                            label = old?.label ?: "알람",
                            enabled = true,
                            soundUri = old?.soundUri,
                            tagIds = old?.tagIds ?: setOf(wakeTags.first().id),
                        )
                    )
                    app.alarmScheduler.rescheduleAll()
                    onClose()
                }
            },
            enabled = wakeTags.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("현재 시각으로 저장 (임시)") }

        if (!isNew) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        app.alarmRepository.delete(alarmId)
                        app.alarmScheduler.rescheduleAll()
                        onClose()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("알람 삭제") }
        }

        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("취소") }
    }
}
