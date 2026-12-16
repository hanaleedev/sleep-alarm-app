package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.BeaconConfig

// 비콘 등록 입력값 검사. Android에 의존하지 않아 단위 테스트가 가능하다.

sealed interface BeaconInputResult {
    data class Ok(val config: BeaconConfig) : BeaconInputResult
    data class Error(val message: String) : BeaconInputResult
}

private val MAC_REGEX = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")
private val UUID_REGEX = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

/**
 * 화면에 입력한 값을 검사해 [BeaconConfig]로 바꾼다.
 * MAC은 필수이고 `-` 구분자와 소문자도 받는다. UUID·Major·Minor는 비워 두면 비교하지 않는다.
 */
fun parseBeaconInput(mac: String, uuid: String, major: String, minor: String): BeaconInputResult {
    val macValue = mac.trim().uppercase().replace('-', ':')
    if (macValue.isEmpty()) return BeaconInputResult.Error("MAC 주소를 입력해 주세요.")
    if (!MAC_REGEX.matches(macValue)) return BeaconInputResult.Error("MAC 주소 형식이 맞지 않아요. 예: AC:23:3F:5B:DE:33")

    val uuidValue = uuid.trim().lowercase().ifEmpty { null }
    if (uuidValue != null && !UUID_REGEX.matches(uuidValue)) {
        return BeaconInputResult.Error("UUID 형식이 맞지 않아요. 예: e2c56db5-dffb-48d2-b060-d0f5a71096e0")
    }

    val majorValue = parseId(major) ?: return BeaconInputResult.Error("Major는 0~65535 숫자로 입력해 주세요.")
    val minorValue = parseId(minor) ?: return BeaconInputResult.Error("Minor는 0~65535 숫자로 입력해 주세요.")
    if (uuidValue == null && (majorValue.value != null || minorValue.value != null)) {
        return BeaconInputResult.Error("Major·Minor를 쓰려면 UUID도 입력해 주세요.")
    }

    return BeaconInputResult.Ok(BeaconConfig(macValue, uuidValue, majorValue.value, minorValue.value))
}

/** 비어 있으면 값 없음, 0~65535 숫자면 그 값, 아니면 null(오류) */
private fun parseId(text: String): OptionalId? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return OptionalId(null)
    val value = trimmed.toIntOrNull() ?: return null
    return if (value in 0..65535) OptionalId(value) else null
}

private class OptionalId(val value: Int?)
