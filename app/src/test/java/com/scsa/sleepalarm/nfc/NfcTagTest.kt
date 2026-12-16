package com.scsa.sleepalarm.nfc

import com.scsa.sleepalarm.core.TagType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NfcTagTest {

    private val mime = "application/vnd.sleepalarm.tag"
    private val id = "3f1c2b4a-5d6e-4f70-8a9b-0c1d2e3f4a5b"

    private fun parse(text: String, mimeType: String? = mime) = parseTagPayload(mimeType, text.toByteArray())

    @Test
    fun wakeTag() {
        assertEquals(TagPayload(TagType.WAKE, id), parse("wake:$id"))
    }

    @Test
    fun bedTag() {
        assertEquals(TagPayload(TagType.BED, id), parse("bed:$id"))
    }

    @Test
    fun encodeThenParseRoundTrips() {
        for (type in TagType.entries) {
            val newId = newTagId()
            assertEquals(TagPayload(type, newId), parseTagPayload(mime, encodeTagPayload(type, newId)))
        }
    }

    @Test
    fun encodedContentIsKindColonId() {
        assertEquals("bed:$id", encodeTagPayload(TagType.BED, id).toString(Charsets.UTF_8))
        assertEquals("wake:$id", encodeTagPayload(TagType.WAKE, id).toString(Charsets.UTF_8))
    }

    @Test
    fun newTagIdIsLowercaseUuid() {
        val newId = newTagId()
        assertEquals(36, newId.length)
        assertEquals(newId.lowercase(), newId)
        assertTrue(parse("wake:$newId") != null)
    }

    @Test
    fun mimeIsCaseInsensitive() {
        assertEquals(TagPayload(TagType.WAKE, id), parse("wake:$id", "Application/VND.SleepAlarm.Tag"))
    }

    @Test
    fun uppercaseIdIsNormalizedToLowercase() {
        assertEquals(TagPayload(TagType.WAKE, id), parse("wake:${id.uppercase()}"))
    }

    @Test
    fun wrongMimeIsUnknown() {
        assertNull(parse("wake:$id", "text/plain"))
    }

    @Test
    fun v1ContentWithoutIdIsUnknown() {
        assertNull(parse("bed"))
        assertNull(parse("wake"))
        assertNull(parse("wake:"))
    }

    @Test
    fun wrongKindIsUnknown() {
        assertNull(parse("WAKE:$id"))
        assertNull(parse("sleep:$id"))
        assertNull(parse(":$id"))
    }

    @Test
    fun malformedIdIsUnknown() {
        assertNull(parse("wake:hello"))
        assertNull(parse("wake:$id\n"))
        assertNull(parse("wake: $id"))
        assertNull(parse("wake:$id:extra"))
        assertNull(parse("wake:${id.replace("-", "")}"))
        assertNull(parse(""))
    }

    @Test
    fun missingValuesAreUnknown() {
        assertNull(parseTagPayload(null, "wake:$id".toByteArray()))
        assertNull(parseTagPayload(mime, null))
    }
}
