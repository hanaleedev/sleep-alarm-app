package com.scsa.sleepalarm.alarm

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.launch

/** 새 알람을 연다는 뜻의 editingId 값 */
private const val NEW_ALARM_ID = 0L

/**
 * 알람 탭 (B, F2). 알람 목록을 하루 중 시각 순으로 보여 주고, + 또는 줄을 누르면 알람 상세를 연다.
 * 상세 화면은 상태로 전환하고 BackHandler로 닫는다.
 */
@Composable
fun AlarmTabScreen(
    scheduler: AndroidAlarmScheduler,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as SleepAlarmApp
    val alarms by remember { app.alarmRepository.alarms() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val hasWakeTag = tags.any { it.type == TagType.WAKE }
    val scope = rememberCoroutineScope()

    // null이면 목록, NEW_ALARM_ID면 새 알람, 그 외는 수정할 알람 ID
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }

    val editing = editingId
    if (editing != null) {
        AlarmDetailScreen(alarmId = editing, onClose = { editingId = null }, modifier = modifier)
        return
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("알람", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { editingId = NEW_ALARM_ID }) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = "알람 추가")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
        ) {
            item {
                AlarmWarnings(
                    scheduler = scheduler,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            if (!hasWakeTag) {
                item { NoWakeTagCard(onOpenSettings = onOpenSettings) }
            }
            if (alarms.isEmpty()) {
                item {
                    Text(
                        "알람이 없어요.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }

            items(alarms, key = { it.id }) { alarm ->
                AlarmRow(
                    alarm = alarm,
                    onClick = { editingId = alarm.id },
                    onToggle = { enabled ->
                        scope.launch {
                            app.alarmRepository.setEnabled(alarm.id, enabled)
                            scheduler.rescheduleAll()
                        }
                    },
                )
                HorizontalDivider()
            }

            // TODO(M3 전): 테스트 카드 제거. B3 전에는 이 카드로 소리·화면을 확인한다
            item { AlarmSettingsSection(scheduler = scheduler, modifier = Modifier.padding(top = 32.dp)) }
        }
    }
}

@Composable
private fun AlarmRow(alarm: Alarm, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(formatAlarmTime(alarm.hour, alarm.minute), style = MaterialTheme.typography.displaySmall, color = color)
            // 반복 요일, 태그 없는 알람은 "기본 알람"
            val sub = listOfNotNull(
                formatDays(alarm.days).ifEmpty { null },
                "기본 알람".takeIf { alarm.tagIds.isEmpty() },
            ).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = color)
            }
        }
        Switch(checked = alarm.enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun NoWakeTagCard(onOpenSettings: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("등록된 기상 태그가 없어요.", style = MaterialTheme.typography.titleMedium)
            Text(
                "지금은 끄기 버튼으로 끄는 기본 알람만 만들 수 있어요. 기상 태그를 등록하면 태그를 찍어야만 꺼지는 알람을 만들 수 있어요.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("태그 등록하러 가기") }
        }
    }
}
