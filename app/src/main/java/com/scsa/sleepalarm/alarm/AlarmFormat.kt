package com.scsa.sleepalarm.alarm

import java.time.DayOfWeek
import java.util.Locale

// 알람 화면 문구. Android에 의존하지 않아 단위 테스트가 가능하다.

/** 하루 중 시각을 `07:00 AM` 형식으로 바꾼다. 0시는 12:00 AM, 12시는 12:00 PM. */
fun formatAlarmTime(hour: Int, minute: Int): String {
    val hour12 = if (hour % 12 == 0) 12 else hour % 12
    val amPm = if (hour < 12) "AM" else "PM"
    return String.format(Locale.ROOT, "%02d:%02d %s", hour12, minute, amPm)
}

/** 반복 요일을 월~일 순서로 `월 수 금`처럼 바꾼다. 비어 있으면(1회 알람) 빈 문자열. */
fun formatDays(days: Set<DayOfWeek>): String =
    DayOfWeek.entries.filter { it in days }.joinToString(" ") { it.koreanShort() }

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
