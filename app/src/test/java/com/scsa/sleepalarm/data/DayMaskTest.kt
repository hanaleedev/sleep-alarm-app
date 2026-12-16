package com.scsa.sleepalarm.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class DayMaskTest {

    @Test
    fun `월요일은 1, 일요일은 64`() {
        assertEquals(1, DayOfWeek.MONDAY.bit())
        assertEquals(2, DayOfWeek.TUESDAY.bit())
        assertEquals(64, DayOfWeek.SUNDAY.bit())
    }

    @Test
    fun `빈 집합은 0이고 1회 알람이다`() {
        assertEquals(0, emptySet<DayOfWeek>().toDayMask())
        assertEquals(emptySet<DayOfWeek>(), 0.toDays())
    }

    @Test
    fun `평일은 31, 주말은 96`() {
        val weekdays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
        assertEquals(31, weekdays.toDayMask())
        assertEquals(96, setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).toDayMask())
    }

    @Test
    fun `모든 요일 조합이 왕복 변환된다`() {
        for (mask in 0..127) {
            assertEquals(mask, mask.toDays().toDayMask())
        }
    }
}
