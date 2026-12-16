package com.scsa.sleepalarm.beacon

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

// v1에서 복원
class IBeaconParserTest {

    private val uuid = UUID.fromString("e2c56db5-dffb-48d2-b060-d0f5a71096e0")
    private val uuidBytes = byteArrayOf(
        0xE2, 0xC5, 0x6D, 0xB5, 0xDF, 0xFB, 0x48, 0xD2,
        0xB0, 0x60, 0xD0, 0xF5, 0xA7, 0x10, 0x96, 0xE0,
    )

    private fun byteArrayOf(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun iBeaconData(
        prefix: ByteArray = byteArrayOf(0x02, 0x15),
        uuid: ByteArray = uuidBytes,
        major: ByteArray = byteArrayOf(0x00, 0x00),
        minor: ByteArray = byteArrayOf(0x00, 0x00),
        txPower: Int = 0xC5,
    ) = prefix + uuid + major + minor + byteArrayOf(txPower)

    @Test
    fun parsesValidIBeacon() {
        val beacon = IBeaconParser.parse(iBeaconData())

        assertEquals(IBeacon(uuid, 0, 0, -59), beacon)
    }

    @Test
    fun majorAndMinorAreBigEndian() {
        val beacon = IBeaconParser.parse(
            iBeaconData(major = byteArrayOf(0x01, 0x02), minor = byteArrayOf(0x03, 0x04))
        )!!

        assertEquals(0x0102, beacon.major)
        assertEquals(0x0304, beacon.minor)
    }

    @Test
    fun majorAndMinorAreUnsigned() {
        val beacon = IBeaconParser.parse(
            iBeaconData(major = byteArrayOf(0xFF, 0xFF), minor = byteArrayOf(0x80, 0x00))
        )!!

        assertEquals(65535, beacon.major)
        assertEquals(32768, beacon.minor)
    }

    @Test
    fun txPowerIsSigned() {
        assertEquals(-1, IBeaconParser.parse(iBeaconData(txPower = 0xFF))!!.txPower)
        assertEquals(127, IBeaconParser.parse(iBeaconData(txPower = 0x7F))!!.txPower)
    }

    @Test
    fun ignoresExtraTrailingBytes() {
        assertNotNull(IBeaconParser.parse(iBeaconData() + byteArrayOf(0x00)))
    }

    @Test
    fun rejectsWrongPrefix() {
        assertNull(IBeaconParser.parse(iBeaconData(prefix = byteArrayOf(0x02, 0x16))))
        assertNull(IBeaconParser.parse(iBeaconData(prefix = byteArrayOf(0x10, 0x15))))
    }

    @Test
    fun rejectsShortOrNullData() {
        assertNull(IBeaconParser.parse(null))
        assertNull(IBeaconParser.parse(ByteArray(0)))
        assertNull(IBeaconParser.parse(iBeaconData().copyOf(22)))
    }

    @Test
    fun parseTargetAcceptsOnlyTargetUuid() {
        val other = UUID.fromString("fda50693-a4e2-4fb1-afcf-c6eb07647825")

        assertNotNull(IBeaconParser.parseTarget(iBeaconData(), uuid))
        assertNull(IBeaconParser.parseTarget(iBeaconData(), other))
    }

    @Test
    fun parseTargetRejectsOtherMajorOrMinor() {
        // 같은 UUID를 쓰는 다른 팀 비콘
        assertNull(IBeaconParser.parseTarget(iBeaconData(major = byteArrayOf(0x00, 0x01)), uuid, 0, 0))
        assertNull(IBeaconParser.parseTarget(iBeaconData(minor = byteArrayOf(0x27, 0x0F)), uuid, 0, 0))
        assertNotNull(
            IBeaconParser.parseTarget(
                iBeaconData(major = byteArrayOf(0x0A, 0x8C), minor = byteArrayOf(0x00, 0x01)), uuid, 2700, 1,
            )
        )
    }

    @Test
    fun filterDataIsPrefixUuidMajorMinor() {
        val expected = byteArrayOf(0x02, 0x15) + uuidBytes + byteArrayOf(0x01, 0x02, 0xFF, 0xFF, 0x00)

        assertArrayEquals(expected, IBeaconParser.filterData(uuid, 0x0102, 0xFFFF))
    }

    @Test
    fun filterMaskIgnoresOnlyTxPower() {
        val mask = IBeaconParser.filterMask()

        assertEquals(IBeaconParser.filterData().size, mask.size)
        assertTrue(mask.copyOfRange(0, 22).all { it == 0xFF.toByte() })
        assertEquals(0.toByte(), mask[22])
    }

    /** Android ScanFilter와 같은 방식: (data & mask) == (filter & mask) */
    private fun filterMatches(data: ByteArray, filter: ByteArray, mask: ByteArray) =
        mask.indices.all { i -> (data[i].toInt() and mask[i].toInt()) == (filter[i].toInt() and mask[i].toInt()) }

    @Test
    fun filterMatchesTargetWithAnyTxPower() {
        val filter = IBeaconParser.filterData(uuid, 0, 0)
        val mask = IBeaconParser.filterMask()

        assertTrue(filterMatches(iBeaconData(txPower = 0xB0), filter, mask))
        assertTrue(filterMatches(iBeaconData(txPower = 0xC5), filter, mask))
    }

    @Test
    fun filterRejectsOtherMajorOrMinor() {
        val filter = IBeaconParser.filterData(uuid, 0, 0)
        val mask = IBeaconParser.filterMask()

        assertFalse(filterMatches(iBeaconData(major = byteArrayOf(0x00, 0x01)), filter, mask))
        assertFalse(filterMatches(iBeaconData(minor = byteArrayOf(0x01, 0x00)), filter, mask))
    }

    @Test
    fun targetUuidFromAppConfigIgnoresCase() {
        assertEquals(UUID.fromString("E2C56DB5-DFFB-48D2-B060-D0F5A71096E0"), IBeaconParser.TARGET_UUID)
        assertNotNull(IBeaconParser.parseTarget(iBeaconData()))
    }
}
