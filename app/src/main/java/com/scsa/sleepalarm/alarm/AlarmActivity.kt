package com.scsa.sleepalarm.alarm

import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.nfc.TagKind
import com.scsa.sleepalarm.nfc.tagKind
import com.scsa.sleepalarm.ui.theme.SleepAlarmTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 알람이 울릴 때 잠금 화면 위에 뜨는 화면. NFC #2(wake)를 읽어야 알람이 꺼진다.
 * 소리는 AlarmService가 내므로 이 화면을 닫아도 소리는 계속 난다.
 */
class AlarmActivity : ComponentActivity() {

    private val app get() = application as SleepAlarmApp
    private val nfcAdapter: NfcAdapter? by lazy { NfcAdapter.getDefaultAdapter(this) }

    private var nfcStatus by mutableStateOf(NfcStatus.ON)
    private var locked by mutableStateOf(false)
    private var tagMessage by mutableStateOf<String?>(null)

    /**
     * 디버그 빌드에서만 보이는 테스트용 끄기. v2에는 비상 해제가 없다.
     * TODO(M3 전): 시연 전에 제거한다
     */
    private val showTestDismiss: Boolean
        get() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()

        // 뒤로 가기로 알람 화면을 닫지 못하게 한다
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        // 알람이 해제되면(RINGING이 아니면) 화면을 닫는다
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.stateStore.state.collect { if (it != SleepState.RINGING) finish() }
            }
        }

        setContent {
            SleepAlarmTheme {
                AlarmScreen(
                    nfcStatus = nfcStatus,
                    locked = locked,
                    tagMessage = tagMessage,
                    onUnlock = ::requestUnlock,
                    onOpenNfcSettings = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                    onTestDismiss = if (showTestDismiss) ({ AlarmDismisser.dismiss(this) }) else null,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val adapter = nfcAdapter
        nfcStatus = when {
            adapter == null -> NfcStatus.UNSUPPORTED
            !adapter.isEnabled -> NfcStatus.OFF
            else -> NfcStatus.ON
        }
        // 화면이 앞에 있는 동안에만 태그를 읽는다. 콜백은 메인 스레드가 아니다.
        adapter?.enableReaderMode(this, ::onTagDiscovered, READER_FLAGS, null)
    }

    override fun onPause() {
        nfcAdapter?.disableReaderMode(this)
        super.onPause()
    }

    private fun onTagDiscovered(tag: Tag) {
        val kind = tag.tagKind()
        Log.d(AppConfig.LOG_TAG, "알람 화면 태그: $kind")
        runOnUiThread { handleTag(kind) }
    }

    private fun handleTag(kind: TagKind) {
        if (app.stateStore.state.value != SleepState.RINGING) return
        when (kind) {
            TagKind.WAKE -> AlarmDismisser.dismiss(this)
            TagKind.BED -> tagMessage = "침대 태그예요. 화장실(현관) 태그를 찍어야 알람이 꺼져요."
            TagKind.UNKNOWN -> tagMessage = "알 수 없는 태그예요. 화장실(현관) 태그를 찍어 주세요."
        }
    }

    /** 잠금 상태에서는 NFC가 읽히지 않을 수 있어 잠금 해제를 유도한다. 그동안 소리는 계속 난다. */
    private fun requestUnlock() {
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    locked = false
                }
            },
        )
    }

    private companion object {
        const val READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V
    }
}

private enum class NfcStatus { ON, OFF, UNSUPPORTED }

private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)

@Composable
private fun AlarmScreen(
    nfcStatus: NfcStatus,
    locked: Boolean,
    tagMessage: String?,
    onUnlock: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    onTestDismiss: (() -> Unit)? = null,
) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(1_000)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(now.format(clockFormat), style = MaterialTheme.typography.displayLarge)
            Text("일어날 시간이에요!", style = MaterialTheme.typography.headlineMedium)
            Text(
                "잠금을 풀고 화장실(현관) 태그를 찍어 주세요",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )

            if (tagMessage != null) {
                Text(tagMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }

            when (nfcStatus) {
                NfcStatus.OFF -> {
                    Text("NFC가 꺼져 있어요. NFC를 켜야 태그를 읽을 수 있어요.", color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    OutlinedButton(onClick = onOpenNfcSettings, modifier = Modifier.fillMaxWidth()) { Text("NFC 설정") }
                }
                NfcStatus.UNSUPPORTED ->
                    Text("이 기기는 NFC를 지원하지 않아요.", color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                NfcStatus.ON -> Unit
            }

            if (locked) {
                Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth()) { Text("잠금 해제하기") }
            }

            if (onTestDismiss != null) {
                OutlinedButton(onClick = onTestDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("테스트용 끄기 (디버그 빌드만)")
                }
            }
        }
    }
}

@Preview
@Composable
private fun AlarmScreenPreview() {
    SleepAlarmTheme {
        AlarmScreen(
            nfcStatus = NfcStatus.OFF,
            locked = true,
            tagMessage = "침대 태그예요. 화장실(현관) 태그를 찍어야 알람이 꺼져요.",
            onUnlock = {},
            onOpenNfcSettings = {},
        )
    }
}
