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
import androidx.compose.material3.Button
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
            if (hasWakeTag) {
                IconButton(onClick = { editingId = NEW_ALARM_ID }) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = "알람 추가")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
        ) {
            item { AlarmWarnings(scheduler = scheduler, modifier = Modifier.padding(bottom = 8.dp)) }
            // TODO(B8): 집 확인이 켜져 있는데 블루투스·위치가 꺼져 있거나 권한이 없으면 경고 카드

            if (!hasWakeTag) {
                item { NoWakeTagCard(onOpenSettings = onOpenSettings) }
            } else if (alarms.isEmpty()) {
                item {
                    Text(
                        "알람이 없어요. 오른쪽 위 +를 눌러 추가하세요.",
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
            val days = formatDays(alarm.days)
            if (days.isNotEmpty()) {
                Text(days, style = MaterialTheme.typography.bodyMedium, color = color)
            }
        }
        Switch(checked = alarm.enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun NoWakeTagCard(onOpenSettings: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("설정에서 기상 태그를 먼저 등록하세요.", style = MaterialTheme.typography.titleMedium)
            Text("알람은 기상 태그를 찍어야만 꺼져요. 태그가 있어야 알람을 만들 수 있어요.")
            Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("설정으로 이동") }
        }
    }
}
