package com.scsa.sleepalarm.nfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.TagType
import java.util.UUID

// 태그 형식(PRD 7절): NDEF MIME 레코드 1개, MIME application/vnd.sleepalarm.tag, 내용은 UTF-8 "종류:UUID".
// 예: "bed:3f1c2b4a-…", "wake:9a2e…". 형식이 맞아도 DB에 등록된 ID인지는 호출하는 쪽이 TagRepository.find()로 확인한다.

/** 태그에서 읽은 내용. id는 소문자 UUID 문자열이다. */
data class TagPayload(val type: TagType, val id: String)

private val UUID_PATTERN = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", RegexOption.IGNORE_CASE)

fun newTagId(): String = UUID.randomUUID().toString()

private fun TagType.prefix(): String = when (this) {
    TagType.BED -> AppConfig.TAG_BED
    TagType.WAKE -> AppConfig.TAG_WAKE
}

/** 태그에 쓸 내용. Android에 의존하지 않는다. */
fun encodeTagPayload(type: TagType, id: String): ByteArray = "${type.prefix()}:$id".toByteArray(Charsets.UTF_8)

/**
 * MIME과 "종류:UUID" 형식이 모두 맞을 때만 값을 돌려준다. 아니면 null(모르는 태그).
 * MIME은 대소문자를 무시하고, 종류는 정확히 "bed"/"wake"여야 한다. Android에 의존하지 않는다.
 */
fun parseTagPayload(mimeType: String?, payload: ByteArray?): TagPayload? {
    if (mimeType == null || payload == null) return null
    if (!mimeType.equals(AppConfig.NFC_MIME, ignoreCase = true)) return null
    val text = payload.toString(Charsets.UTF_8)
    val prefix = text.substringBefore(':', missingDelimiterValue = "")
    val id = text.substringAfter(':', missingDelimiterValue = "")
    val type = when (prefix) {
        AppConfig.TAG_BED -> TagType.BED
        AppConfig.TAG_WAKE -> TagType.WAKE
        else -> return null
    }
    if (!UUID_PATTERN.matches(id)) return null
    return TagPayload(type, id.lowercase())
}

/** 태그에 쓸 NDEF 메시지 */
fun tagMessage(type: TagType, id: String): NdefMessage =
    NdefMessage(NdefRecord.createMime(AppConfig.NFC_MIME, encodeTagPayload(type, id)))

/** 메시지의 레코드 중 우리 형식의 레코드를 찾는다. NDEF_DISCOVERED 인텐트에서 쓴다. */
fun NdefMessage?.tagPayload(): TagPayload? {
    val records = this?.records ?: return null
    return records.asSequence()
        .filter { it.tnf == NdefRecord.TNF_MIME_MEDIA }
        .mapNotNull { parseTagPayload(it.toMimeType(), it.payload) }
        .firstOrNull()
}

/** ReaderMode 콜백으로 받은 태그를 읽는다. NDEF가 아니면 null. */
fun Tag.tagPayload(): TagPayload? =
    runCatching { Ndef.get(this)?.cachedNdefMessage.tagPayload() }.getOrNull()

// ---- v1 호환: B의 AlarmActivity가 쓴다. B5에서 tagPayload() + DB 확인으로 바꾸면 지운다 ----

enum class TagKind { BED, WAKE, UNKNOWN }

private fun TagPayload?.kind(): TagKind = when (this?.type) {
    TagType.BED -> TagKind.BED
    TagType.WAKE -> TagKind.WAKE
    null -> TagKind.UNKNOWN
}

fun NdefMessage?.tagKind(): TagKind = tagPayload().kind()

fun Tag.tagKind(): TagKind = tagPayload().kind()
