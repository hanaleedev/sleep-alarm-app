package com.scsa.sleepalarm.core

object AppConfig {
    const val LOG_TAG = "SleepAlarm"

    const val BEACON_UUID = "TODO"     // 실제 비콘 값으로 교체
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
