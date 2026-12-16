package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.BeaconProblem
import com.scsa.sleepalarm.core.HomeCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDecisionTest {

    @Test
    fun `비콘이 잡히면 태그로만 끈다`() {
        assertTrue(needsTag(HomeCheck.HOME))
    }

    @Test
    fun `비콘이 안 잡히거나 판단할 수 없으면 기본 알람`() {
        assertFalse(needsTag(HomeCheck.AWAY))
        assertFalse(needsTag(HomeCheck.UNKNOWN))
    }

    @Test
    fun `집 밖 문구`() {
        assertEquals("집 비콘이 잡히지 않아 기본 알람으로 울렸어요.", basicReason(HomeCheck.AWAY, null))
    }

    @Test
    fun `판단할 수 없을 때는 이유를 붙인다`() {
        assertEquals(
            "블루투스가 꺼져 있어요. 기본 알람으로 울렸어요.",
            basicReason(HomeCheck.UNKNOWN, BeaconProblem.BLUETOOTH_OFF),
        )
    }

    @Test
    fun `이유를 모르는 스캔 실패`() {
        assertEquals("비콘을 확인하지 못해 기본 알람으로 울렸어요.", basicReason(HomeCheck.UNKNOWN, null))
    }
}
