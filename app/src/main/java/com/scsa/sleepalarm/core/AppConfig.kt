package com.scsa.sleepalarm.core

object AppConfig {
    const val LOG_TAG = "SleepAlarm"

    const val BEACON_UUID = "e2c56db5-dffb-48d2-b060-d0f5a71096e0"
    // 위 UUID는 흔한 기본값이라 다른 비콘과 겹친다. Major·Minor까지 비교한다
    const val BEACON_MAJOR = 0
    const val BEACON_MINOR = 0
    // 같은 UUID·Major·Minor를 방송하는 다른 비콘이 있어 MAC으로 구분한다. 대문자로 쓴다
    const val BEACON_MAC = "AC:23:3F:5B:DE:33"
    const val ENTER_RSSI = -75
    const val EXIT_RSSI = -85
    const val ENTER_COUNT = 3
    const val EXIT_TIMEOUT_MS = 30_000L
    const val WARNING_INTERVAL_MS = 5 * 60_000L
    const val EMERGENCY_DELAY_MS = 10 * 60_000L
    const val NFC_MIME = "application/vnd.sleepalarm.tag"
    const val TAG_BED = "bed"          // NFC #1
    const val TAG_WAKE = "wake"        // NFC #2
}
