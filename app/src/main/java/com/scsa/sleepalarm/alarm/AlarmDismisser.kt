package com.scsa.sleepalarm.alarm

import android.content.Context
import android.util.Log
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant

/** 알람 해제. 소리를 먼저 끄고 상태를 바꾼 뒤 기록을 저장한다. 저장에 실패해도 해제는 완료된다. */
object AlarmDismisser {

    // 알람 화면이 바로 닫혀도 저장이 끝까지 실행되도록 화면과 분리된 스코프를 쓴다
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** @param success NFC #2로 해제했으면 true, 비상 해제면 false */
    fun dismiss(context: Context, success: Boolean) {
        val app = context.applicationContext as SleepAlarmApp
        val dismissedAt = Instant.now()
        val alarmAt = runCatching { app.alarmScheduler.ringingAlarmAt }.getOrNull() ?: dismissedAt
        Log.d(AppConfig.LOG_TAG, "알람 해제: success=$success")

        AlarmService.stop(app)
        runCatching { app.stateStore.set(SleepState.IDLE) }
            .onFailure { Log.e(AppConfig.LOG_TAG, "해제 후 상태 저장 실패", it) }

        scope.launch {
            runCatching { app.sleepRepository.finish(alarmAt, dismissedAt, success) }
                .onFailure { Log.e(AppConfig.LOG_TAG, "기록 저장 실패", it) }
        }
    }
}
