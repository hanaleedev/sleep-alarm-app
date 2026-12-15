package com.scsa.sleepalarm.nfc

import org.junit.Assert.assertEquals
import org.junit.Test

class NfcTagTest {

    private val mime = "application/vnd.sleepalarm.tag"

    @Test
    fun wakeTag() {
        assertEquals(TagKind.WAKE, classifyTag(mime, "wake".toByteArray()))
    }

    @Test
    fun bedTag() {
        assertEquals(TagKind.BED, classifyTag(mime, "bed".toByteArray()))
    }

    @Test
    fun mimeIsCaseInsensitive() {
        assertEquals(TagKind.WAKE, classifyTag("Application/VND.SleepAlarm.Tag", "wake".toByteArray()))
    }

    @Test
    fun wrongMimeIsUnknown() {
        assertEquals(TagKind.UNKNOWN, classifyTag("text/plain", "wake".toByteArray()))
    }

    @Test
    fun unknownContentIsUnknown() {
        assertEquals(TagKind.UNKNOWN, classifyTag(mime, "hello".toByteArray()))
        assertEquals(TagKind.UNKNOWN, classifyTag(mime, "WAKE".toByteArray()))
        assertEquals(TagKind.UNKNOWN, classifyTag(mime, "wake\n".toByteArray()))
        assertEquals(TagKind.UNKNOWN, classifyTag(mime, ByteArray(0)))
    }

    @Test
    fun missingValuesAreUnknown() {
        assertEquals(TagKind.UNKNOWN, classifyTag(null, "wake".toByteArray()))
        assertEquals(TagKind.UNKNOWN, classifyTag(mime, null))
    }
}
