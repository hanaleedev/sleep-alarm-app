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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.nfc.TagPayload
import com.scsa.sleepalarm.nfc.tagPayload
import com.scsa.sleepalarm.ui.theme.SleepAlarmTheme
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 알람이 울릴 때 잠금 화면 위에 뜨는 화면. 울린 알람에 지정된 기상 태그를 찍어야 꺼진다.
 * 소리는 AlarmService가 내므로 이 화면을 닫아도 소리는 계속 난다.
 */
class AlarmActivity : ComponentActivity() {

    private val app get() = application as SleepAlarmApp
    private val nfcAdapter: NfcAdapter? by lazy { NfcAdapter.getDefaultAdapter(this) }

    private var nfcStatus by mutableStateOf(NfcStatus.ON)
    private var locked by mutableStateOf(false)
    private var tagMessage by mutableStateOf<String?>(null)
    private var ringInfo by mutableStateOf<RingInfo?>(null)

    /** 잠금 해제 창은 화면이 처음 뜬 때 한 번만 자동으로 띄운다 */
    private var unlockRequested = false

    /** 울린 알람의 레이블과 끌 수 있는 태그. 태그를 찍었을 때 다 읽혔을 때까지 기다린다 */
    private lateinit var ringInfoLoad: Deferred<RingInfo>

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

        ringInfoLoad = lifecycleScope.async { loadRingInfo().also { ringInfo = it } }

        setContent {
            SleepAlarmTheme {
                AlarmScreen(
                    labels = ringInfo?.labels.orEmpty(),
                    tagAliases = ringInfo?.allowedTags?.map { it.alias },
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

    override fun onStart() {
        super.onStart()
        AlarmService.cancelReminder(this)
    }

    override fun onStop() {
        super.onStop()
        // 홈 버튼 등으로 화면이 뒤로 가면 돌아오도록 알림을 다시 띄운다. 소리는 계속 난다
        if (!isChangingConfigurations && app.stateStore.state.value == SleepState.RINGING) {
            AlarmService.showReminder(this)
        }
    }

    override fun onResume() {
        super.onResume()
        locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        // 잠금 상태에서는 NFC가 안 읽힐 수 있어 처음 한 번은 잠금 해제 창을 바로 띄운다
        if (locked && !unlockRequested) {
            unlockRequested = true
            requestUnlock()
        }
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

    /** 울린 알람들의 레이블과 끌 수 있는 태그를 읽는다. 실패해도 등록된 기상 태그로는 끌 수 있게 한다 */
    private suspend fun loadRingInfo(): RingInfo {
        val tags = runCatching { app.tagRepository.tags().first() }
            .onFailure { Log.e(AppConfig.LOG_TAG, "태그 목록 읽기 실패", it) }
            .getOrDefault(emptyList())
        val alarms = app.alarmScheduler.ringingAlarmIds.mapNotNull { id ->
            runCatching { app.alarmRepository.get(id) }
                .onFailure { Log.e(AppConfig.LOG_TAG, "울린 알람 읽기 실패: $id", it) }
                .getOrNull()
        }
        val wakeIds = tags.filter { it.type == TagType.WAKE }.map { it.id }.toSet()
        val allowedIds = allowedTagIds(alarms.map { it.tagIds }, wakeIds)
        return RingInfo(
            labels = alarms.map { it.label }.filter { it.isNotBlank() }.distinct(),
            allowedTags = tags.filter { it.id in allowedIds },
            registeredIds = tags.map { it.id }.toSet(),
        )
    }

    private fun onTagDiscovered(tag: Tag) {
        val payload = tag.tagPayload()
        Log.d(AppConfig.LOG_TAG, "알람 화면 태그: $payload")
        runOnUiThread { handleTag(payload) }
    }

    private fun handleTag(payload: TagPayload?) {
        lifecycleScope.launch {
            val info = ringInfoLoad.await()
            if (app.stateStore.state.value != SleepState.RINGING) return@launch
            val names = info.allowedTags.joinToString { it.alias }
            when (checkTag(payload, info.allowedTags.map { it.id }.toSet(), info.registeredIds)) {
                TagCheck.DISMISS -> AlarmDismisser.dismiss(this@AlarmActivity)
                TagCheck.BED -> tagMessage = "침대 태그예요. $names 태그를 찍어야 알람이 꺼져요."
                TagCheck.NOT_ASSIGNED -> tagMessage = "이 알람은 $names 태그로만 꺼져요."
                TagCheck.UNKNOWN -> tagMessage = "등록되지 않은 태그예요. $names 태그를 찍어 주세요."
            }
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

private class RingInfo(
    val labels: List<String>,
    val allowedTags: List<NfcTag>,
    val registeredIds: Set<String>,
)

private enum class NfcStatus { ON, OFF, UNSUPPORTED }

private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)

@Composable
private fun AlarmScreen(
    labels: List<String>,
    tagAliases: List<String>?,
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
            Text(
                labels.joinToString().ifEmpty { "일어날 시간이에요!" },
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )

            // 찍어야 할 태그를 가장 크게 보여 준다
            when {
                tagAliases == null -> Unit  // 읽는 중
                tagAliases.isEmpty() -> Text(
                    "등록된 기상 태그가 없어요.",
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("다음 태그 중 하나를 찍어 주세요", style = MaterialTheme.typography.titleMedium)
                    Text(
                        tagAliases.joinToString(", "),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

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
            labels = listOf("출근"),
            tagAliases = listOf("화장실", "현관문"),
            nfcStatus = NfcStatus.OFF,
            locked = true,
            tagMessage = "이 알람은 화장실, 현관문 태그로만 꺼져요.",
            onUnlock = {},
            onOpenNfcSettings = {},
        )
    }
}
