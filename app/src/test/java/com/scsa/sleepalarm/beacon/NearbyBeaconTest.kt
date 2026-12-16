package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.BeaconConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class NearbyBeaconTest {

    private val uuid = UUID.fromString("e2c56db5-dffb-48d2-b060-d0f5a71096e0")
    private fun nearby(mac: String, rssi: Int) = NearbyBeacon(mac, IBeacon(uuid, 1, 2, -59), rssi)

    @Test
    fun `새 MAC은 맨 뒤에 붙는다`() {
        val list = addNearby(addNearby(emptyList(), nearby("AA:AA:AA:AA:AA:AA", -80)), nearby("BB:BB:BB:BB:BB:BB", -40))
        assertEquals(listOf("AA:AA:AA:AA:AA:AA", "BB:BB:BB:BB:BB:BB"), list.map { it.mac })
    }

    @Test
    fun `같은 MAC은 자리를 유지하고 값만 바뀐다`() {
        val list = listOf(nearby("AA:AA:AA:AA:AA:AA", -80), nearby("BB:BB:BB:BB:BB:BB", -40))
        val updated = addNearby(list, nearby("aa:aa:aa:aa:aa:aa", -30))
        assertEquals(2, updated.size)
        assertEquals(-30, updated[0].rssi)
        assertEquals("BB:BB:BB:BB:BB:BB", updated[1].mac)
    }

    @Test
    fun `고르면 MAC과 iBeacon 값을 모두 등록한다`() {
        assertEquals(
            BeaconConfig("AC:23:3F:5B:DE:33", uuid.toString(), 1, 2),
            nearby("ac:23:3f:5b:de:33", -50).toConfig(),
        )
    }
}
