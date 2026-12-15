package com.scsa.sleepalarm.nfc

import android.nfc.FormatException
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.util.Log
import com.scsa.sleepalarm.core.AppConfig
import java.io.IOException

sealed interface WriteResult {
    data object Success : WriteResult
    data class Failure(val reason: String) : WriteResult
}

/**
 * 태그에 우리 MIME 레코드 하나를 쓴다. 태그와 통신하므로 메인 스레드에서 부르지 않는다.
 * ReaderMode 콜백 스레드에서 부르면 된다.
 */
object NfcTagWriter {

    fun write(tag: Tag, kind: TagKind): WriteResult {
        val content = when (kind) {
            TagKind.BED -> AppConfig.TAG_BED
            TagKind.WAKE -> AppConfig.TAG_WAKE
            TagKind.UNKNOWN -> return WriteResult.Failure("쓸 태그 종류를 골라 주세요.")
        }
        val message = NdefMessage(NdefRecord.createMime(AppConfig.NFC_MIME, content.toByteArray(Charsets.UTF_8)))

        Ndef.get(tag)?.let { return writeNdef(it, message, kind) }
        NdefFormatable.get(tag)?.let { return format(it, message) }
        return WriteResult.Failure("NDEF를 지원하지 않는 태그예요. NFC 스티커 태그(NTAG 등)를 사용해 주세요.")
    }

    private fun writeNdef(ndef: Ndef, message: NdefMessage, kind: TagKind): WriteResult = try {
        ndef.connect()
        when {
            !ndef.isWritable -> WriteResult.Failure("잠긴(읽기 전용) 태그라 쓸 수 없어요.")
            ndef.maxSize < message.byteArrayLength -> WriteResult.Failure("태그 용량이 부족해요.")
            else -> {
                ndef.writeNdefMessage(message)
                // 쓴 내용을 다시 읽어 앱이 인식하는 형식인지 확인한다
                if (ndef.ndefMessage.tagKind() == kind) WriteResult.Success
                else WriteResult.Failure("쓴 내용을 확인하지 못했어요. 다시 대 주세요.")
            }
        }
    } catch (e: Exception) {
        failure(e)
    } finally {
        runCatching { ndef.close() }
    }

    /** 한 번도 포맷되지 않은 태그는 포맷하면서 쓴다 */
    private fun format(formatable: NdefFormatable, message: NdefMessage): WriteResult = try {
        formatable.connect()
        formatable.format(message)
        WriteResult.Success
    } catch (e: Exception) {
        failure(e)
    } finally {
        runCatching { formatable.close() }
    }

    private fun failure(e: Exception): WriteResult.Failure {
        Log.w(AppConfig.LOG_TAG, "태그 쓰기 실패", e)
        return when (e) {
            is IOException -> WriteResult.Failure("쓰는 도중 태그가 떨어졌어요. 태그를 폰에 붙인 채로 다시 시도해 주세요.")
            is FormatException -> WriteResult.Failure("태그 형식이 올바르지 않아요.")
            else -> WriteResult.Failure("태그를 쓰지 못했어요. (${e.javaClass.simpleName})")
        }
    }
}
