package com.scsa.sleepalarm.sleep

import com.scsa.sleepalarm.core.SleepRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class SleepStatsTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private var nextId = 1L

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant()

    private fun record(start: String?, woke: String?) =
        SleepRecord(nextId++, start?.let(::at), woke?.let(::at), alarmId = null, manual = false)

    private fun hours(h: Long, m: Long = 0) = Duration.ofHours(h).plusMinutes(m)

    // ---- 하루 묶기 ----

    @Test
    fun recordBelongsToWakeDateAcrossMidnight() {
        // 월요일 23시 취침, 화요일 7시 기상 → 화요일, 8시간
        val days = summarizeDays(listOf(record("2026-12-14T23:00", "2026-12-15T07:00")), zone)
        val day = days.getValue(LocalDate.of(2026, 12, 15))
        assertEquals(hours(8), day.sleep)
        assertEquals(LocalTime.of(23, 0), day.bedtime)
        assertEquals(LocalTime.of(7, 0), day.wakeTime)
        assertEquals(setOf(LocalDate.of(2026, 12, 15)), days.keys)
    }

    @Test
    fun wakeDateUsesDeviceZone() {
        // UTC로는 12-14 22:30이지만 서울 기준 12-15 07:30 기상
        val days = summarizeDays(listOf(record("2026-12-15T00:30", "2026-12-15T07:30")), zone)
        assertEquals(setOf(LocalDate.of(2026, 12, 15)), days.keys)
    }

    @Test
    fun inProgressRecordIsIgnored() {
        assertTrue(summarizeDays(listOf(record("2026-12-15T23:00", null)), zone).isEmpty())
    }

    @Test
    fun recordWithoutStartHasOnlyWakeTime() {
        val day = summarizeDays(listOf(record(null, "2026-12-15T07:10")), zone).getValue(LocalDate.of(2026, 12, 15))
        assertNull(day.sleep)
        assertNull(day.bedtime)
        assertEquals(LocalTime.of(7, 10), day.wakeTime)
    }

    @Test
    fun sameDayRecordsAreMerged() {
        // 23:30~06:30(7h) + 13:00~14:00(1h). 수면은 합치고, 취침은 가장 늦은 13:00, 기상은 가장 이른 06:30
        val days = summarizeDays(
            listOf(
                record("2026-12-14T23:30", "2026-12-15T06:30"),
                record("2026-12-15T13:00", "2026-12-15T14:00"),
            ),
            zone,
        )
        val day = days.getValue(LocalDate.of(2026, 12, 15))
        assertEquals(hours(8), day.sleep)
        assertEquals(LocalTime.of(13, 0), day.bedtime)
        assertEquals(LocalTime.of(6, 30), day.wakeTime)
    }

    @Test
    fun latestBedtimeConsidersMidnight() {
        // 01:00 취침과 23:00 취침 중 더 늦은 것은 자정을 넘긴 01:00
        val days = summarizeDays(
            listOf(
                record("2026-12-15T01:00", "2026-12-15T03:00"),
                record("2026-12-14T23:00", "2026-12-15T00:30"),
            ),
            zone,
        )
        assertEquals(LocalTime.of(1, 0), days.getValue(LocalDate.of(2026, 12, 15)).bedtime)
    }

    @Test
    fun invalidDurationIsExcluded() {
        val day = summarizeDays(listOf(record("2026-12-15T08:00", "2026-12-15T07:00")), zone)
            .getValue(LocalDate.of(2026, 12, 15))
        assertNull(day.sleep)
        assertEquals(LocalTime.of(7, 0), day.wakeTime)
    }

    // ---- 평균 ----

    @Test
    fun averageBedtimeAcrossMidnight() {
        assertEquals(LocalTime.MIDNIGHT, averageBedtime(listOf(LocalTime.of(23, 0), LocalTime.of(1, 0))))
        assertEquals(LocalTime.of(23, 30), averageBedtime(listOf(LocalTime.of(22, 0), LocalTime.of(1, 0))))
        assertEquals(LocalTime.of(0, 30), averageBedtime(listOf(LocalTime.of(0, 0), LocalTime.of(1, 0))))
        assertNull(averageBedtime(emptyList()))
    }

    @Test
    fun daysWithoutRecordsAreExcludedFromAverage() {
        // 일주일 중 이틀만 기록: 6시간, 8시간 → 평균 7시간 (0시간인 날을 넣지 않음)
        val records = listOf(
            record("2026-12-14T00:00", "2026-12-14T06:00"),
            record("2026-12-15T23:00", "2026-12-16T07:00"),
        )
        val stats = periodStats(records, StatsPeriod.WEEK, LocalDate.of(2026, 12, 16), zone)
        assertEquals(hours(7), stats.avgSleep)
    }

    @Test
    fun recordWithoutStartCountsOnlyForWakeAverage() {
        val records = listOf(
            record("2026-12-14T23:00", "2026-12-15T07:00"),   // 8h, 기상 07:00
            record(null, "2026-12-16T08:00"),                 // 기상 08:00만
        )
        val stats = periodStats(records, StatsPeriod.WEEK, LocalDate.of(2026, 12, 15), zone)
        assertEquals(hours(8), stats.avgSleep)
        assertEquals(LocalTime.of(23, 0), stats.avgBedtime)
        assertEquals(LocalTime.of(7, 30), stats.avgWakeTime)
    }

    @Test
    fun emptyPeriodHasNoAverages() {
        val stats = periodStats(emptyList(), StatsPeriod.MONTH, LocalDate.of(2026, 12, 16), zone)
        assertNull(stats.avgSleep)
        assertNull(stats.avgBedtime)
        assertNull(stats.avgWakeTime)
        assertTrue(stats.bars.all { it.sleep == null })
    }

    @Test
    fun recordsOutsidePeriodAreIgnored() {
        val records = listOf(
            record("2026-12-12T23:00", "2026-12-13T05:00"),   // 12-13(일) 기상 → 이번 주, 6h
            record("2026-12-11T23:00", "2026-12-12T09:00"),   // 12-12(토) 기상 → 지난주
        )
        val stats = periodStats(records, StatsPeriod.WEEK, LocalDate.of(2026, 12, 16), zone)
        assertEquals(hours(6), stats.avgSleep)
    }

    // ---- 기간 ----

    @Test
    fun weekStartsOnSunday() {
        // 2026-12-16은 수요일 → 12-13(일) ~ 12-19(토)
        assertEquals(LocalDate.of(2026, 12, 13), periodStart(StatsPeriod.WEEK, LocalDate.of(2026, 12, 16)))
        assertEquals(LocalDate.of(2026, 12, 13), periodStart(StatsPeriod.WEEK, LocalDate.of(2026, 12, 13)))
        assertEquals(LocalDate.of(2026, 12, 20), periodEndExclusive(StatsPeriod.WEEK, LocalDate.of(2026, 12, 13)))
    }

    @Test
    fun shiftMovesWholePeriods() {
        val d = LocalDate.of(2026, 12, 16)
        assertEquals(LocalDate.of(2026, 12, 15), shiftPeriod(StatsPeriod.DAY, d, -1))
        assertEquals(LocalDate.of(2026, 12, 20), shiftPeriod(StatsPeriod.WEEK, d, 1))
        assertEquals(LocalDate.of(2027, 1, 1), shiftPeriod(StatsPeriod.MONTH, d, 1))
        assertEquals(LocalDate.of(2025, 1, 1), shiftPeriod(StatsPeriod.YEAR, d, -1))
    }

    // ---- 그래프 ----

    @Test
    fun weekHasSevenBarsSundayFirst() {
        val records = listOf(record("2026-12-15T23:00", "2026-12-16T06:30"))
        val bars = periodStats(records, StatsPeriod.WEEK, LocalDate.of(2026, 12, 16), zone).bars
        assertEquals(7, bars.size)
        assertEquals(LocalDate.of(2026, 12, 13), bars.first().date)
        assertEquals(hours(7, 30), bars[3].sleep)   // 수요일
        assertEquals(6, bars.count { it.sleep == null })
    }

    @Test
    fun monthHasOneBarPerDate() {
        assertEquals(31, periodStats(emptyList(), StatsPeriod.MONTH, LocalDate.of(2026, 12, 1), zone).bars.size)
        assertEquals(28, periodStats(emptyList(), StatsPeriod.MONTH, LocalDate.of(2026, 2, 10), zone).bars.size)
    }

    @Test
    fun yearHasTwelveMonthlyAverages() {
        val records = listOf(
            record("2026-03-01T23:00", "2026-03-02T05:00"),   // 3월 6h
            record("2026-03-02T23:00", "2026-03-03T07:00"),   // 3월 8h
            record("2026-12-15T23:00", "2026-12-16T06:00"),   // 12월 7h
        )
        val stats = periodStats(records, StatsPeriod.YEAR, LocalDate.of(2026, 6, 1), zone)
        assertEquals(12, stats.bars.size)
        assertEquals(LocalDate.of(2026, 3, 1), stats.bars[2].date)
        assertEquals(hours(7), stats.bars[2].sleep)
        assertEquals(hours(7), stats.bars[11].sleep)
        assertNull(stats.bars[0].sleep)
        assertEquals(hours(7), stats.avgSleep)   // 일 평균 (6+8+7)/3
    }

    @Test
    fun dayPeriodHasNoBars() {
        val stats = periodStats(
            listOf(record("2026-12-15T23:00", "2026-12-16T07:00")),
            StatsPeriod.DAY, LocalDate.of(2026, 12, 16), zone,
        )
        assertTrue(stats.bars.isEmpty())
        assertEquals(hours(8), stats.avgSleep)
    }
}
