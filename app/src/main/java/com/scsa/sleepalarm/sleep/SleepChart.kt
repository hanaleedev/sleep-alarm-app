package com.scsa.sleepalarm.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.scsa.sleepalarm.alarm.koreanShort
import java.time.Duration

/** 그래프 세로축 최소 높이. 이보다 긴 수면이 있으면 그 값에 맞춘다 */
private val MIN_SCALE: Duration = Duration.ofHours(8)

/**
 * 월간 그래프의 칸 수. 달마다 날짜 수가 달라도 간격이 같도록 31칸에 고정하고,
 * 눈금 5의 왼쪽 여백(4칸 반)과 30의 오른쪽 여백이 같도록 끝에 빈칸 3개를 둔다.
 */
private const val MONTH_SLOTS = 31 + 3

/** 수면 시간 막대 그래프. 주: 요일 7개, 월: 날짜별, 년: 월별 평균 */
@Composable
fun SleepBarChart(bars: List<StatsBar>, period: StatsPeriod, modifier: Modifier = Modifier) {
    if (bars.isEmpty()) return
    val scaleSeconds = maxOf(MIN_SCALE.seconds, bars.maxOf { it.sleep?.seconds ?: 0L }).toFloat()
    val barColor = MaterialTheme.colorScheme.primary
    val lineColor = MaterialTheme.colorScheme.outlineVariant

    val slots = if (period == StatsPeriod.MONTH) MONTH_SLOTS else bars.size

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(top = 4.dp),
        ) {
            val slot = size.width / slots
            val barWidth = slot * 0.6f
            bars.forEachIndexed { i, bar ->
                val seconds = bar.sleep?.seconds ?: return@forEachIndexed
                val h = size.height * (seconds / scaleSeconds)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(i * slot + (slot - barWidth) / 2, size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 4, barWidth / 4),
                )
            }
            drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            repeat(slots) { i ->
                // 월간은 칸이 좁아 두 자리 숫자가 잘린다. 칸 폭에 가두지 않고 막대 가운데 기준으로 양옆 빈칸까지 쓴다
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = bars.getOrNull(i)?.let { barLabel(it, period) }.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        softWrap = false,
                        modifier = Modifier.wrapContentWidth(unbounded = true),
                    )
                }
            }
        }
    }
}

private fun barLabel(bar: StatsBar, period: StatsPeriod): String = when (period) {
    StatsPeriod.WEEK -> bar.date.dayOfWeek.koreanShort()
    // 날짜가 많아 5일 간격(5, 10, 15, 20, 25, 30)만 표시한다
    StatsPeriod.MONTH -> bar.date.dayOfMonth.let { if (it % 5 == 0) "$it" else "" }
    StatsPeriod.YEAR -> "${bar.date.monthValue}"
    StatsPeriod.DAY -> ""
}
