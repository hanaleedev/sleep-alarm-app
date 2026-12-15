package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.ZoneState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class ZoneTrackerTest {

    private val t0: Instant = Instant.parse("2026-12-15T22:00:00Z")
    private fun at(ms: Long): Instant = t0.plusMillis(ms)

    // 기준: 진입 -75 이상 3회 연속, 이탈 -85 이상 신호가 30초 없음
    private fun tracker() = ZoneTracker(
        startedAt = t0,
        enterRssi = -75,
        exitRssi = -85,
        enterCount = 3,
        exitTimeoutMs = 30_000,
    )

    private fun ZoneTracker.enter(fromMs: Long = 0) {
        repeat(3) { onReading(-60, at(fromMs + it * 100L)) }
    }

    @Test
    fun startsUnknown() {
        assertEquals(ZoneState.UNKNOWN, tracker().state)
    }

    @Test
    fun threeConsecutiveStrongReadingsEnterInside() {
        val tracker = tracker()

        assertEquals(ZoneState.UNKNOWN, tracker.onReading(-60, at(0)))
        assertEquals(ZoneState.UNKNOWN, tracker.onReading(-60, at(100)))
        assertEquals(ZoneState.INSIDE, tracker.onReading(-60, at(200)))
    }

    @Test
    fun enterThresholdIsInclusive() {
        val tracker = tracker()
        repeat(3) { tracker.onReading(-75, at(it * 100L)) }

        assertEquals(ZoneState.INSIDE, tracker.state)
    }

    @Test
    fun middleReadingBreaksStreak() {
        val tracker = tracker()
        tracker.onReading(-60, at(0))
        tracker.onReading(-60, at(100))
        tracker.onReading(-80, at(200))  // 사이 값
        tracker.onReading(-60, at(300))
        tracker.onReading(-60, at(400))

        assertEquals(ZoneState.UNKNOWN, tracker.state)
        assertEquals(ZoneState.INSIDE, tracker.onReading(-60, at(500)))
    }

    @Test
    fun weakReadingBreaksStreak() {
        val tracker = tracker()
        tracker.onReading(-60, at(0))
        tracker.onReading(-60, at(100))
        tracker.onReading(-90, at(200))
        tracker.onReading(-60, at(300))

        assertEquals(ZoneState.UNKNOWN, tracker.state)
    }

    @Test
    fun middleReadingsKeepInside() {
        val tracker = tracker().apply { enter() }

        // 사이 값이 계속 들어오면 30초가 지나도 INSIDE 유지
        for (s in 1..60) tracker.onReading(-80, at(s * 1_000L))

        assertEquals(ZoneState.INSIDE, tracker.state)
    }

    @Test
    fun exitThresholdIsInclusive() {
        val tracker = tracker().apply { enter() }

        // -85는 "-85 미만"이 아니므로 신호가 있는 것으로 본다
        for (s in 1..60) tracker.onReading(-85, at(s * 1_000L))

        assertEquals(ZoneState.INSIDE, tracker.state)
    }

    @Test
    fun weakReadingsFor30SecondsExitOutside() {
        val tracker = tracker().apply { enter() }  // 마지막 강한 신호: 200ms

        for (s in 1..29) tracker.onReading(-90, at(s * 1_000L))
        assertEquals(ZoneState.INSIDE, tracker.onReading(-90, at(30_199)))
        assertEquals(ZoneState.OUTSIDE, tracker.onReading(-90, at(30_200)))
    }

    @Test
    fun noSignalFor30SecondsExitsOutsideOnTick() {
        val tracker = tracker().apply { enter() }

        assertEquals(ZoneState.INSIDE, tracker.onTick(at(30_199)))
        assertEquals(ZoneState.OUTSIDE, tracker.onTick(at(30_200)))
    }

    @Test
    fun unknownBecomesOutsideWhenNothingHeardFor30Seconds() {
        val tracker = tracker()

        assertEquals(ZoneState.UNKNOWN, tracker.onTick(at(29_999)))
        assertEquals(ZoneState.OUTSIDE, tracker.onTick(at(30_000)))
    }

    @Test
    fun outsideReentersAfterThreeStrongReadings() {
        val tracker = tracker()
        tracker.onTick(at(30_000))

        tracker.onReading(-60, at(31_000))
        tracker.onReading(-60, at(31_100))
        assertEquals(ZoneState.OUTSIDE, tracker.state)
        assertEquals(ZoneState.INSIDE, tracker.onReading(-60, at(31_200)))
    }

    @Test
    fun middleReadingsKeepOutside() {
        val tracker = tracker()
        tracker.onTick(at(30_000))

        for (s in 31..60) tracker.onReading(-80, at(s * 1_000L))

        assertEquals(ZoneState.OUTSIDE, tracker.state)
    }

    @Test
    fun streakDoesNotContinueAcrossSignalGap() {
        val tracker = tracker()
        tracker.onReading(-60, at(0))
        tracker.onReading(-60, at(100))

        // 30초 넘게 신호가 끊긴 뒤의 강한 신호 1회로는 들어가지 않는다
        assertEquals(ZoneState.OUTSIDE, tracker.onReading(-60, at(40_000)))
    }
}
