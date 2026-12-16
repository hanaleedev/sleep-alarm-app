package com.scsa.sleepalarm.alarm

import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.nfc.TagPayload
import org.junit.Assert.assertEquals
import org.junit.Test

class TagCheckTest {

    private val bed = TagPayload(TagType.BED, "bed-1")
    private val toilet = TagPayload(TagType.WAKE, "wake-1")
    private val door = TagPayload(TagType.WAKE, "wake-2")
    private val registered = setOf("bed-1", "wake-1", "wake-2")
    private val registeredWake = setOf("wake-1", "wake-2")

    @Test
    fun `지정된 기상 태그면 해제`() {
        assertEquals(TagCheck.DISMISS, checkTag(toilet, setOf("wake-1"), registered))
    }

    @Test
    fun `지정되지 않은 기상 태그는 해제하지 않는다`() {
        assertEquals(TagCheck.NOT_ASSIGNED, checkTag(door, setOf("wake-1"), registered))
    }

    @Test
    fun `침대 태그는 해제하지 않는다`() {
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
        val allowed = allowedTagIds(listOf(setOf("wake-1"), setOf("wake-2")), registeredWake)
        assertEquals(setOf("wake-1", "wake-2"), allowed)
    }

    @Test
    fun `삭제된 태그는 허용 목록에서 빠진다`() {
        assertEquals(setOf("wake-1"), allowedTagIds(listOf(setOf("wake-1", "wake-old")), registeredWake))
    }

    @Test
    fun `지정 태그를 알 수 없으면 등록된 기상 태그 전부를 허용한다`() {
        assertEquals(registeredWake, allowedTagIds(emptyList(), registeredWake))
        assertEquals(registeredWake, allowedTagIds(listOf(setOf("wake-old")), registeredWake))
    }
}
