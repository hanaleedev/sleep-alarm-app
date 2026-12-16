package com.scsa.sleepalarm.sleep

import com.scsa.sleepalarm.alarm.koreanShort
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// 수면 탭 문구와 직접 입력 기록 계산. Android에 의존하지 않는다.

private val clockFormat = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)

/** 오후 11:10 */
fun formatClock(time: LocalTime): String = time.format(clockFormat)

/** 7시간 50분, 8시간, 45분 */
fun formatSleepDuration(duration: Duration): String {
    val minutes = duration.toMinutes()
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "${m}분"
        m == 0L -> "${h}시간"
        else -> "${h}시간 ${m}분"
    }
}

/** 12월 16일 (수) */
fun formatDayTitle(date: LocalDate): String = "${date.monthValue}월 ${date.dayOfMonth}일 (${date.dayOfWeek.koreanShort()})"

/** 통계 기간 제목 */
fun formatPeriodTitle(period: StatsPeriod, start: LocalDate): String = when (period) {
    StatsPeriod.DAY -> formatDayTitle(start)
    StatsPeriod.WEEK -> {
        val end = start.plusDays(6)
        "${start.monthValue}월 ${start.dayOfMonth}일 ~ ${end.monthValue}월 ${end.dayOfMonth}일"
    }
    StatsPeriod.MONTH -> "${start.year}년 ${start.monthValue}월"
    StatsPeriod.YEAR -> "${start.year}년"
}

data class RecordTimes(val startedAt: Instant?, val wokeAt: Instant)

/**
 * 직접 입력한 기록의 시각. 기상 날짜와 시각을 기준으로, 취침 시각이 기상 시각보다 이르면 같은 날,
 * 같거나 늦으면 전날 취침으로 본다(23:00 취침 → 07:00 기상이면 전날 23:00).
 */
fun manualRecordTimes(wakeDate: LocalDate, bedtime: LocalTime?, wakeTime: LocalTime, zone: ZoneId): RecordTimes {
    val woke = wakeDate.atTime(wakeTime).atZone(zone).toInstant()
    val started = bedtime?.let {
        val bedDate = if (it < wakeTime) wakeDate else wakeDate.minusDays(1)
        bedDate.atTime(it).atZone(zone).toInstant()
    }
    return RecordTimes(started, woke)
}
