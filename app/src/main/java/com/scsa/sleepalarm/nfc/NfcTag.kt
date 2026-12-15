package com.scsa.sleepalarm.nfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import com.scsa.sleepalarm.core.AppConfig

enum class TagKind { BED, WAKE, UNKNOWN }

/**
 * MIME과 내용이 모두 맞을 때만 BED/WAKE로 인정한다. Android에 의존하지 않아 단위 테스트할 수 있다.
 * 내용은 UTF-8 문자열 "bed" 또는 "wake"와 정확히 같아야 한다.
 */
fun classifyTag(mimeType: String?, payload: ByteArray?): TagKind {
    if (mimeType == null || payload == null) return TagKind.UNKNOWN
    if (!mimeType.equals(AppConfig.NFC_MIME, ignoreCase = true)) return TagKind.UNKNOWN
    return when (payload.toString(Charsets.UTF_8)) {
        AppConfig.TAG_BED -> TagKind.BED
        AppConfig.TAG_WAKE -> TagKind.WAKE
        else -> TagKind.UNKNOWN
    }
}

/** 메시지의 레코드 중 우리 MIME 레코드를 찾아 종류를 판별한다. */
fun NdefMessage?.tagKind(): TagKind {
    val records = this?.records ?: return TagKind.UNKNOWN
    return records.asSequence()
        .filter { it.tnf == NdefRecord.TNF_MIME_MEDIA }
        .map { classifyTag(it.toMimeType(), it.payload) }
        .firstOrNull { it != TagKind.UNKNOWN }
        ?: TagKind.UNKNOWN
}

/** ReaderMode 콜백으로 받은 태그를 판별한다. NDEF가 아니면 UNKNOWN. */
fun Tag.tagKind(): TagKind =
    runCatching { Ndef.get(this)?.cachedNdefMessage.tagKind() }.getOrDefault(TagKind.UNKNOWN)
