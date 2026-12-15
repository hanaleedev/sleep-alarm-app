package com.scsa.sleepalarm.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** SharedPreferences에 저장되어 앱이 종료돼도 유지된다. */
interface SleepStateStore {
    val state: StateFlow<SleepState>
    fun set(state: SleepState)
}

/** A 구현, B가 호출. */
interface SleepRepository {
    suspend fun startSleep(at: Instant)
    /** 진행 중인 기록 삭제 */
    suspend fun cancelSleep()
    suspend fun finish(alarmAt: Instant, dismissedAt: Instant, success: Boolean)
    fun history(): Flow<List<SleepRecord>>
}

/** B 구현. */
interface AlarmScheduler {
    fun schedule(at: Instant)
    fun cancel()
}

data class SleepRecord(
    val id: Long,
    val startedAt: Instant?,
    val alarmAt: Instant?,
    val dismissedAt: Instant?,
    val success: Boolean?,
)
