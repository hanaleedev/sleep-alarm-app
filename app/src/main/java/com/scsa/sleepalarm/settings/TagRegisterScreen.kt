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
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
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
import com.scsa.sleepalarm.ui.SubScreenHeader
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.Instant

private const val READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or
    NfcAdapter.FLAG_READER_NFC_B or
    NfcAdapter.FLAG_READER_NFC_F or
    NfcAdapter.FLAG_READER_NFC_V

/** 태그 이름 최대 폭: 한글 10자. 영문·숫자는 폭이 절반이라 2자를 한글 1자로 셈다(최대 20자) */
private const val NAME_MAX_WIDTH = 20

/** 태그 이름을 최대 폭까지 자른다. 알람 화면의 태그 칸에 한 줄로 들어가는 길이다 */
fun limitTagName(text: String): String {
    var width = 0
    val result = StringBuilder()
    for (c in text) {
        val w = if (c.code < 0x80) 1 else 2
        if (width + w > NAME_MAX_WIDTH) break
        width += w
        result.append(c)
    }
    return result.toString()
}

private data class Notice(val text: String, val ok: Boolean)

fun TagType.label(): String = when (this) {
    TagType.BED -> "취침 태그"
    TagType.WAKE -> "기상 태그"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * [type] 태그 등록: 그림대로 태그를 폰 뒷면에 대면 "종류:UUID"를 쓰고 레이블 팝업을 띄운다.
 * 태그가 떨어지면 쓸 수 없으므로 쓰기를 먼저 끝내고, DB 등록은 팝업에서 확인을 누를 때 한다.
 * 취소하면 등록하지 않고 다시 태그를 기다린다. 태그에 쓴 내용은 DB에 없으므로 인정되지 않는다.
 * 이 화면이 보이는 동안 ReaderMode를 켜 두므로 태그 인텐트(수면 시작 등)는 발생하지 않는다.
 */
@Composable
fun TagRegisterScreen(
    tags: TagRepository,
    type: TagType,
    defaultLabel: String,
    hasBedTag: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDone)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val adapter = remember { NfcAdapter.getDefaultAdapter(context) }

    var nfcReady by remember { mutableStateOf(adapter?.isEnabled == true) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    // 방금 써서 레이블을 기다리는 태그(아직 DB에 없음). 있으면 레이블 팝업을 띄우고 다른 태그는 받지 않는다
    var pending by remember { mutableStateOf<NfcTag?>(null) }
    val isWaiting by rememberUpdatedState(pending == null)
    // 화면에 들어올 때의 값으로 고정한다. 등록 중에 취침 태그가 생겨도 "이미 있어요" 경고를 띄우지 않는다
    val hadBedTag = remember { hasBedTag }

    // ReaderMode 콜백은 메인 스레드가 아니다. 태그 통신과 DB 작업은 여기서 끝내고 결과만 메인으로 넘긴다
    val onTag = NfcAdapter.ReaderCallback { tag ->
        if (!isWaiting) return@ReaderCallback
        val existing = tag.tagPayload()?.let { runBlocking { tags.find(it.id) } }
        if (existing != null) {
            scope.launch {
                notice = Notice(
                    "이미 '${existing.alias}'(${existing.type.label()})로 등록된 태그예요.\n다시 쓰려면 목록에서 먼저 삭제해 주세요.",
                    ok = false,
                )
            }
            return@ReaderCallback
        }

        val payload = TagPayload(type, newTagId())
        // 레이블은 팝업에서 정한다. 팝업을 비워 두면 [defaultLabel]이 레이블이 된다
        val newTag = NfcTag(payload.id, payload.type, defaultLabel, Instant.now())
        val result = NfcTagWriter.write(tag, payload)
        Log.d(AppConfig.LOG_TAG, "태그 쓰기: type=${payload.type}, result=$result")

        scope.launch {
            when (result) {
                WriteResult.Success -> {
                    notice = null
                    pending = newTag
                }
                is WriteResult.Failure -> notice = Notice(result.reason, ok = false)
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SubScreenHeader("${type.label()} 추가", onDone)

        when {
            adapter == null -> Text("이 기기는 NFC를 지원하지 않아요.", color = MaterialTheme.colorScheme.error)
            !nfcReady -> {
                Text("NFC가 꺼져 있어요.\nNFC를 켜야 태그를 등록할 수 있어요.", color = MaterialTheme.colorScheme.error)
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("NFC 설정") }
            }
        }

        Text(
            when (type) {
                TagType.BED -> "침대 근처에 붙여 두고 잠들기 전에 찍어요.\n취침 태그는 1개만 둘 수 있어요."
                TagType.WAKE -> "화장실, 현관문처럼 침대 밖에 붙여요.\n알람을 끌 때 찍어요."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (type == TagType.BED && hadBedTag) {
            Text(
                "이미 취침 태그가 있어요.\n새로 등록하면 기존 취침 태그는 더 이상 인정되지 않아요.",
                color = MaterialTheme.colorScheme.error,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TagOnPhoneIllustration(Modifier.size(width = 160.dp, height = 220.dp))
            Text(
                "태그를 휴대폰 뒷면에 대 주세요",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "등록이 끝날 때까지 떼지 마세요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        notice?.let {
            Text(it.text, color = if (it.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
    }

    pending?.let { tag ->
        LabelDialog(
            onConfirm = { label ->
                scope.launch {
                    val finalTag = tag.copy(alias = label.ifEmpty { tag.alias })
                    val saved = runCatching { tags.register(finalTag) }
                        .onFailure { Log.e(AppConfig.LOG_TAG, "태그 DB 등록 실패", it) }
                        .isSuccess
                    if (saved) {
                        Toast.makeText(context, "'${finalTag.alias}' ${tag.type.label()}를 등록했어요.", Toast.LENGTH_SHORT).show()
                        onDone()
                    } else {
                        notice = Notice("태그에는 썼지만 저장하지 못했어요.\n다시 시도해 주세요.", ok = false)
                        pending = null
                    }
                }
            },
            onCancel = {
                notice = null
                pending = null
            },
        )
    }
}

/** 태그를 찍은 뒤 레이블을 정하는 팝업. 확인을 눌러야 등록되고, 취소하면 등록하지 않는다. 비우면 기본 레이블 */
@Composable
private fun LabelDialog(onConfirm: (String) -> Unit, onCancel: () -> Unit) {
    var label by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { },
        title = { Text("태그 이름 설정") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("붙인 위치를 적어 주세요. (최대 10자)")
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = limitTagName(it) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(label.trim()) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("취소") } },
    )
}

/** 휴대폰 뒷면에 NFC 태그를 대는 그림. 태그에서 신호가 퍼지는 모양을 반복한다. */
@Composable
private fun TagOnPhoneIllustration(modifier: Modifier = Modifier) {
    val phoneColor = MaterialTheme.colorScheme.onSurfaceVariant
    val tagColor = MaterialTheme.colorScheme.primaryContainer
    val waveColor = MaterialTheme.colorScheme.primary
    val pulse by rememberInfiniteTransition(label = "tagPulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1400), RepeatMode.Restart),
        label = "tagPulse",
    )

    Canvas(modifier) {
        val stroke = 4.dp.toPx()
        // 휴대폰 뒷면
        drawRoundRect(
            color = phoneColor,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(24.dp.toPx()),
            style = Stroke(width = stroke),
        )
        // 카메라
        val cam = 14.dp.toPx()
        drawRoundRect(
            color = phoneColor,
            topLeft = Offset(18.dp.toPx(), 18.dp.toPx()),
            size = Size(cam * 2.2f, cam * 2.2f),
            cornerRadius = CornerRadius(10.dp.toPx()),
            style = Stroke(width = stroke * 0.6f),
        )
        // 가운데 태그
        val tagSize = size.width * 0.45f
        val center = Offset(size.width / 2, size.height * 0.55f)
        drawRoundRect(
            color = tagColor,
            topLeft = Offset(center.x - tagSize / 2, center.y - tagSize / 2),
            size = Size(tagSize, tagSize),
            cornerRadius = CornerRadius(12.dp.toPx()),
        )
        // 태그에서 퍼지는 신호
        repeat(3) { i ->
            val progress = (pulse + i / 3f) % 1f
            drawCircle(
                color = waveColor.copy(alpha = (1f - progress) * 0.8f),
                radius = tagSize * (0.2f + progress * 0.5f),
                center = center,
                style = Stroke(width = stroke * 0.6f),
            )
        }
    }
}
