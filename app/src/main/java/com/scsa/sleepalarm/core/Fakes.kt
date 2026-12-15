package com.scsa.sleepalarm.core

import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/** A5(Room 구현) 전까지 쓰는 메모리 저장소. 앱을 종료하면 기록이 사라진다. */
class FakeSleepRepository : SleepRepository {

    private val records = MutableStateFlow<List<SleepRecord>>(emptyList())
    private var nextId = 1L

    override suspend fun startSleep(at: Instant) {
        records.update { list ->
            if (list.any { it.isInProgress() }) list  // 이미 진행 중이면 시작 시각 유지
            else list + SleepRecord(nextId++, at, null, null, null)
        }
    }

    override suspend fun cancelSleep() {
        records.update { list -> list.filterNot { it.isInProgress() } }
    }

    override suspend fun finish(alarmAt: Instant, dismissedAt: Instant, success: Boolean) {
        records.update { list ->
            val current = list.firstOrNull { it.isInProgress() }
            if (current != null) {
                list.map {
                    if (it.id == current.id) it.copy(alarmAt = alarmAt, dismissedAt = dismissedAt, success = success)
                    else it
                }
            } else {
                list + SleepRecord(nextId++, null, alarmAt, dismissedAt, success)
            }
        }
    }

    override fun history(): Flow<List<SleepRecord>> =
        records.map { list -> list.sortedByDescending { it.dismissedAt ?: it.startedAt } }

    private fun SleepRecord.isInProgress() = success == null
}

/** B의 실제 구현 전까지 쓰는 예약기. 로그만 남긴다. */
class FakeAlarmScheduler : AlarmScheduler {
    override fun schedule(at: Instant) {
        Log.d(AppConfig.LOG_TAG, "FakeAlarmScheduler.schedule($at)")
    }

    override fun cancel() {
        Log.d(AppConfig.LOG_TAG, "FakeAlarmScheduler.cancel()")
    }
}
