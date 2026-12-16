package com.scsa.sleepalarm.alarm

import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.nfc.TagPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagCheckTest {

    private val bed = TagPayload(TagType.BED, "bed-1")
    private val toilet = TagPayload(TagType.WAKE, "wake-1")
    private val door = TagPayload(TagType.WAKE, "wake-2")
    private val registered = setOf("bed-1", "wake-1", "wake-2")
    private val registeredWake = setOf("wake-1", "wake-2")

    @Test
    fun `태그 없는 알람이 있으면 기본 알람`() {
        assertTrue(isTaglessAlarm(listOf(emptySet())))
    }

    @Test
    fun `같은 시각에 태그 있는 알람과 없는 알람이 같이 울리면 기본 알람`() {
        assertTrue(isTaglessAlarm(listOf(setOf("wake-1"), emptySet())))
    }

    @Test
    fun `모든 알람에 태그가 있거나 알람을 못 읽으면 기본 알람이 아니다`() {
        assertFalse(isTaglessAlarm(listOf(setOf("wake-1"), setOf("wake-2"))))
        assertFalse(isTaglessAlarm(emptyList()))
    }

    @Test
    fun `지정된 기상 태그면 일치`() {
        assertEquals(TagCheck.MATCH, checkTag(toilet, setOf("wake-1"), registered))
    }

    @Test
    fun `지정되지 않은 기상 태그는 일치하지 않는다`() {
        assertEquals(TagCheck.NOT_ASSIGNED, checkTag(door, setOf("wake-1"), registered))
    }

    @Test
    fun `침대 태그는 일치하지 않는다`() {
        assertEquals(TagCheck.BED, checkTag(bed, setOf("wake-1"), registered))
    }

    @Test
    fun `형식이 안 맞는 태그는 모르는 태그`() {
        assertEquals(TagCheck.UNKNOWN, checkTag(null, setOf("wake-1"), registered))
    }

    @Test
    fun `형식이 맞아도 등록되지 않은 태그는 모르는 태그`() {
        val stranger = TagPayload(TagType.WAKE, "wake-9")
        assertEquals(TagCheck.UNKNOWN, checkTag(stranger, setOf("wake-9"), registered))
    }

    @Test
    fun `같은 시각 알람들의 태그를 합친다`() {
        val rule = dismissRule(listOf(setOf("wake-1"), setOf("wake-2")), registeredWake)
        assertEquals(DismissRule(setOf("wake-1", "wake-2"), needAll = true), rule)
    }

    @Test
    fun `삭제된 태그는 조건에서 빠진다`() {
        val rule = dismissRule(listOf(setOf("wake-1", "wake-old")), registeredWake)
        assertEquals(DismissRule(setOf("wake-1"), needAll = true), rule)
    }

    @Test
    fun `지정 태그를 알 수 없으면 등록된 기상 태그 중 하나`() {
        assertEquals(DismissRule(registeredWake, needAll = false), dismissRule(emptyList(), registeredWake))
        assertEquals(DismissRule(registeredWake, needAll = false), dismissRule(listOf(setOf("wake-old")), registeredWake))
    }

    @Test
    fun `태그가 두 개면 둘 다 찍어야 꺼진다`() {
        val rule = DismissRule(setOf("wake-1", "wake-2"), needAll = true)
        assertFalse(isDismissed(emptySet(), rule))
        assertFalse(isDismissed(setOf("wake-1"), rule))
        assertTrue(isDismissed(setOf("wake-1", "wake-2"), rule))
    }

    @Test
    fun `태그가 하나면 그것만 찍으면 꺼진다`() {
        assertTrue(isDismissed(setOf("wake-1"), DismissRule(setOf("wake-1"), needAll = true)))
    }

    @Test
    fun `지정 태그를 알 수 없을 때는 하나만 찍어도 꺼진다`() {
        assertTrue(isDismissed(setOf("wake-2"), DismissRule(registeredWake, needAll = false)))
    }
}
