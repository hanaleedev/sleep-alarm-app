package com.scsa.sleepalarm.alarm

import com.scsa.sleepalarm.core.Alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.ZoneId
import java.time.ZonedDateTime

class NextAlarmTest {

    private val seoul = ZoneId.of("Asia/Seoul")

    /** 2026-12-16은 수요일 */
    private fun at(day: Int, hour: Int, minute: Int, second: Int = 0) =
        ZonedDateTime.of(2026, 12, day, hour, minute, second, 0, seoul)

    private fun alarm(id: Long, hour: Int, minute: Int, vararg days: java.time.DayOfWeek, enabled: Boolean = true) =
        Alarm(id, hour, minute, days.toSet(), "알람", enabled, null, setOf("wake"))

    @Test
    fun `1회 알람은 아직 안 지났으면 오늘`() {
        assertEquals(at(16, 7, 0), nextTriggerTime(7, 0, emptySet(), at(16, 6, 30)))
    }

    @Test
    fun `1회 알람은 지났으면 내일`() {
        assertEquals(at(17, 7, 0), nextTriggerTime(7, 0, emptySet(), at(16, 7, 1)))
    }

    @Test
    fun `정확히 지금인 시각은 지난 것으로 본다`() {
        assertEquals(at(17, 7, 0), nextTriggerTime(7, 0, emptySet(), at(16, 7, 0)))
    }

    @Test
    fun `울린 직후 몇 초 뒤에 다시 계산해도 다음 날`() {
        assertEquals(at(17, 7, 0), nextTriggerTime(7, 0, emptySet(), at(16, 7, 0, 1)))
    }

    @Test
    fun `자정을 넘기는 1회 알람`() {
        assertEquals(at(17, 0, 5), nextTriggerTime(0, 5, emptySet(), at(16, 23, 50)))
    }

    @Test
    fun `반복 알람은 오늘이 그 요일이고 안 지났으면 오늘`() {
        assertEquals(at(16, 7, 0), nextTriggerTime(7, 0, setOf(WEDNESDAY), at(16, 6, 0)))
    }

    @Test
    fun `반복 알람은 다음 고른 요일로 넘어간다`() {
        // 수요일 8시, 월·수·금 7시 → 금요일
        assertEquals(at(18, 7, 0), nextTriggerTime(7, 0, setOf(MONDAY, WEDNESDAY, FRIDAY), at(16, 8, 0)))
    }

    @Test
    fun `반복 알람은 주를 넘긴다`() {
        // 수요일, 월요일만 → 다음 주 월요일(21일)
        assertEquals(at(21, 7, 0), nextTriggerTime(7, 0, setOf(MONDAY), at(16, 8, 0)))
    }

    @Test
    fun `요일이 하나뿐이고 오늘 시각이 지났으면 다음 주 같은 요일`() {
        assertEquals(at(23, 7, 0), nextTriggerTime(7, 0, setOf(WEDNESDAY), at(16, 7, 30)))
    }

    @Test
    fun `서머타임으로 없는 시각은 뒤로 밀린다`() {
        val newYork = ZoneId.of("America/New_York")
        // 2026-03-08 02:00~03:00은 없는 시각
        val now = ZonedDateTime.of(2026, 3, 8, 1, 0, 0, 0, newYork)
        val next = nextTriggerTime(2, 30, emptySet(), now)
        assertEquals(ZonedDateTime.of(2026, 3, 8, 3, 30, 0, 0, newYork), next)
    }

    @Test
    fun `가장 이른 알람을 고른다`() {
        val alarms = listOf(alarm(1, 9, 0), alarm(2, 7, 0), alarm(3, 8, 0))
        assertEquals(NextAlarm(at(17, 7, 0).toInstant(), listOf(2L)), findNextAlarm(alarms, at(16, 22, 0)))
    }

    @Test
    fun `같은 시각 알람은 묶는다`() {
        val alarms = listOf(alarm(3, 7, 0), alarm(1, 7, 0), alarm(2, 8, 0))
        assertEquals(NextAlarm(at(17, 7, 0).toInstant(), listOf(1L, 3L)), findNextAlarm(alarms, at(16, 22, 0)))
    }

    @Test
    fun `요일 때문에 시각이 늦은 알람이 먼저 올 수 있다`() {
        // 수요일 22시: 6시 토요일 반복보다 9시 1회 알람(내일)이 먼저
        val alarms = listOf(alarm(1, 6, 0, SATURDAY), alarm(2, 9, 0))
        assertEquals(listOf(2L), findNextAlarm(alarms, at(16, 22, 0))?.alarmIds)
    }

    @Test
    fun `꺼진 알람은 빼고 태그 없는 기본 알람은 예약한다`() {
        val alarms = listOf(
            alarm(1, 7, 0, enabled = false),
            alarm(2, 7, 30).copy(tagIds = emptySet()),
            alarm(3, 8, 0),
        )
        assertEquals(listOf(2L), findNextAlarm(alarms, at(16, 22, 0))?.alarmIds)
    }

    @Test
    fun `켜진 알람이 없으면 null`() {
        assertNull(findNextAlarm(listOf(alarm(1, 7, 0, enabled = false)), at(16, 22, 0)))
        assertNull(findNextAlarm(emptyList(), at(16, 22, 0)))
    }
}
