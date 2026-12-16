package com.scsa.sleepalarm.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.nfc.NfcAdapter
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.TagRepository
import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.nfc.NfcTagWriter
import com.scsa.sleepalarm.nfc.TagPayload
import com.scsa.sleepalarm.nfc.WriteResult
import com.scsa.sleepalarm.nfc.newTagId
import com.scsa.sleepalarm.nfc.tagPayload
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.Instant

private const val READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or
    NfcAdapter.FLAG_READER_NFC_B or
    NfcAdapter.FLAG_READER_NFC_F or
    NfcAdapter.FLAG_READER_NFC_V

private data class Notice(val text: String, val ok: Boolean)

fun TagType.label(): String = when (this) {
    TagType.BED -> "침대 태그"
    TagType.WAKE -> "기상 태그"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 태그 등록: 종류 선택 → 별칭 입력 → 태그를 대면 "종류:UUID"를 쓰고 DB에 등록한다.
 * 이 화면이 보이는 동안 ReaderMode를 켜 두므로 태그 인텐트(수면 시작 등)는 발생하지 않는다.
 */
@Composable
fun TagRegisterScreen(
    tags: TagRepository,
    hasBedTag: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDone)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val adapter = remember { NfcAdapter.getDefaultAdapter(context) }

    var type by rememberSaveable { mutableStateOf(if (hasBedTag) TagType.WAKE else TagType.BED) }
    var alias by rememberSaveable { mutableStateOf(if (hasBedTag) "" else "침대") }
    var waiting by rememberSaveable { mutableStateOf(false) }
    var nfcReady by remember { mutableStateOf(adapter?.isEnabled == true) }
    var notice by remember { mutableStateOf<Notice?>(null) }

    val currentType by rememberUpdatedState(type)
    val currentAlias by rememberUpdatedState(alias.trim())
    val isWaiting by rememberUpdatedState(waiting)

    // ReaderMode 콜백은 메인 스레드가 아니다. 태그 통신과 DB 작업은 여기서 끝내고 결과만 메인으로 넘긴다
    val onTag = NfcAdapter.ReaderCallback { tag ->
        if (!isWaiting) {
            scope.launch { notice = Notice("먼저 종류와 별칭을 정하고 '태그 쓰기'를 눌러 주세요.", ok = false) }
            return@ReaderCallback
        }
        val existing = tag.tagPayload()?.let { runBlocking { tags.find(it.id) } }
        if (existing != null) {
            scope.launch {
                notice = Notice(
                    "이미 '${existing.alias}'(${existing.type.label()})로 등록된 태그예요. 다시 쓰려면 목록에서 먼저 삭제해 주세요.",
                    ok = false,
                )
            }
            return@ReaderCallback
        }

        val payload = TagPayload(currentType, newTagId())
        val result = NfcTagWriter.write(tag, payload)
        val saved = result == WriteResult.Success && runCatching {
            runBlocking { tags.register(NfcTag(payload.id, payload.type, currentAlias, Instant.now())) }
        }.onFailure { Log.e(AppConfig.LOG_TAG, "태그 DB 등록 실패", it) }.isSuccess
        Log.d(AppConfig.LOG_TAG, "태그 등록: type=${payload.type}, result=$result, saved=$saved")

        scope.launch {
            when {
                saved -> {
                    waiting = false
                    Toast.makeText(context, "'$currentAlias' ${payload.type.label()}를 등록했어요.", Toast.LENGTH_SHORT).show()
                    onDone()
                }
                result is WriteResult.Failure -> notice = Notice(result.reason, ok = false)
                else -> notice = Notice("태그에는 썼지만 저장하지 못했어요. 다시 시도해 주세요.", ok = false)
            }
        }
    }

    LifecycleResumeEffect(adapter) {
        nfcReady = adapter?.isEnabled == true
        val activity = context.findActivity()
        if (activity != null) adapter?.enableReaderMode(activity, onTag, READER_FLAGS, null)
        onPauseOrDispose {
            if (activity != null) adapter?.disableReaderMode(activity)
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("NFC 태그 등록", style = MaterialTheme.typography.headlineMedium)
        Text("빈 NFC 스티커 태그에 앱 정보를 써서 등록해요. 태그에 있던 내용은 지워져요.")

        when {
            adapter == null -> Text("이 기기는 NFC를 지원하지 않아요.", color = MaterialTheme.colorScheme.error)
            !nfcReady -> {
                Text("NFC가 꺼져 있어요. NFC를 켜야 태그를 등록할 수 있어요.", color = MaterialTheme.colorScheme.error)
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("NFC 설정") }
            }
        }

        Text("종류", style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            TagType.entries.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = type == item,
                    onClick = {
                        if (type != item && alias == (if (type == TagType.BED) "침대" else "")) {
                            alias = if (item == TagType.BED) "침대" else ""
                        }
                        type = item
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, TagType.entries.size),
                    enabled = !waiting,
                ) { Text(item.label()) }
            }
        }
        Text(
            when (type) {
                TagType.BED -> "침대 옆에 붙여 두고 잠들기 전에 찍어요. 침대 태그는 1개만 둘 수 있어요."
                TagType.WAKE -> "화장실, 현관문처럼 침대 밖에 붙여요. 알람을 끌 때 찍어요."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (type == TagType.BED && hasBedTag) {
            Text("이미 침대 태그가 있어요. 새로 등록하면 기존 침대 태그는 더 이상 인정되지 않아요.", color = MaterialTheme.colorScheme.error)
        }

        OutlinedTextField(
            value = alias,
            onValueChange = { alias = it.take(20) },
            label = { Text("별칭 (예: 화장실 변기)") },
            singleLine = true,
            enabled = !waiting,
            modifier = Modifier.fillMaxWidth(),
        )

        if (waiting) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("태그를 폰 뒷면에 대 주세요", style = MaterialTheme.typography.titleMedium)
                    Text("'${alias.trim()}' ${type.label()}로 써요. 완료될 때까지 떼지 마세요.")
                    TextButton(onClick = { waiting = false }) { Text("취소") }
                }
            }
        } else {
            Button(
                onClick = {
                    notice = null
                    waiting = true
                },
                enabled = nfcReady && alias.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("태그 쓰기") }
        }

        notice?.let {
            Text(it.text, color = if (it.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }

        OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("닫기") }
    }
}
