package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.BeaconConfig

/** 비콘 연결 화면에서 검색한 주변 iBeacon 하나 */
data class NearbyBeacon(val mac: String, val beacon: IBeacon, val rssi: Int) {
    /** 고르면 MAC과 iBeacon 값을 모두 등록한다 */
    fun toConfig(): BeaconConfig =
        BeaconConfig(mac.uppercase(), beacon.uuid.toString(), beacon.major, beacon.minor)
}

/**
 * 검색 결과를 목록에 반영한다. 이미 있는 MAC이면 그 자리에서 값만 바꾸고, 새 MAC은 맨 뒤에 붙인다.
 * 누르는 도중 목록이 움직이지 않도록 신호 세기로 다시 정렬하지 않는다.
 */
fun addNearby(list: List<NearbyBeacon>, found: NearbyBeacon): List<NearbyBeacon> {
    val index = list.indexOfFirst { it.mac.equals(found.mac, ignoreCase = true) }
    return if (index < 0) list + found else list.toMutableList().also { it[index] = found }
}
