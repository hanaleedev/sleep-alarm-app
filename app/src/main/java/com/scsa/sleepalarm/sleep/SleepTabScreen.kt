package com.scsa.sleepalarm.sleep

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.SleepRecord
import com.scsa.sleepalarm.core.SleepState
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/** 기록 편집 화면 상태: 닫힘 */
private const val NOT_EDITING = -1L
/** 기록 편집 화면 상태: 새 기록 */
private const val NEW_RECORD = 0L

/** 수면 탭 (A): 현재 상태, 기간별 통계·그래프, 기록 목록과 추가·수정. 목표 취침 알림은 A7. */
@Composable
fun SleepTabScreen(state: SleepState, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as SleepAlarmApp
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val history by remember { app.sleepRepository.history() }.collectAsStateWithLifecycle(emptyList())

    var editingId by rememberSaveable { mutableLongStateOf(NOT_EDITING) }
    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }
    var anchor by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var showSchedule by rememberSaveable { mutableStateOf(false) }

    if (showSchedule) {
        ScheduleScreen(onBack = { showSchedule = false }, modifier = modifier)
        return
    }
    if (editingId != NOT_EDITING) {
        RecordEditScreen(
            record = history.firstOrNull { it.id == editingId },
            onDone = { editingId = NOT_EDITING },
            modifier = modifier,
        )
        return
    }

    val inProgress = history.firstOrNull { it.wokeAt == null }
    val completed = history.filter { it.wokeAt != null }
    val stats = remember(history, period, anchor) { periodStats(history, period, anchor, zone) }
    val canGoNext = stats.endExclusive <= LocalDate.now()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("수면", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { showSchedule = true }) { Text("내 스케줄") }
        }

        StatusCard(state, inProgress, zone, onCancel = { confirmCancel = true })

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    StatsPeriod.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = period == item,
                            onClick = { period = item },
                            shape = SegmentedButtonDefaults.itemShape(index, StatsPeriod.entries.size),
                        ) { Text(item.label()) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { anchor = shiftPeriod(period, anchor, -1) }) { Text("이전") }
                    Text(
                        formatPeriodTitle(period, stats.start),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { anchor = shiftPeriod(period, anchor, 1) }, enabled = canGoNext) { Text("다음") }
                }
                val prefix = if (period == StatsPeriod.DAY) "" else "평균 "
                StatLine("${prefix}수면 시간", stats.avgSleep?.let(::formatSleepDuration))
                StatLine("${prefix}취침 시각", stats.avgBedtime?.let(::formatClock))
                StatLine("${prefix}기상 시각", stats.avgWakeTime?.let(::formatClock))
                SleepBarChart(stats.bars, period, modifier = Modifier.fillMaxWidth())
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("기록", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { editingId = NEW_RECORD }) { Text("기록 추가") }
        }
        if (completed.isEmpty()) {
            Text("아직 기록이 없어요. 침대 태그를 찍고 자거나, 기록을 직접 추가해 주세요.", style = MaterialTheme.typography.bodyMedium)
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            completed.forEach { record ->
                RecordRow(record, zone, onClick = { editingId = record.id })
            }
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("취침 취소") },
            text = { Text("진행 중인 수면 기록을 지우고 대기 상태로 돌아가요.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    // 알람이 울리는 중에는 상태를 바꾸지 않는다
                    if (app.stateStore.state.value == SleepState.SLEEPING) app.stateStore.set(SleepState.IDLE)
                    scope.launch { app.sleepRepository.cancelSleep() }
                }) { Text("취침 취소") }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("닫기") } },
        )
    }
}

@Composable
private fun StatusCard(state: SleepState, inProgress: SleepRecord?, zone: ZoneId, onCancel: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val startedAt = inProgress?.startedAt?.atZone(zone)?.toLocalTime()
            Text(
                when {
                    state == SleepState.SLEEPING && startedAt != null -> "${formatClock(startedAt)}부터 수면 중"
                    else -> state.label()
                },
                style = MaterialTheme.typography.titleLarge,
            )
            when (state) {
                SleepState.IDLE -> Text("침대 태그를 찍으면 수면을 시작해요.", style = MaterialTheme.typography.bodyMedium)
                SleepState.SLEEPING -> TextButton(onClick = onCancel) { Text("취침 취소") }
                SleepState.RINGING -> Text("기상 태그를 찍어 알람을 꺼 주세요.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String?) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value ?: "-", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun RecordRow(record: SleepRecord, zone: ZoneId, onClick: () -> Unit) {
    val woke = record.wokeAt!!.atZone(zone)
    val started = record.startedAt?.atZone(zone)
    val times = "${started?.let { formatClock(it.toLocalTime()) } ?: "취침 기록 없음"} → ${formatClock(woke.toLocalTime())}"
    val length = started?.let { Duration.between(it, woke) }?.takeIf { !it.isNegative }
    ListItem(
        headlineContent = { Text(formatDayTitle(woke.toLocalDate())) },
        supportingContent = { Text(if (record.manual) "$times · 직접 입력" else times) },
        trailingContent = { Text(length?.let(::formatSleepDuration) ?: "측정 안 함") },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

private fun StatsPeriod.label(): String = when (this) {
    StatsPeriod.DAY -> "일"
    StatsPeriod.WEEK -> "주"
    StatsPeriod.MONTH -> "월"
    StatsPeriod.YEAR -> "년"
}

fun SleepState.label(): String = when (this) {
    SleepState.IDLE -> "대기 중"
    SleepState.SLEEPING -> "수면 중"
    SleepState.RINGING -> "알람 울림"
}
