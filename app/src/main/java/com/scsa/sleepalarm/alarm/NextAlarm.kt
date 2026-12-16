package com.scsa.sleepalarm.alarm

import com.scsa.sleepalarm.core.Alarm
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

// 다음 울릴 시각 계산. Android에 의존하지 않아 단위 테스트가 가능하다.

/** 다음에 울릴 시각과 그 시각에 울리는 알람들(같은 시각이면 여러 개) */
data class NextAlarm(val at: Instant, val alarmIds: List<Long>)

/**
 * [now]보다 뒤에 오는 가장 가까운 알람 시각. [now]와 같은 시각은 이미 지난 것으로 본다.
 * - [days]가 비어 있으면(1회 알람) 오늘 그 시각, 지났으면 내일
 * - 아니면 고른 요일 중 가장 가까운 날. 오늘이 그 요일이어도 시각이 지났으면 다음 주
 * 서머타임으로 없는 시각이면 ZonedDateTime 규칙대로 뒤로 밀린다.
 */
fun nextTriggerTime(hour: Int, minute: Int, days: Set<DayOfWeek>, now: ZonedDateTime): ZonedDateTime {
    val time = LocalTime.of(hour, minute)
    // 오늘부터 7일 뒤(다음 주 같은 요일)까지 보면 반드시 찾는다
    for (offset in 0L..7L) {
        val date = now.toLocalDate().plusDays(offset)
        if (days.isNotEmpty() && date.dayOfWeek !in days) continue
        val candidate = ZonedDateTime.of(date, time, now.zone)
        if (candidate.isAfter(now)) return candidate
    }
    error("다음 시각을 찾지 못함: $hour:$minute $days")
}

/** 켜져 있고 해제할 태그가 있는 알람 중 가장 이른 것. 같은 시각의 알람은 묶는다. 없으면 null */
fun findNextAlarm(alarms: List<Alarm>, now: ZonedDateTime): NextAlarm? {
    val candidates = alarms
        .filter { it.enabled && it.tagIds.isNotEmpty() }
        .map { it.id to nextTriggerTime(it.hour, it.minute, it.days, now).toInstant() }
    val earliest = candidates.minOfOrNull { it.second } ?: return null
    return NextAlarm(earliest, candidates.filter { it.second == earliest }.map { it.first }.sorted())
}
