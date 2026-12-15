package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.ZoneState
import java.time.Duration
import java.time.Instant

/**
 * 취침 경고를 보낼지 정한다. Android에 의존하지 않는다.
 * BEDTIME_WATCH, INSIDE, 화면 켜짐을 모두 만족하고 마지막 경고에서 [intervalMs]가 지났을 때만 true.
 */
class BedtimeWarningPolicy(private val intervalMs: Long = AppConfig.WARNING_INTERVAL_MS) {

    private var lastWarnedAt: Instant? = null

    /** true를 돌려주면 그 시각을 마지막 경고 시각으로 기록한다. */
    fun shouldWarn(state: SleepState, zone: ZoneState, screenOn: Boolean, now: Instant): Boolean {
        if (state != SleepState.BEDTIME_WATCH || zone != ZoneState.INSIDE || !screenOn) return false

        val last = lastWarnedAt
        if (last != null && Duration.between(last, now).toMillis() < intervalMs) return false

        lastWarnedAt = now
        return true
    }
}
