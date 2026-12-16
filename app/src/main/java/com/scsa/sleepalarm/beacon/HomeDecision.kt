package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.BeaconProblem
import com.scsa.sleepalarm.core.HomeCheck

// 집 확인 결과로 알람을 어떻게 끌지 정한다. Android에 의존하지 않아 단위 테스트가 가능하다.

/**
 * 비콘이 잡혀 집에 있다고 확인되면(HOME) 기상 태그로만 끈다.
 * 집 밖(AWAY)이거나 판단할 수 없으면(UNKNOWN) 끄기 버튼으로 끌 수 있는 기본 알람으로 울린다.
 */
fun needsTag(check: HomeCheck): Boolean = check == HomeCheck.HOME

/** 비콘을 스캔할 수 없는 이유. 화면 문구로 쓴다 */
fun BeaconProblem.message(): String = when (this) {
    BeaconProblem.NOT_SUPPORTED -> "이 기기는 블루투스를 지원하지 않아요."
    BeaconProblem.NOT_REGISTERED -> "등록된 비콘이 없어요."
    BeaconProblem.NO_PERMISSION -> "근처 기기·위치 권한이 없어요."
    BeaconProblem.NO_BACKGROUND_LOCATION -> "위치 권한이 '항상 허용'이 아니에요."
    BeaconProblem.BLUETOOTH_OFF -> "블루투스가 꺼져 있어요."
    BeaconProblem.LOCATION_OFF -> "위치가 꺼져 있어요."
}

/** 기본 알람으로 울린 이유. 알람 화면에 보여 준다 */
fun basicReason(check: HomeCheck, problem: BeaconProblem?): String = when {
    check == HomeCheck.AWAY -> "집 비콘이 잡히지 않아 기본 알람으로 울렸어요."
    problem != null -> "${problem.message()} 기본 알람으로 울렸어요."
    else -> "비콘을 확인하지 못해 기본 알람으로 울렸어요."
}
