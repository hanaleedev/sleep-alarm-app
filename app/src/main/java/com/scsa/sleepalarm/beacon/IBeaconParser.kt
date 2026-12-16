package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.BeaconConfig
import java.nio.ByteBuffer
import java.util.UUID

data class IBeacon(
    val uuid: UUID,
    val major: Int,
    val minor: Int,
    /** 1m 거리에서 측정한 RSSI(dBm). 부호 있는 값 */
    val txPower: Int,
)

/**
 * iBeacon 제조사 데이터 파서. Android에 의존하지 않아 단위 테스트가 가능하다. (v1에서 복원)
 *
 * 입력은 `ScanRecord.getManufacturerSpecificData(APPLE_COMPANY_ID)` 값이다(회사 ID 2바이트 제외).
 * 형식: `02 15` + UUID 16 + Major 2 + Minor 2 + TxPower 1 (Major·Minor는 big-endian)
 */
object IBeaconParser {
    const val APPLE_COMPANY_ID = 0x004C

    private const val TYPE: Byte = 0x02
    private const val LENGTH: Byte = 0x15
    private const val DATA_SIZE = 23

    fun parse(data: ByteArray?): IBeacon? {
        if (data == null || data.size < DATA_SIZE) return null
        if (data[0] != TYPE || data[1] != LENGTH) return null

        val buffer = ByteBuffer.wrap(data)  // 기본 big-endian
        val uuid = UUID(buffer.getLong(2), buffer.getLong(10))
        val major = buffer.getShort(18).toInt() and 0xFFFF
        val minor = buffer.getShort(20).toInt() and 0xFFFF
        val txPower = data[22].toInt()

        return IBeacon(uuid, major, minor, txPower)
    }

    /**
     * MAC이 같은 기기에서 받은 제조사 데이터가 등록한 비콘인지.
     * UUID를 등록하지 않았으면 MAC만으로 인정한다. 등록했으면 UUID와(넣은 경우) Major·Minor가 같아야 한다.
     */
    fun matches(data: ByteArray?, config: BeaconConfig): Boolean {
        val uuid = config.uuid ?: return true
        val beacon = parse(data) ?: return false
        return beacon.uuid == UUID.fromString(uuid) &&
            (config.major == null || beacon.major == config.major) &&
            (config.minor == null || beacon.minor == config.minor)
    }

    /** ScanFilter.setManufacturerData용 데이터: `02 15` + UUID + Major + Minor, 비교하지 않는 자리는 0 */
    fun filterData(uuid: UUID, major: Int?, minor: Int?): ByteArray =
        ByteBuffer.allocate(DATA_SIZE)
            .put(TYPE)
            .put(LENGTH)
            .putLong(uuid.mostSignificantBits)
            .putLong(uuid.leastSignificantBits)
            .putShort((major ?: 0).toShort())
            .putShort((minor ?: 0).toShort())
            .array()

    /** ScanFilter용 마스크: `02 15` + UUID는 항상, Major·Minor는 등록한 경우만 비교. TxPower는 무시 */
    fun filterMask(hasMajor: Boolean, hasMinor: Boolean): ByteArray = ByteArray(DATA_SIZE) { i ->
        val compare = when (i) {
            in 0..17 -> true
            18, 19 -> hasMajor
            20, 21 -> hasMinor
            else -> false
        }
        if (compare) 0xFF.toByte() else 0
    }
}
