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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.nfc.TagPayload
import com.scsa.sleepalarm.nfc.tagPayload
import com.scsa.sleepalarm.ui.theme.BbeonColors
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import com.scsa.sleepalarm.ui.theme.SleepAlarmTheme
import com.scsa.sleepalarm.ui.theme.bbeonCard
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 알람이 울릴 때 잠금 화면 위에 뜨는 화면. 울린 알람에 지정된 기상 태그를 모두 찍어야 꺼진다.
 * 단, 비콘이 안 잡혀 기본 알람으로 울렸으면 끄기 버튼으로도 끈다.
 * 소리는 AlarmService가 내므로 이 화면을 닫아도 소리는 계속 난다.
 */
class AlarmActivity : ComponentActivity() {

    private val app get() = application as SleepAlarmApp
    private val nfcAdapter: NfcAdapter? by lazy { NfcAdapter.getDefaultAdapter(this) }

    private var nfcStatus by mutableStateOf(NfcStatus.ON)
    private var locked by mutableStateOf(false)
    private var tagMessage by mutableStateOf<String?>(null)
    private var ringInfo by mutableStateOf<RingInfo?>(null)

    /** 이번 알람에서 지금까지 찍은 지정 태그 ID */
    private var tappedIds by mutableStateOf(emptySet<String>())

    /** 기본 알람이면 그 이유. AlarmService가 RINGING 전에 저장해 둔다. null이면 태그로만 끈다 */
    private var basicReason by mutableStateOf<String?>(null)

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

        basicReason = runCatching { app.alarmScheduler.basicReason }.getOrNull()
        ringInfoLoad = lifecycleScope.async { loadRingInfo().also { ringInfo = it } }

        setContent {
            SleepAlarmTheme {
                AlarmScreen(
                    labels = ringInfo?.labels.orEmpty(),
                    tags = ringInfo?.allowedTags?.map { TagProgress(it.alias, it.id in tappedIds) },
                    needAll = ringInfo?.rule?.needAll ?: true,
                    nfcStatus = nfcStatus,
                    locked = locked,
                    tagMessage = tagMessage,
                    basicReason = basicReason,
                    onBasicDismiss = { AlarmDismisser.dismiss(this) },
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
        // 잠금 상태에서는 NFC가 안 읽힐 수 있어 처음 한 번은 잠금 해제 창을 바로 띄운다.
        // 기본 알람은 잠금 화면에서 버튼으로 끌 수 있어 띄우지 않는다
        if (locked && !unlockRequested && basicReason == null) {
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
        val rule = dismissRule(alarms.map { it.tagIds }, wakeIds)
        return RingInfo(
            labels = alarms.map { it.label }.filter { it.isNotBlank() }.distinct(),
            rule = rule,
            allowedTags = tags.filter { it.id in rule.tagIds },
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
            // 아직 안 찍은 태그 이름. 하나만 찍으면 되는 경우에는 전부 보여 준다
            val remaining = info.allowedTags
                .filter { !info.rule.needAll || it.id !in tappedIds }
                .joinToString { it.alias }
            val how = if (info.rule.needAll) "를 모두 찍어야" else " 중 하나를 찍어야"
            when (checkTag(payload, info.rule.tagIds, info.registeredIds)) {
                TagCheck.MATCH -> {
                    val id = payload?.id ?: return@launch
                    if (id in tappedIds) {
                        tagMessage = "이미 찍은 태그예요. 남은 태그: $remaining"
                        return@launch
                    }
                    tappedIds = tappedIds + id
                    tagMessage = null
                    if (isDismissed(tappedIds, info.rule)) AlarmDismisser.dismiss(this@AlarmActivity)
                }
                TagCheck.BED -> tagMessage = "침대 태그예요. $remaining 태그$how 알람이 꺼져요."
                TagCheck.NOT_ASSIGNED -> tagMessage = "이 알람에 지정된 태그가 아니에요. $remaining 태그$how 꺼져요."
                TagCheck.UNKNOWN -> tagMessage = "등록되지 않은 태그예요. $remaining 태그$how 꺼져요."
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
    val rule: DismissRule,
    val allowedTags: List<NfcTag>,
    val registeredIds: Set<String>,
)

private enum class NfcStatus { ON, OFF, UNSUPPORTED }

/** 화면에 보여 줄 태그와 찍었는지 여부 */
private data class TagProgress(val alias: String, val tapped: Boolean)

/** 시는 앞에 0을 붙이지 않고(7:05), 분은 두 자리로 보여 준다. 오전·오후는 옆에 작게 붙인다 */
private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm", Locale.US)
private val amPmFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("a", Locale.US)
private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)

private val PanelShape = RoundedCornerShape(26.dp)

@Composable
private fun AlarmScreen(
    labels: List<String>,
    tags: List<TagProgress>?,
    needAll: Boolean,
    nfcStatus: NfcStatus,
    locked: Boolean,
    tagMessage: String?,
    basicReason: String?,
    onBasicDismiss: () -> Unit,
    onUnlock: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    onTestDismiss: (() -> Unit)? = null,
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1_000)
        }
    }
    val colors = BbeonTheme.colors
    val pulse by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing)),
        label = "pulse",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind { drawRingingBackground(colors, pulse) },
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DatePill(now.format(dateFormat), colors)
            Spacer(Modifier.weight(1f))

