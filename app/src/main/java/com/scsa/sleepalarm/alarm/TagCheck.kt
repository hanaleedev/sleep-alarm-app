package com.scsa.sleepalarm.alarm

import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.nfc.TagPayload

// 알람 화면에서 찍은 태그로 알람을 끌 수 있는지 판정한다. Android에 의존하지 않아 단위 테스트가 가능하다.

/** 찍은 태그의 판정 결과 */
enum class TagCheck {
    /** 이 알람에 지정된 기상 태그 */
    MATCH,
    /** 등록된 침대 태그 */
    BED,
    /** 등록된 기상 태그지만 이 알람에 지정되지 않음 */
    NOT_ASSIGNED,
    /** 우리 형식이 아니거나 등록되지 않은 태그 */
    UNKNOWN,
}

/** 알람을 끄는 조건. [needAll]이면 [tagIds]를 모두 찍어야 하고, 아니면 하나만 찍으면 된다 */
data class DismissRule(val tagIds: Set<String>, val needAll: Boolean)

/**
 * 이 알람을 끄는 조건.
 * 울린 알람들의 태그를 합치고(같은 시각 알람이 여러 개면 모두), 지금 등록된 기상 태그만 남긴다. 남은 태그를 **모두** 찍어야 꺼진다.
 * 남는 것이 없으면(테스트 알람, 알람을 못 읽음) 알람을 끌 수 있도록 등록된 기상 태그 중 **하나**만 찍으면 된다.
 */
fun dismissRule(alarmTagIds: Collection<Set<String>>, registeredWakeIds: Set<String>): DismissRule {
    val assigned = alarmTagIds.flatten().toSet() intersect registeredWakeIds
    return if (assigned.isNotEmpty()) DismissRule(assigned, needAll = true)
    else DismissRule(registeredWakeIds, needAll = false)
}

/** 태그 없이 설정한 기본 알람의 이유. 비어 있어 알람 화면에는 끄기 버튼만 보인다(null이면 태그로만 끄므로 빈 문자열로 둔다) */
const val TAGLESS_REASON = ""

/**
 * 울린 알람 중 해제할 태그가 없는 것이 하나라도 있으면 비콘과 관계없이 끄기 버튼으로 끄는 기본 알람이다.
 * 알람을 하나도 읽지 못했으면(테스트 알람 등) 기본 알람으로 보지 않는다.
 */
fun isTaglessAlarm(alarmTagIds: Collection<Set<String>>): Boolean = alarmTagIds.any { it.isEmpty() }

/** 지금까지 찍은 태그([tappedIds])로 알람을 끌 수 있는지 */
fun isDismissed(tappedIds: Set<String>, rule: DismissRule): Boolean =
    if (rule.needAll) rule.tagIds.isNotEmpty() && tappedIds.containsAll(rule.tagIds)
    else tappedIds.any { it in rule.tagIds }

/** [payload]는 태그에서 읽은 내용(형식이 안 맞으면 null), [registeredIds]는 등록된 모든 태그(침대 포함) ID */
fun checkTag(payload: TagPayload?, allowedIds: Set<String>, registeredIds: Set<String>): TagCheck = when {
    payload == null || payload.id !in registeredIds -> TagCheck.UNKNOWN
    payload.id in allowedIds -> TagCheck.MATCH
    payload.type == TagType.BED -> TagCheck.BED
    else -> TagCheck.NOT_ASSIGNED
}
