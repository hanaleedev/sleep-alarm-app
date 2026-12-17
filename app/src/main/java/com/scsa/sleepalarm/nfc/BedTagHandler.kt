package com.scsa.sleepalarm.nfc

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.util.Log
import android.widget.Toast
import androidx.core.content.IntentCompat
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.alarm.RingingTags
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 침대·기상 태그 인텐트 처리(PRD F7). MainActivity가 NDEF_DISCOVERED 인텐트를 받으면 호출한다.
 * 등록된 태그 ID일 때만 인정하고, 처리 규칙은 [decideTagAction]을 따른다.
 */
object BedTagHandler {

    // 화면과 분리된 스코프: 액티비티가 바로 닫혀도 저장은 끝까지 실행된다
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // 연달아 찍어도 상태 확인과 변경이 섞이지 않게 한 번에 하나씩 처리한다
    private val mutex = Mutex()

    private val timeFormat = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)
    private val dateTimeFormat = DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN)

    /** NFC 인텐트면 처리하고 true를 돌려준다(처리한 인텐트는 호출한 쪽이 비운다). */
    fun handleIntent(context: Context, intent: Intent?): Boolean {
        if (intent?.action != NfcAdapter.ACTION_NDEF_DISCOVERED) return false
        val payload = intent.ndefMessages().firstNotNullOfOrNull { it.tagPayload() }
        val app = context.applicationContext as SleepAlarmApp
        scope.launch { mutex.withLock { handle(app, payload) } }
        return true
    }

    private suspend fun handle(app: SleepAlarmApp, payload: TagPayload?) {
        val registered = payload?.let { runCatching { app.tagRepository.find(it.id) }.getOrNull() }
        val state = app.stateStore.state.value
        val action = decideTagAction(state, payload, registered)
        Log.d(AppConfig.LOG_TAG, "태그 인텐트: state=$state, payload=$payload, registered=${registered != null}, action=$action")

        val message: String? = when (action) {
            TagAction.START_SLEEP -> {
                val now = Instant.now()
                app.stateStore.set(SleepState.SLEEPING)
                runCatching { app.sleepRepository.startSleep(now) }
                    .onFailure { Log.e(AppConfig.LOG_TAG, "수면 시작 기록 저장 실패", it) }
                when (val next = nextAlarmText(app)) {
                    null -> "취침을 시작했어요. 알람이 없어요. 알람을 설정해 주세요."
                    "" -> "취침을 시작했어요."
                    else -> "취침을 시작했어요. 다음 알람: $next"
                }
            }
            TagAction.UPDATE_BEDTIME -> {
                runCatching { app.sleepRepository.startSleep(Instant.now()) }
                    .onFailure { Log.e(AppConfig.LOG_TAG, "취침 시각 갱신 실패", it) }
                "취침 시각을 지금으로 다시 기록했어요."
            }
            TagAction.FINISH_SLEEP -> {
                val now = Instant.now()
                app.stateStore.set(SleepState.IDLE)
                runCatching { app.sleepRepository.finish(now, alarmId = null) }
                    .onFailure { Log.e(AppConfig.LOG_TAG, "기상 기록 저장 실패", it) }
                "좋은 아침이에요! 기상을 기록했어요."
            }
            // 알람을 끈 뒤 태그를 조금 오래 대고 있으면 다시 읽힌다. 안내 없이 넘어간다
            TagAction.WAKE_WITHOUT_SLEEP -> null
            // 알람 화면이 떠 있지 않아도 울리는 알람의 태그면 바로 센다(B). 조건을 채우면 알람이 꺼진다
            TagAction.RINGING -> RingingTags.onTag(app, payload)
            TagAction.UNKNOWN_TAG -> "등록되지 않은 태그예요. 설정에서 태그를 등록해 주세요."
        }
        if (message == null) return
        withContext(Dispatchers.Main) {
            Toast.makeText(app, message, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * 우리 앱이 실제로 예약한 다음 알람 시각. 시스템에 예약된 알람이 다른 앱 것이면,
     * 켜진 알람이 있는지만 보고 시각은 표시하지 않는다(빈 문자열). 알람이 없으면 null.
     */
    private suspend fun nextAlarmText(app: SleepAlarmApp): String? {
        val info = app.getSystemService(AlarmManager::class.java).nextAlarmClock
        if (info != null && info.showIntent?.creatorPackage == app.packageName) {
            return format(Instant.ofEpochMilli(info.triggerTime))
        }
        val hasEnabled = runCatching { app.alarmRepository.alarms().first().any { it.enabled } }.getOrDefault(false)
        return if (hasEnabled) "" else null
    }

    private fun format(at: Instant): String {
        val time = at.atZone(ZoneId.systemDefault())
        val today = LocalDate.now()
        return when (time.toLocalDate()) {
            today -> time.format(timeFormat)
            today.plusDays(1) -> "내일 " + time.format(timeFormat)
            else -> time.format(dateTimeFormat)
        }
    }

    private fun Intent.ndefMessages(): List<NdefMessage> =
        IntentCompat.getParcelableArrayExtra(this, NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            ?.filterIsInstance<NdefMessage>()
            .orEmpty()
}