            // 시각은 크게 보여 주되, 찍어야 할 태그 별칭보다는 작게 둔다
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    now.format(clockFormat),
                    style = TextStyle(
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        shadow = Shadow(colors.primary.copy(alpha = 0.45f), blurRadius = 36f),
                    ),
                    color = colors.text,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    now.format(amPmFormat),
                    modifier = Modifier.padding(bottom = 12.dp),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.primary,
                )
            }
            NowRingingPill(labels.joinToString().ifEmpty { "일어날 시간이에요!" }, colors)

            Spacer(Modifier.weight(1f))

            if (basicReason != null) {
                // 기본 알람: 이유와 큰 끄기 버튼만 보여 준다
                BasicDismissPanel(basicReason, colors, onBasicDismiss)
            } else {
                TagPanel(tags, needAll, colors)
                if (tagMessage != null) {
                    Text(
                        tagMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
                when (nfcStatus) {
                    NfcStatus.OFF -> {
                        Text(
                            "NFC가 꺼져 있어요. NFC를 켜야 태그를 읽을 수 있어요.",
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        OutlinedButton(
                            onClick = onOpenNfcSettings,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = CircleShape,
                        ) { Text("NFC 설정") }
                    }
                    NfcStatus.UNSUPPORTED -> Text(
                        "이 기기는 NFC를 지원하지 않아요.",
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    NfcStatus.ON -> Unit
                }
                if (locked) {
                    Button(
                        onClick = onUnlock,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.secondary,
                            contentColor = Color.White,
                        ),
                    ) { Text("잠금 해제하기", fontWeight = FontWeight.ExtraBold) }
                }
            }

            if (onTestDismiss != null) {
                OutlinedButton(
                    onClick = onTestDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                ) { Text("테스트용 끄기 (디버그 빌드만)") }
            }
        }
    }
}

/** 배경: 가운데 빛 번짐과 동심원. 가장 안쪽 원이 바깥으로 퍼지며 사라진다 */
private fun DrawScope.drawRingingBackground(colors: BbeonColors, pulse: Float) {
    val center = Offset(size.width / 2f, size.height * 0.36f)
    val base = size.minDimension
    drawCircle(
        brush = Brush.radialGradient(
            0f to colors.primary.copy(alpha = 0.20f),
            0.45f to colors.secondary.copy(alpha = 0.10f),
            1f to Color.Transparent,
            center = center,
            radius = base * 0.8f,
        ),
        radius = base * 0.8f,
        center = center,
    )
    val inner = base * 0.30f
    drawCircle(colors.primary.copy(alpha = 0.28f), inner, center, style = Stroke(1.5.dp.toPx()))
    drawCircle(colors.overlay.copy(alpha = 0.06f), base * 0.42f, center, style = Stroke(1.dp.toPx()))
    drawCircle(
        colors.secondary.copy(alpha = 0.30f),
        base * 0.54f,
        center,
        style = Stroke(
            width = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 8.dp.toPx())),
        ),
    )
    drawCircle(
        colors.primary.copy(alpha = 0.5f * (1f - pulse)),
        inner + base * 0.36f * pulse,
        center,
        style = Stroke(2.dp.toPx()),
    )
}

