package com.scsa.sleepalarm.alarm

import java.time.DayOfWeek
import java.util.Locale

// 알람 화면 문구. Android에 의존하지 않아 단위 테스트가 가능하다.

/** 24시간제 시(0~23)를 12시간제로 바꾼다. 반환: (1~12, 오후 여부). 0시는 12 AM, 12시는 12 PM. */
fun to12Hour(hour: Int): Pair<Int, Boolean> =
    (if (hour % 12 == 0) 12 else hour % 12) to (hour >= 12)

/** 12시간제(1~12, 오후 여부)를 24시간제 시(0~23)로 바꾼다. */
fun to24Hour(hour12: Int, isPm: Boolean): Int = hour12 % 12 + if (isPm) 12 else 0

/** 하루 중 시각을 `7:00 AM` 형식으로 바꾼다. 시는 앞에 0을 붙이지 않고 분은 두 자리. */
fun formatAlarmTime(hour: Int, minute: Int): String {
    val (hour12, isPm) = to12Hour(hour)
    return String.format(Locale.ROOT, "%d:%02d %s", hour12, minute, if (isPm) "PM" else "AM")
}

/** 앱 전체의 요일 표시 순서. 일요일부터 토요일까지(알람 요일, 수면 통계 주간 그래프). */
val DAYS_SUNDAY_FIRST: List<DayOfWeek> = listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY }

/** 반복 요일을 일~토 순서로 `일 월 수 금`처럼 바꾼다. 비어 있으면(1회 알람) 빈 문자열. */
fun formatDays(days: Set<DayOfWeek>): String =
    DAYS_SUNDAY_FIRST.filter { it in days }.joinToString(" ") { it.koreanShort() }

/** 요일 한 글자. 알람 상세의 요일 선택(B2)에서도 쓴다. */
fun DayOfWeek.koreanShort(): String = when (this) {
    DayOfWeek.MONDAY -> "월"
    DayOfWeek.TUESDAY -> "화"
    DayOfWeek.WEDNESDAY -> "수"
    DayOfWeek.THURSDAY -> "목"
    DayOfWeek.FRIDAY -> "금"
    DayOfWeek.SATURDAY -> "토"
    DayOfWeek.SUNDAY -> "일"
}
