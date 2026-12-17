package com.scsa.sleepalarm.sleep

import com.scsa.sleepalarm.ui.theme.transparentListItemColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.scsa.sleepalarm.ui.theme.BbeonCard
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
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/** 기록 편집 화면 상태: 닫힘 */
private const val NOT_EDITING = -1L
/** 기록 편집 화면 상태: 새 기록 */
private const val NEW_RECORD = 0L

/**
 * 수면 탭 (A): 기간별 통계·그래프, 기록 목록과 추가·수정, 내 스케줄(목표 취침 알림).
 * 수면 중에는 폰을 보지 않으므로 현재 상태 카드는 두지 않는다.
 */
@Composable
fun SleepTabScreen(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as SleepAlarmApp
    val zone = remember { ZoneId.systemDefault() }
    val history by remember { app.sleepRepository.history() }.collectAsStateWithLifecycle(emptyList())

    var editingId by rememberSaveable { mutableLongStateOf(NOT_EDITING) }
    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }
    var anchor by rememberSaveable { mutableStateOf(LocalDate.now()) }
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

        BbeonCard(modifier = Modifier.fillMaxWidth()) {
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
        if (completed.isNotEmpty()) {
            BbeonCard(modifier = Modifier.fillMaxWidth()) {
                completed.forEach { record ->
                    RecordRow(record, zone, onClick = { editingId = record.id })
                }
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
        colors = transparentListItemColors(),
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
