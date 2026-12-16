package com.scsa.sleepalarm.core

object AppConfig {
    const val LOG_TAG = "SleepAlarm"

    const val NFC_MIME = "application/vnd.sleepalarm.tag"
    const val TAG_BED = "bed"          // 태그 내용 "bed:<UUID>" (A2에서 적용)
    const val TAG_WAKE = "wake"        // 태그 내용 "wake:<UUID>" (A2에서 적용)

    /** 평균 취침 시각 계산: 이보다 이른 시각은 다음 날로 본다 */
    const val BEDTIME_EARLIEST_HOUR = 18

    // 집 확인용 비콘은 설정 → 비콘 연결에서 등록한다(HomeBeacon.register)
    /** 알람 시각에 비콘을 찾는 최대 시간. 잡히면 바로 멈춘다 */
    const val BEACON_SCAN_TIMEOUT_MS = 10_000L
}