@Composable
private fun DatePill(date: String, colors: BbeonColors) {
    Row(
        modifier = Modifier
            .bbeonCard(colors, shape = CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_bolt),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(date, style = MaterialTheme.typography.labelLarge, color = colors.textMuted)
    }
}

/** 울리는 알람의 레이블과 움직이는 막대(소리가 나는 중임을 보여 준다) */
@Composable
private fun NowRingingPill(text: String, colors: BbeonColors) {
    val phase by rememberInfiniteTransition(label = "eq").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_000, easing = LinearEasing)),
        label = "phase",
    )
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.overlay.copy(alpha = 0.07f))
            .border(1.dp, colors.overlay.copy(alpha = 0.10f), CircleShape)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 22.dp, height = 16.dp)) {
            val barWidth = 3.dp.toPx()
            val gap = (size.width - barWidth * 4) / 3
            repeat(4) { i ->
                val level = 0.3f + 0.7f * abs(sin((phase + i * 0.27f) * PI.toFloat()))
                val barHeight = size.height * level
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(i * (barWidth + gap), size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

/** 찍어야 할 태그 별칭을 화면에서 가장 크게 보여 준다 */
@Composable
private fun TagPanel(tags: List<TagProgress>?, needAll: Boolean, colors: BbeonColors) {
    if (tags == null) return  // 읽는 중
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PanelShape)
            .background(colors.card)
            .border(1.5.dp, colors.secondary.copy(alpha = 0.55f), PanelShape)
            .padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "NFC 태그로 끄기",
            style = MaterialTheme.typography.labelLarge,
            color = colors.secondary,
        )
        if (tags.isEmpty()) {
            Text(
                "등록된 기상 태그가 없어요.",
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            return@Column
        }
        Text(
            when {
                tags.size == 1 -> "이 태그를 찍어 주세요"
                needAll -> "다음 태그를 모두 찍어 주세요 (${tags.count { it.tapped }}/${tags.size})"
                else -> "다음 태그 중 하나를 찍어 주세요"
            },
            style = MaterialTheme.typography.titleMedium,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        // 찍은 태그는 ✓을 붙이고 흐리게 보여 준다
        tags.forEach { tag ->
            Text(
                if (tag.tapped) "✓ ${tag.alias}" else tag.alias,
                fontSize = 60.sp,
                lineHeight = 66.sp,
                fontWeight = FontWeight.Black,
                color = if (tag.tapped) colors.textMuted.copy(alpha = 0.5f) else colors.primary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun BasicDismissPanel(reason: String, colors: BbeonColors, onDismiss: () -> Unit) {
    Text(
        reason,
        modifier = Modifier
            .fillMaxWidth()
            .bbeonCard(colors, shape = PanelShape)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textMuted,
        textAlign = TextAlign.Center,
    )
    Button(
        onClick = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .shadow(24.dp, CircleShape, ambientColor = colors.primary, spotColor = colors.primary),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
        ),
    ) {
        Text("알람 끄기", fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}

@Preview
@Composable
private fun AlarmScreenPreview() {
    SleepAlarmTheme {
        AlarmScreen(
            labels = listOf("출근"),
            tags = listOf(TagProgress("화장실", tapped = true), TagProgress("현관문", tapped = false)),
            needAll = true,
            nfcStatus = NfcStatus.OFF,
            locked = true,
            tagMessage = "이미 찍은 태그예요. 남은 태그: 현관문",
            basicReason = null,
            onBasicDismiss = {},
            onUnlock = {},
            onOpenNfcSettings = {},
        )
    }
}

@Preview
@Composable
private fun BasicAlarmScreenPreview() {
    SleepAlarmTheme {
        AlarmScreen(
            labels = emptyList(),
            tags = null,
            needAll = true,
            nfcStatus = NfcStatus.ON,
            locked = false,
            tagMessage = null,
            basicReason = "집 비콘이 잡히지 않아 기본 알람으로 울려요.",
            onBasicDismiss = {},
            onUnlock = {},
            onOpenNfcSettings = {},
        )
    }
}
