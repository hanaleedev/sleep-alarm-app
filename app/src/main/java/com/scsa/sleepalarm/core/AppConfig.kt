package com.scsa.sleepalarm.core

object AppConfig {
    const val LOG_TAG = "SleepAlarm"

    const val NFC_MIME = "application/vnd.sleepalarm.tag"
    const val TAG_BED = "bed"          // 태그 내용 "bed:<UUID>" (A2에서 적용)
    const val TAG_WAKE = "wake"        // 태그 내용 "wake:<UUID>" (A2에서 적용)

    /** 평균 취침 시각 계산: 이보다 이른 시각은 다음 날로 본다 */
    const val BEDTIME_EARLIEST_HOUR = 18
}
