package com.scsa.sleepalarm.sleep

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BedtimeReminderTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun at(text: String): ZonedDateTime = LocalDateTime.parse(text).atZone(zone)

    @Test
    fun laterTodayIsToday() {
        assertEquals(at("2026-12-16T23:00"), nextBedtimeTrigger(at("2026-12-16T21:30"), 23, 0))
    }

    @Test
    fun alreadyPassedIsTomorrow() {
        assertEquals(at("2026-12-17T23:00"), nextBedtimeTrigger(at("2026-12-16T23:30"), 23, 0))
    }

    @Test
    fun exactlyNowIsTomorrow() {
        assertEquals(at("2026-12-17T23:00"), nextBedtimeTrigger(at("2026-12-16T23:00"), 23, 0))
    }

    @Test
    fun oneMinuteLater() {
        // 시연: 목표 시각을 1분 뒤로 정하면 오늘 그 시각에 울린다
        assertEquals(at("2026-12-16T10:01"), nextBedtimeTrigger(at("2026-12-16T10:00:30"), 10, 1))
    }

    @Test
    fun afterMidnightTarget() {
        assertEquals(at("2026-12-17T00:30"), nextBedtimeTrigger(at("2026-12-16T23:00"), 0, 30))
        assertEquals(at("2026-12-17T00:30"), nextBedtimeTrigger(at("2026-12-17T00:10"), 0, 30))
    }

    @Test
    fun crossesMonthAndYear() {
        assertEquals(at("2027-01-01T22:00"), nextBedtimeTrigger(at("2026-12-31T23:00"), 22, 0))
    }
}
