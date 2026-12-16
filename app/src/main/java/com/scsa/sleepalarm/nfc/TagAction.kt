package com.scsa.sleepalarm.nfc

import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.TagType

/** 태그 인텐트(NDEF_DISCOVERED)를 받았을 때 할 일. PRD 4절 상태 전환표. */
enum class TagAction {
    /** IDLE + 침대 태그 → SLEEPING, 진행 중 기록 생성 */
    START_SLEEP,
    /** SLEEPING + 침대 태그 → 취침 시각을 지금으로 바꿈(마지막으로 찍은 시각이 취침 시각) */
    UPDATE_BEDTIME,
    /** SLEEPING + 기상 태그(알람 없이) → IDLE, 진행 중 기록 완료 */
    FINISH_SLEEP,
    /** IDLE + 기상 태그 → 안내만 */
    WAKE_WITHOUT_SLEEP,
    /** RINGING → 바꾸지 않음. 해제는 알람 화면(AlarmActivity)에서 한다 */
    RINGING,
    /** 형식이 틀렸거나 DB에 없는 태그 */
    UNKNOWN_TAG,
}

/**
 * Android에 의존하지 않는 판정 함수.
 * [registered]는 [payload]의 ID로 DB에서 찾은 태그다. 없거나 종류가 다르면 모르는 태그로 본다.
 */
fun decideTagAction(state: SleepState, payload: TagPayload?, registered: NfcTag?): TagAction {
    if (payload == null || registered == null || registered.id != payload.id || registered.type != payload.type) {
        return if (state == SleepState.RINGING) TagAction.RINGING else TagAction.UNKNOWN_TAG
    }
    return when (state) {
        SleepState.RINGING -> TagAction.RINGING
        SleepState.IDLE -> when (payload.type) {
            TagType.BED -> TagAction.START_SLEEP
            TagType.WAKE -> TagAction.WAKE_WITHOUT_SLEEP
        }
        SleepState.SLEEPING -> when (payload.type) {
            TagType.BED -> TagAction.UPDATE_BEDTIME
            TagType.WAKE -> TagAction.FINISH_SLEEP
        }
    }
}
