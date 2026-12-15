package com.scsa.sleepalarm.nfc

import android.content.Context
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.util.Log
import android.widget.Toast
import androidx.core.content.IntentCompat
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant

/** NFC #1(bed) 처리. MainActivity가 NDEF_DISCOVERED 인텐트를 받으면 호출한다. */
object BedTagHandler {

    // 화면과 분리된 스코프: 액티비티가 바로 닫혀도 저장은 끝까지 실행된다
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** NFC 인텐트면 처리하고 true를 돌려준다. bed 태그가 아니면 아무것도 하지 않는다. */
    fun handleIntent(context: Context, intent: Intent?): Boolean {
        if (intent?.action != NfcAdapter.ACTION_NDEF_DISCOVERED) return false
        val kind = intent.ndefMessages().firstNotNullOfOrNull { msg ->
            msg.tagKind().takeIf { it != TagKind.UNKNOWN }
        } ?: TagKind.UNKNOWN
        Log.d(AppConfig.LOG_TAG, "NDEF 인텐트 태그: $kind")
        if (kind == TagKind.BED) onBedTag(context)
        return true
    }

    private fun onBedTag(context: Context) {
        val app = context.applicationContext as SleepAlarmApp
        val message = when (app.stateStore.state.value) {
            SleepState.IDLE, SleepState.BEDTIME_WATCH -> {
                startSleep(app)
                if (app.alarmScheduler.nextAlarm.value == null) {
                    "취침 모드를 시작했어요. 예약된 알람이 없어요. 알람을 설정해 주세요."
                } else {
                    "취침 모드를 시작했어요. 잘 자요!"
                }
            }
            // 시작 시각을 바꾸지 않는다
            SleepState.SLEEPING -> "이미 수면 중이에요."
            // 알람은 계속 울린다. MainActivity가 알람 화면으로 보낸다
            SleepState.RINGING -> "침대 태그로는 알람이 꺼지지 않아요. 화장실(현관) 태그를 찍어 주세요."
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    private fun startSleep(app: SleepAlarmApp) {
        val now = Instant.now()
        // 상태 변경이 먼저다. BEDTIME_WATCH에서 바뀌면 BedtimeService가 스스로 멈춘다
        app.stateStore.set(SleepState.SLEEPING)
        scope.launch {
            runCatching { app.sleepRepository.startSleep(now) }
                .onFailure { Log.e(AppConfig.LOG_TAG, "수면 시작 기록 저장 실패", it) }
        }
    }

    private fun Intent.ndefMessages(): List<NdefMessage> =
        IntentCompat.getParcelableArrayExtra(this, NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            ?.filterIsInstance<NdefMessage>()
            .orEmpty()
}
