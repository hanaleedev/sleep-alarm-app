package com.scsa.sleepalarm.sleep

import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepRecord
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

// 수면 통계 계산(PRD F8). Android에 의존하지 않는다.
// - 기록은 기상한 날짜(기기 시간대)에 속한다. 진행 중 기록(wokeAt == null)은 제외한다.
// - 기록이 없는 날은 평균에서 뺀다.
// - 취침 시각이 없는 기록은 수면 시간·취침 시각 평균에서 빼고, 기상 시각 평균에는 넣는다.
// - 같은 날 기록이 여러 개면 수면 시간은 합치고, 취침은 가장 늦은 시각, 기상은 가장 이른 시각으로 본다
//   (침대 태그는 마지막으로, 기상 태그는 처음으로 찍은 시각을 쓰는 규칙과 같다).
// - 취침 시각은 BEDTIME_EARLIEST_HOUR 이전이면 다음 날로 보고 비교·평균한다(자정 넘김).

private const val SECONDS_PER_DAY = 24 * 60 * 60

enum class StatsPeriod { DAY, WEEK, MONTH, YEAR }

/** 하루 요약. 그날 기상한 기록이 있을 때만 만든다. */
data class DaySummary(
    val date: LocalDate,
    /** 취침 시각이 있는 기록의 수면 시간 합. 없으면 null */
    val sleep: Duration?,
    /** 가장 늦은 취침 시각. 없으면 null */
    val bedtime: LocalTime?,
    /** 가장 이른 기상 시각 */
    val wakeTime: LocalTime,
)

/** 그래프 막대 하나. 주·월은 하루, 년은 한 달(date는 그 달 1일). 기록이 없으면 sleep == null */
data class StatsBar(val date: LocalDate, val sleep: Duration?)

data class PeriodStats(
    val period: StatsPeriod,
    val start: LocalDate,
    /** 마지막 날 다음 날 */
    val endExclusive: LocalDate,
    val avgSleep: Duration?,
    val avgBedtime: LocalTime?,
    val avgWakeTime: LocalTime?,
    /** DAY는 비어 있다 */
    val bars: List<StatsBar>,
)

/** 기록을 기상 날짜별로 묶는다 */
fun summarizeDays(records: List<SleepRecord>, zone: ZoneId): Map<LocalDate, DaySummary> =
    records
        .filter { it.wokeAt != null }
        .groupBy { it.wokeAt!!.atZone(zone).toLocalDate() }
        .mapValues { (date, dayRecords) ->
            val measured = dayRecords.mapNotNull { r ->
                val start = r.startedAt ?: return@mapNotNull null
                val length = Duration.between(start, r.wokeAt)
                if (length.isNegative || length.isZero) null else start to length
            }
            DaySummary(
                date = date,
                sleep = measured.takeIf { it.isNotEmpty() }?.fold(Duration.ZERO) { sum, m -> sum + m.second },
                bedtime = measured
                    .map { m -> m.first.atZone(zone).toLocalTime() }
                    .maxByOrNull { bedtimeSeconds(it) },
                wakeTime = dayRecords.minOf { it.wokeAt!! }.atZone(zone).toLocalTime(),
            )
        }

/** [anchor]가 속한 기간의 첫날 */
fun periodStart(period: StatsPeriod, anchor: LocalDate): LocalDate = when (period) {
    StatsPeriod.DAY -> anchor
    StatsPeriod.WEEK -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    StatsPeriod.MONTH -> anchor.withDayOfMonth(1)
    StatsPeriod.YEAR -> anchor.withDayOfYear(1)
}

fun periodEndExclusive(period: StatsPeriod, start: LocalDate): LocalDate = when (period) {
    StatsPeriod.DAY -> start.plusDays(1)
    StatsPeriod.WEEK -> start.plusWeeks(1)
    StatsPeriod.MONTH -> start.plusMonths(1)
    StatsPeriod.YEAR -> start.plusYears(1)
}

/** 이전(-1)/다음(+1) 기간의 첫날 */
fun shiftPeriod(period: StatsPeriod, anchor: LocalDate, delta: Long): LocalDate {
    val start = periodStart(period, anchor)
    return when (period) {
        StatsPeriod.DAY -> start.plusDays(delta)
        StatsPeriod.WEEK -> start.plusWeeks(delta)
        StatsPeriod.MONTH -> start.plusMonths(delta)
        StatsPeriod.YEAR -> start.plusYears(delta)
    }
}

/** [anchor]가 속한 기간의 통계 */
fun periodStats(records: List<SleepRecord>, period: StatsPeriod, anchor: LocalDate, zone: ZoneId): PeriodStats {
    val start = periodStart(period, anchor)
    val end = periodEndExclusive(period, start)
    val days = summarizeDays(records, zone).filterKeys { it >= start && it < end }
    val summaries = days.values

    val bars = when (period) {
        StatsPeriod.DAY -> emptyList()
        StatsPeriod.WEEK, StatsPeriod.MONTH ->
            generateSequence(start) { it.plusDays(1) }.takeWhile { it < end }
                .map { StatsBar(it, days[it]?.sleep) }
                .toList()
        StatsPeriod.YEAR -> (0 until 12).map { i ->
            val month = start.plusMonths(i.toLong())
            val monthDays = summaries.filter { it.date.year == month.year && it.date.month == month.month }
            StatsBar(month, averageDuration(monthDays.mapNotNull { it.sleep }))
        }
    }

    return PeriodStats(
        period = period,
        start = start,
        endExclusive = end,
        avgSleep = averageDuration(summaries.mapNotNull { it.sleep }),
        avgBedtime = averageBedtime(summaries.mapNotNull { it.bedtime }),
        avgWakeTime = averageTime(summaries.map { it.wakeTime }),
        bars = bars,
    )
}

/** 취침 비교용 초. BEDTIME_EARLIEST_HOUR 이전은 다음 날로 본다(01:00 → 25:00) */
private fun bedtimeSeconds(time: LocalTime): Int {
    val s = time.toSecondOfDay()
    return if (time.hour < AppConfig.BEDTIME_EARLIEST_HOUR) s + SECONDS_PER_DAY else s
}

fun averageDuration(values: List<Duration>): Duration? =
    if (values.isEmpty()) null else Duration.ofSeconds(Math.round(values.sumOf { it.seconds }.toDouble() / values.size))

/** 자정을 넘는 취침 시각 평균. 23:00과 01:00의 평균은 00:00 */
fun averageBedtime(values: List<LocalTime>): LocalTime? {
    if (values.isEmpty()) return null
    val avg = Math.round(values.sumOf { bedtimeSeconds(it).toLong() }.toDouble() / values.size)
    return LocalTime.ofSecondOfDay(Math.floorMod(avg, SECONDS_PER_DAY.toLong()))
}

private fun averageTime(values: List<LocalTime>): LocalTime? {
    if (values.isEmpty()) return null
    val avg = Math.round(values.sumOf { it.toSecondOfDay().toLong() }.toDouble() / values.size)
    return LocalTime.ofSecondOfDay(Math.floorMod(avg, SECONDS_PER_DAY.toLong()))
}
