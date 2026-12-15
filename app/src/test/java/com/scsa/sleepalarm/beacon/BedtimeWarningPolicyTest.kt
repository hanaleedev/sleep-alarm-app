package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.ZoneState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class BedtimeWarningPolicyTest {

    private val t0: Instant = Instant.parse("2026-12-15T23:00:00Z")
    private fun at(ms: Long): Instant = t0.plusMillis(ms)

    private val fiveMinutes = 5 * 60_000L
    private fun policy() = BedtimeWarningPolicy(intervalMs = fiveMinutes)

    private fun BedtimeWarningPolicy.warn(ms: Long) =
        shouldWarn(SleepState.BEDTIME_WATCH, ZoneState.INSIDE, screenOn = true, now = at(ms))

    @Test
    fun warnsWhenWatchingInsideAndScreenOn() {
        assertTrue(policy().warn(0))
    }

    @Test
    fun doesNotWarnWhenScreenOff() {
        assertFalse(policy().shouldWarn(SleepState.BEDTIME_WATCH, ZoneState.INSIDE, screenOn = false, now = t0))
    }

    @Test
    fun doesNotWarnUnlessInside() {
        val policy = policy()
        assertFalse(policy.shouldWarn(SleepState.BEDTIME_WATCH, ZoneState.OUTSIDE, true, t0))
        assertFalse(policy.shouldWarn(SleepState.BEDTIME_WATCH, ZoneState.UNKNOWN, true, t0))
    }

    @Test
    fun doesNotWarnUnlessBedtimeWatch() {
        val policy = policy()
        for (state in listOf(SleepState.IDLE, SleepState.SLEEPING, SleepState.RINGING)) {
            assertFalse(policy.shouldWarn(state, ZoneState.INSIDE, true, t0))
        }
    }

    @Test
    fun warnsAtMostOncePerInterval() {
        val policy = policy()

        assertTrue(policy.warn(0))
        assertFalse(policy.warn(1_000))
        assertFalse(policy.warn(fiveMinutes - 1))
        assertTrue(policy.warn(fiveMinutes))
        assertFalse(policy.warn(fiveMinutes + 1_000))
    }

    @Test
    fun skippedChecksDoNotResetInterval() {
        val policy = policy()
        policy.warn(0)

        // 화면을 껐다 켜는 등 조건이 안 맞는 호출은 마지막 경고 시각을 바꾸지 않는다
        policy.shouldWarn(SleepState.BEDTIME_WATCH, ZoneState.INSIDE, screenOn = false, now = at(60_000))

        assertTrue(policy.warn(fiveMinutes))
    }
}
