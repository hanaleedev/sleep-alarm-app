package com.scsa.sleepalarm.alarm

import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.nfc.TagPayload

// 알람 화면에서 찍은 태그로 알람을 끌 수 있는지 판정한다. Android에 의존하지 않아 단위 테스트가 가능하다.

/** 찍은 태그의 판정 결과 */
enum class TagCheck {
    /** 지정된 기상 태그. 알람을 끈다 */
    DISMISS,
    /** 등록된 침대 태그 */
    BED,
    /** 등록된 기상 태그지만 이 알람에 지정되지 않음 */
    NOT_ASSIGNED,
    /** 우리 형식이 아니거나 등록되지 않은 태그 */
    UNKNOWN,
}

/**
 * 이 알람을 끌 수 있는 태그 ID.
 * 울린 알람들의 태그를 합치고(같은 시각 알람이 여러 개면 모두), 지금 등록된 기상 태그만 남긴다.
 * 남는 것이 없으면(테스트 알람, 알람을 못 읽음) 알람을 끌 수 있도록 등록된 기상 태그 전부를 허용한다.
 */
fun allowedTagIds(alarmTagIds: Collection<Set<String>>, registeredWakeIds: Set<String>): Set<String> {
    val assigned = alarmTagIds.flatten().toSet() intersect registeredWakeIds
    return assigned.ifEmpty { registeredWakeIds }
}

/** [payload]는 태그에서 읽은 내용(형식이 안 맞으면 null), [registeredIds]는 등록된 모든 태그(침대 포함) ID */
fun checkTag(payload: TagPayload?, allowedIds: Set<String>, registeredIds: Set<String>): TagCheck = when {
    payload == null || payload.id !in registeredIds -> TagCheck.UNKNOWN
    payload.id in allowedIds -> TagCheck.DISMISS
    payload.type == TagType.BED -> TagCheck.BED
    else -> TagCheck.NOT_ASSIGNED
}
