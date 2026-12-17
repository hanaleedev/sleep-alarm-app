package com.scsa.sleepalarm.sleep

import com.scsa.sleepalarm.ui.theme.transparentListItemColors
import androidx.annotation.DrawableRes
import androidx.compose.foundation.shape.CircleShape
import com.scsa.sleepalarm.ui.theme.bbeonCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.ui.theme.BbeonTheme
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
/** 기록 목록 한 쪽에 보여 줄 기록 수 */
private const val RECORDS_PER_PAGE = 3

/**
 * 수면 탭 (A): "통계"(기간별 통계·그래프)와 "기록"(목록과 추가·수정).
 * 수면 스케줄(목표 취침 알림)은 알람 탭으로 옮겼다. 수면 중에는 폰을 보지 않으므로 현재 상태 카드는 두지 않는다.
 */
@Composable
fun SleepTabScreen(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as SleepAlarmApp
    val zone = remember { ZoneId.systemDefault() }
    val history by remember { app.sleepRepository.history() }.collectAsStateWithLifecycle(emptyList())

    var editingId by rememberSaveable { mutableLongStateOf(NOT_EDITING) }
    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }
    var anchor by rememberSaveable { mutableStateOf(LocalDate.now()) }
    // 기록 목록 쪽 번호(0부터). 한 쪽에 RECORDS_PER_PAGE개씩 보여 준다
    var recordPage by rememberSaveable { mutableIntStateOf(0) }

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
        Text("통계", style = MaterialTheme.typography.titleLarge)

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
            AddButton(onClick = { editingId = NEW_RECORD })
        }
        if (completed.isNotEmpty()) {
            val pageCount = (completed.size + RECORDS_PER_PAGE - 1) / RECORDS_PER_PAGE
            // 기록을 지워 쪽 수가 줄면 마지막 쪽으로 맞춘다
            val page = recordPage.coerceIn(0, pageCount - 1)
            BbeonCard(modifier = Modifier.fillMaxWidth()) {
                completed.drop(page * RECORDS_PER_PAGE).take(RECORDS_PER_PAGE).forEach { record ->
                    RecordRow(record, zone, onClick = { editingId = record.id })
                }
            }
            if (pageCount > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { recordPage = page - 1 }, enabled = page > 0) {
                        Text("‹", style = MaterialTheme.typography.headlineSmall)
                    }
                    Text(
                        "${page + 1} / $pageCount",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { recordPage = page + 1 }, enabled = page < pageCount - 1) {
                        Text("›", style = MaterialTheme.typography.headlineSmall)
                    }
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

/** 기록 추가 버튼. 알람 탭의 알람 추가 버튼과 같은 모양(배경에 가까운 둥근 버튼에 포인트 색 +) */
@Composable
private fun AddButton(onClick: () -> Unit) {
    val colors = BbeonTheme.colors
    Box(
        modifier = Modifier
            .size(36.dp)
            .bbeonCard(colors, shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_add),
            contentDescription = "기록 추가",
            tint = colors.primary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun RecordRow(record: SleepRecord, zone: ZoneId, onClick: () -> Unit) {
    val woke = record.wokeAt!!.atZone(zone)
    val started = record.startedAt?.atZone(zone)
    val length = started?.let { Duration.between(it, woke) }?.takeIf { !it.isNegative }
    ListItem(
        colors = transparentListItemColors(),
        headlineContent = { Text(formatDayTitle(woke.toLocalDate())) },
        // 달 아이콘 + 취침 시각, 해 아이콘 + 기상 시각
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 시각 칸 너비를 고정해 취침 기록이 없어도 해 아이콘과 기상 시각 위치가 줄마다 같다
                TimeWithIcon(R.drawable.ic_moon, started?.let { formatClock(it.toLocalTime()) }.orEmpty())
                Spacer(Modifier.width(10.dp))
                TimeWithIcon(R.drawable.ic_sun, formatClock(woke.toLocalTime()))
            }
        },
        trailingContent = { Text(length?.let(::formatSleepDuration) ?: "측정 불가") },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun TimeWithIcon(@DrawableRes icon: Int, text: String) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(14.dp),
    )
    Spacer(Modifier.width(4.dp))
    // 기록이 없으면 빈칸으로 두되 자리는 그대로 차지한다
    Text(text, maxLines = 1, modifier = Modifier.width(TIME_TEXT_WIDTH))
}

/** "오후 12:00"이 들어가는 시각 칸 너비 */
private val TIME_TEXT_WIDTH = 76.dp

private fun StatsPeriod.label(): String = when (this) {
    StatsPeriod.DAY -> "일"
    StatsPeriod.WEEK -> "주"
    StatsPeriod.MONTH -> "월"
    StatsPeriod.YEAR -> "년"
}
