package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.BeaconConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeaconInputTest {

    private fun ok(mac: String, uuid: String = "", major: String = "", minor: String = ""): BeaconConfig {
        val result = parseBeaconInput(mac, uuid, major, minor)
        assertTrue("오류: $result", result is BeaconInputResult.Ok)
        return (result as BeaconInputResult.Ok).config
    }

    private fun error(mac: String, uuid: String = "", major: String = "", minor: String = ""): String {
        val result = parseBeaconInput(mac, uuid, major, minor)
        assertTrue("통과하면 안 됨: $result", result is BeaconInputResult.Error)
        return (result as BeaconInputResult.Error).message
    }

    @Test
    fun `MAC만 넣어도 등록된다`() {
        assertEquals(BeaconConfig("AC:23:3F:5B:DE:33"), ok("AC:23:3F:5B:DE:33"))
    }

    @Test
    fun `MAC은 소문자와 하이픈도 받아 대문자 콜론으로 바꾼다`() {
        assertEquals("AC:23:3F:5B:DE:33", ok(" ac-23-3f-5b-de-33 ").mac)
    }

    @Test
    fun `MAC이 비었거나 형식이 틀리면 오류`() {
        assertEquals("MAC 주소를 입력해 주세요.", error(""))
        error("AC:23:3F:5B:DE")
        error("AC:23:3F:5B:DE:3G")
        error("AC233F5BDE33")
    }

    @Test
    fun `UUID는 소문자로 저장한다`() {
        val config = ok("AC:23:3F:5B:DE:33", uuid = "E2C56DB5-DFFB-48D2-B060-D0F5A71096E0")
        assertEquals("e2c56db5-dffb-48d2-b060-d0f5a71096e0", config.uuid)
    }

    @Test
    fun `UUID 형식이 틀리면 오류`() {
        error("AC:23:3F:5B:DE:33", uuid = "e2c56db5dffb48d2b060d0f5a71096e0")
        error("AC:23:3F:5B:DE:33", uuid = "xyz")
    }

    @Test
    fun `Major Minor는 0부터 65535까지`() {
        val uuid = "e2c56db5-dffb-48d2-b060-d0f5a71096e0"
        val config = ok("AC:23:3F:5B:DE:33", uuid, "0", "65535")
        assertEquals(0, config.major)
        assertEquals(65535, config.minor)
        error("AC:23:3F:5B:DE:33", uuid, "65536", "")
        error("AC:23:3F:5B:DE:33", uuid, "-1", "")
        error("AC:23:3F:5B:DE:33", uuid, "", "abc")
    }

    @Test
    fun `Major Minor만 넣고 UUID가 없으면 오류`() {
        assertEquals("Major·Minor를 쓰려면 UUID도 입력해 주세요.", error("AC:23:3F:5B:DE:33", major = "1"))
    }
}
