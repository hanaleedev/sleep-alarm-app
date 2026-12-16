package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.AppConfig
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

    /** 비교할 비콘 UUID. UUID 객체로 비교하므로 대소문자와 상관없다. */
    val TARGET_UUID: UUID = UUID.fromString(AppConfig.BEACON_UUID)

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

    /** 대상 비콘(UUID·Major·Minor가 모두 같음)일 때만 결과를 돌려준다. */
    fun parseTarget(
        data: ByteArray?,
        target: UUID = TARGET_UUID,
        major: Int = AppConfig.BEACON_MAJOR,
        minor: Int = AppConfig.BEACON_MINOR,
    ): IBeacon? =
        parse(data)?.takeIf { it.uuid == target && it.major == major && it.minor == minor }

    /** ScanFilter.setManufacturerData용 데이터: `02 15` + UUID + Major + Minor, TxPower 자리는 0 */
    fun filterData(
        target: UUID = TARGET_UUID,
        major: Int = AppConfig.BEACON_MAJOR,
        minor: Int = AppConfig.BEACON_MINOR,
    ): ByteArray =
        ByteBuffer.allocate(DATA_SIZE)
            .put(TYPE)
            .put(LENGTH)
            .putLong(target.mostSignificantBits)
            .putLong(target.leastSignificantBits)
            .putShort(major.toShort())
            .putShort(minor.toShort())
            .array()

    /** ScanFilter용 마스크: 앞 22바이트(`02 15` + UUID + Major + Minor)를 비교하고 TxPower는 무시 */
    fun filterMask(): ByteArray = ByteArray(DATA_SIZE) { i -> if (i < 22) 0xFF.toByte() else 0 }
}
