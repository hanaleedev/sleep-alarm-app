package com.scsa.sleepalarm.core

object AppConfig {
    const val LOG_TAG = "SleepAlarm"

    const val BEACON_UUID = "e2c56db5-dffb-48d2-b060-d0f5a71096e0"  // Major 0, Minor 0 (UUID로만 구분)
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
