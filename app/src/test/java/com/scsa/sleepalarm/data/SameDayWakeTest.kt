package com.scsa.sleepalarm.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SameDayWakeTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant()

    @Test
    fun noPreviousRecord() {
        assertFalse(wokeOnSameDay(null, at("2026-12-16T07:00"), zone))
    }

    @Test
    fun secondAlarmSameMorningIsSkipped() {
        assertTrue(wokeOnSameDay(at("2026-12-16T07:00"), at("2026-12-16T08:00"), zone))
    }

    @Test
    fun nextDayIsNewRecord() {
        assertFalse(wokeOnSameDay(at("2026-12-15T07:00"), at("2026-12-16T07:00"), zone))
    }

    @Test
    fun usesDeviceZoneNotUtc() {
        // 서울 08:30과 09:30은 UTC로는 23:30, 00:30이라 날짜가 갈리지만 기기 시간대로는 같은 날이다
        assertTrue(wokeOnSameDay(at("2026-12-16T08:30"), at("2026-12-16T09:30"), zone))
        // 서울 23:50과 다음 날 00:10은 다른 날이다
        assertFalse(wokeOnSameDay(at("2026-12-16T23:50"), at("2026-12-17T00:10"), zone))
    }
}
