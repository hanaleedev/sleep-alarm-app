package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.ZoneState
import java.time.Duration
import java.time.Instant

/**
 * 비콘 RSSI로 침대 근처(존) 여부를 판정한다. Android에 의존하지 않는다.
 *
 * - RSSI >= [enterRssi]인 신호가 [enterCount]회 연속이면 INSIDE
 * - RSSI >= [exitRssi]인 신호가 [exitTimeoutMs] 동안 없으면 OUTSIDE (약한 신호나 신호 없음)
 * - 그 사이 값이면 상태를 유지한다. 신호가 있는 것이므로 OUTSIDE 타이머는 리셋한다.
 *
 * 신호가 없을 때도 시간이 흐르도록 주기적으로 [onTick]을 호출해야 한다.
 */
class ZoneTracker(
    startedAt: Instant,
    private val enterRssi: Int = AppConfig.ENTER_RSSI,
    private val exitRssi: Int = AppConfig.EXIT_RSSI,
    private val enterCount: Int = AppConfig.ENTER_COUNT,
    private val exitTimeoutMs: Long = AppConfig.EXIT_TIMEOUT_MS,
) {
    var state: ZoneState = ZoneState.UNKNOWN
        private set

    private var strongStreak = 0

    /** 마지막으로 RSSI >= exitRssi 신호를 받은 시각 */
    private var lastSignalAt: Instant = startedAt

    fun onReading(rssi: Int, at: Instant): ZoneState {
        // 신호가 끊겼던 시간을 먼저 반영한다(끊긴 뒤에는 연속 횟수를 이어 가지 않음)
        checkTimeout(at)

        if (rssi >= enterRssi) {
            strongStreak++
            lastSignalAt = at
            if (strongStreak >= enterCount) state = ZoneState.INSIDE
        } else {
            strongStreak = 0
            if (rssi >= exitRssi) lastSignalAt = at
        }
        return state
    }

    fun onTick(now: Instant): ZoneState {
        checkTimeout(now)
        return state
    }

    private fun checkTimeout(now: Instant) {
        if (Duration.between(lastSignalAt, now).toMillis() >= exitTimeoutMs) {
            state = ZoneState.OUTSIDE
            strongStreak = 0
        }
    }
}
