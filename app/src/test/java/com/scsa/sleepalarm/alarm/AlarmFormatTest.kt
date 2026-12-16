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

    @Test
    fun `24시간제를 12시간제로`() {
        assertEquals(12 to false, to12Hour(0))
        assertEquals(7 to false, to12Hour(7))
        assertEquals(12 to true, to12Hour(12))
        assertEquals(11 to true, to12Hour(23))
    }

    @Test
    fun `12시간제를 24시간제로`() {
        assertEquals(0, to24Hour(12, isPm = false))
        assertEquals(7, to24Hour(7, isPm = false))
        assertEquals(12, to24Hour(12, isPm = true))
        assertEquals(23, to24Hour(11, isPm = true))
    }

    @Test
    fun `모든 시각이 왕복 변환된다`() {
        for (hour in 0..23) {
            val (hour12, isPm) = to12Hour(hour)
            assertEquals(hour, to24Hour(hour12, isPm))
        }
    }
}
