package com.scsa.sleepalarm.core

object AppConfig {
    const val LOG_TAG = "SleepAlarm"

    const val NFC_MIME = "application/vnd.sleepalarm.tag"
    const val TAG_BED = "bed"          // 태그 내용 "bed:<UUID>" (A2에서 적용)
    const val TAG_WAKE = "wake"        // 태그 내용 "wake:<UUID>" (A2에서 적용)

    /** 평균 취침 시각 계산: 이보다 이른 시각은 다음 날로 본다 */
    const val BEDTIME_EARLIEST_HOUR = 18

    // 집 확인용 비콘 (B8, PRD F11). v1 값 그대로
    const val BEACON_UUID = "e2c56db5-dffb-48d2-b060-d0f5a71096e0"
    // 위 UUID는 흔한 기본값이라 다른 비콘과 겹친다. Major·Minor까지 비교한다
    const val BEACON_MAJOR = 0
    const val BEACON_MINOR = 0
    // 같은 UUID·Major·Minor를 방송하는 다른 비콘이 있어 MAC으로 구분한다. 대문자로 쓴다
    const val BEACON_MAC = "AC:23:3F:5B:DE:33"
    /** 비콘을 한 번 찾는 최대 시간. 잡히면 바로 멈춘다(미리 찾기가 없었을 때의 알람 시각, 비콘 연결 확인) */
    const val BEACON_SCAN_TIMEOUT_MS = 30_000L
    /** 알람 시각보다 이만큼 먼저 비콘을 찾기 시작해 정각에 울린다(7시 알람이면 6시 59분부터 7시까지) */
    const val BEACON_PRESCAN_MS = 60_000L
}
