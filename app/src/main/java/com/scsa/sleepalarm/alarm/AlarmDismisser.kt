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

    /** 지정된 기상 태그로, 또는 기본 알람(비콘이 안 잡힘)의 끄기 버튼으로 해제했을 때 부른다. */
    fun dismiss(context: Context) {
        val app = context.applicationContext as SleepAlarmApp
        val wokeAt = Instant.now()
        // 같은 시각 알람이 여러 개면 첫 번째를 기록한다. 테스트 알람은 null
        val alarmId = runCatching { app.alarmScheduler.ringingAlarmIds.firstOrNull() }.getOrNull()
        Log.d(AppConfig.LOG_TAG, "알람 해제")

        AlarmService.stop(app)
        RingingTags.reset()
        runCatching { app.stateStore.set(SleepState.IDLE) }
            .onFailure { Log.e(AppConfig.LOG_TAG, "해제 후 상태 저장 실패", it) }

        scope.launch {
            runCatching { app.sleepRepository.finish(wokeAt, alarmId) }
                .onFailure { Log.e(AppConfig.LOG_TAG, "기록 저장 실패", it) }
        }
    }
}
