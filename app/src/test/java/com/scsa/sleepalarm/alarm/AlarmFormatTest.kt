package com.scsa.sleepalarm.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class AlarmFormatTest {

    @Test
    fun `오전 시각은 두 자리 시와 AM`() {
        assertEquals("07:00 AM", formatAlarmTime(7, 0))
        assertEquals("09:05 AM", formatAlarmTime(9, 5))
    }

    @Test
    fun `자정은 12시 AM, 정오는 12시 PM`() {
        assertEquals("12:00 AM", formatAlarmTime(0, 0))
        assertEquals("12:30 PM", formatAlarmTime(12, 30))
    }

    @Test
    fun `오후 시각은 12시간제로 PM`() {
        assertEquals("01:00 PM", formatAlarmTime(13, 0))
        assertEquals("11:59 PM", formatAlarmTime(23, 59))
    }

    @Test
    fun `요일은 고른 순서와 상관없이 월부터 일 순서`() {
        val days = setOf(DayOfWeek.SUNDAY, DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)
        assertEquals("월 수 금 일", formatDays(days))
    }

    @Test
    fun `모든 요일`() {
        assertEquals("월 화 수 목 금 토 일", formatDays(DayOfWeek.entries.toSet()))
    }

    @Test
    fun `요일이 없으면 빈 문자열`() {
        assertEquals("", formatDays(emptySet()))
    }
}
