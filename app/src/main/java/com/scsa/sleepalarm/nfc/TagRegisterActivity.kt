package com.scsa.sleepalarm.nfc

import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.ui.theme.SleepAlarmTheme

/**
 * 앱에서 NFC 태그를 bed/wake로 등록(쓰기)하는 화면.
 * 이 화면이 떠 있는 동안에는 ReaderMode가 태그를 잡으므로 NFC #1 인텐트로 취침 모드가 시작되지 않는다.
 */
class TagRegisterActivity : ComponentActivity() {

    private val nfcAdapter: NfcAdapter? by lazy { NfcAdapter.getDefaultAdapter(this) }

    private var nfcReady by mutableStateOf(true)
    private var nfcSupported by mutableStateOf(true)
    /** 다음에 대는 태그에 쓸 종류. null이면 읽기만 한다 */
    private var target by mutableStateOf<TagKind?>(null)
    private var result by mutableStateOf<ResultMessage?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SleepAlarmTheme {
                TagRegisterScreen(
                    nfcSupported = nfcSupported,
                    nfcReady = nfcReady,
                    target = target,
                    result = result,
                    onSelect = {
                        target = it
                        result = null
                    },
                    onCancel = { target = null },
                    onOpenNfcSettings = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                    onClose = ::finish,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val adapter = nfcAdapter
        nfcSupported = adapter != null
        nfcReady = adapter?.isEnabled == true
        adapter?.enableReaderMode(this, ::onTagDiscovered, READER_FLAGS, null)
    }

    override fun onPause() {
        nfcAdapter?.disableReaderMode(this)
        super.onPause()
    }

    /** ReaderMode 콜백. 메인 스레드가 아니므로 여기서 태그 통신을 하고 결과만 UI 스레드로 넘긴다 */
    private fun onTagDiscovered(tag: Tag) {
        val kind = target
        val message = if (kind == null) {
            ResultMessage("이 태그는 지금 '${tag.tagKind().label()}'예요. 쓰려면 위에서 종류를 먼저 골라 주세요.", ok = true)
        } else {
            when (val r = NfcTagWriter.write(tag, kind)) {
                WriteResult.Success -> ResultMessage("'${kind.label()}'로 등록했어요.", ok = true)
                is WriteResult.Failure -> ResultMessage(r.reason, ok = false)
            }
        }
        Log.d(AppConfig.LOG_TAG, "태그 등록 화면: target=$kind, ${message.text}")
        runOnUiThread {
            result = message
            if (kind != null && message.ok) target = null
        }
    }

    private companion object {
        const val READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V
    }
}

private data class ResultMessage(val text: String, val ok: Boolean)

private fun TagKind.label(): String = when (this) {
    TagKind.BED -> "침대 태그(NFC #1)"
    TagKind.WAKE -> "기상 태그(NFC #2)"
    TagKind.UNKNOWN -> "등록되지 않은 태그"
}

@Composable
private fun TagRegisterScreen(
    nfcSupported: Boolean,
    nfcReady: Boolean,
    target: TagKind?,
    result: ResultMessage?,
    onSelect: (TagKind) -> Unit,
    onCancel: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("NFC 태그 등록", style = MaterialTheme.typography.headlineMedium)
            Text("빈 NFC 스티커 태그를 침대 태그나 기상 태그로 만들어요. 이미 쓰인 내용은 지워져요.")

            when {
                !nfcSupported -> Text("이 기기는 NFC를 지원하지 않아요.", color = MaterialTheme.colorScheme.error)
                !nfcReady -> {
                    Text("NFC가 꺼져 있어요. NFC를 켜야 태그를 등록할 수 있어요.", color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onOpenNfcSettings, modifier = Modifier.fillMaxWidth()) { Text("NFC 설정") }
                }
            }

            Button(onClick = { onSelect(TagKind.BED) }, enabled = nfcReady, modifier = Modifier.fillMaxWidth()) {
                Text("침대 태그(NFC #1)로 쓰기")
            }
            Button(onClick = { onSelect(TagKind.WAKE) }, enabled = nfcReady, modifier = Modifier.fillMaxWidth()) {
                Text("기상 태그(NFC #2)로 쓰기")
            }

            if (target != null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("'${target.label()}'로 쓸 준비가 됐어요.", style = MaterialTheme.typography.titleMedium)
                        Text("태그를 폰 뒷면에 대고 완료될 때까지 떼지 마세요.")
                        TextButton(onClick = onCancel) { Text("취소") }
                    }
                }
            }

            if (result != null) {
                Text(
                    result.text,
                    color = if (result.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }

            OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("닫기") }
        }
    }
}

@Preview
@Composable
private fun TagRegisterScreenPreview() {
    SleepAlarmTheme {
        TagRegisterScreen(
            nfcSupported = true,
            nfcReady = true,
            target = TagKind.WAKE,
            result = ResultMessage("'침대 태그(NFC #1)'로 등록했어요.", ok = true),
            onSelect = {},
            onCancel = {},
            onOpenNfcSettings = {},
            onClose = {},
        )
    }
}
