package com.scsa.sleepalarm.sleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class SleepFormatTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private val date = LocalDate.of(2026, 12, 16)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant()

    @Test
    fun durationText() {
        assertEquals("7시간 50분", formatSleepDuration(Duration.ofMinutes(470)))
        assertEquals("8시간", formatSleepDuration(Duration.ofHours(8)))
        assertEquals("45분", formatSleepDuration(Duration.ofMinutes(45)))
        assertEquals("0분", formatSleepDuration(Duration.ZERO))
    }

    @Test
    fun clockText() {
        assertEquals("오후 11:10", formatClock(LocalTime.of(23, 10)))
        assertEquals("오전 7:05", formatClock(LocalTime.of(7, 5)))
        assertEquals("오전 12:00", formatClock(LocalTime.MIDNIGHT))
    }

    @Test
    fun titles() {
        assertEquals("12월 16일 (수)", formatDayTitle(date))
        assertEquals("12월 13일 ~ 12월 19일", formatPeriodTitle(StatsPeriod.WEEK, LocalDate.of(2026, 12, 13)))
        assertEquals("12월 27일 ~ 1월 2일", formatPeriodTitle(StatsPeriod.WEEK, LocalDate.of(2026, 12, 27)))
        assertEquals("2026년 12월", formatPeriodTitle(StatsPeriod.MONTH, LocalDate.of(2026, 12, 1)))
        assertEquals("2026년", formatPeriodTitle(StatsPeriod.YEAR, LocalDate.of(2026, 1, 1)))
    }

    @Test
    fun bedtimeLaterThanWakeIsPreviousDay() {
        val t = manualRecordTimes(date, LocalTime.of(23, 0), LocalTime.of(7, 0), zone)
        assertEquals(at("2026-12-15T23:00"), t.startedAt)
        assertEquals(at("2026-12-16T07:00"), t.wokeAt)
    }

    @Test
    fun bedtimeAfterMidnightIsSameDay() {
        val t = manualRecordTimes(date, LocalTime.of(1, 30), LocalTime.of(7, 0), zone)
        assertEquals(at("2026-12-16T01:30"), t.startedAt)
    }

    @Test
    fun napIsSameDay() {
        val t = manualRecordTimes(date, LocalTime.of(13, 0), LocalTime.of(14, 0), zone)
        assertEquals(at("2026-12-16T13:00"), t.startedAt)
        assertEquals(at("2026-12-16T14:00"), t.wokeAt)
    }

    @Test
    fun withoutBedtime() {
        val t = manualRecordTimes(date, null, LocalTime.of(7, 0), zone)
        assertNull(t.startedAt)
        assertEquals(at("2026-12-16T07:00"), t.wokeAt)
    }
}
