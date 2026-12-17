package com.scsa.sleepalarm.alarm

import android.app.KeyguardManager
import android.content.Intent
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.nfc.TagPayload
import com.scsa.sleepalarm.nfc.tagPayload
import com.scsa.sleepalarm.ui.theme.BbeonColors
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import com.scsa.sleepalarm.ui.theme.SleepAlarmTheme
import com.scsa.sleepalarm.ui.theme.bbeonCard
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
 * 찍은 태그는 [RingingTags]에 모으므로 이 화면 밖(태그 인텐트)에서 찍은 태그도 함께 센다.
 */
class AlarmActivity : ComponentActivity() {

    private val app get() = application as SleepAlarmApp
    private val nfcAdapter: NfcAdapter? by lazy { NfcAdapter.getDefaultAdapter(this) }

    private var nfcStatus by mutableStateOf(NfcStatus.ON)
    private var locked by mutableStateOf(false)
    private var tagMessage by mutableStateOf<String?>(null)
    private var ringInfo by mutableStateOf<RingInfo?>(null)

    /** 기본 알람이면 그 이유. AlarmService가 RINGING 전에 저장해 둔다. null이면 태그로만 끈다 */
    private var basicReason by mutableStateOf<String?>(null)

    /** 잠금 해제 창은 화면이 처음 뜬 때 한 번만 자동으로 띄운다 */
    private var unlockRequested = false

    /** 울린 알람의 레이블과 끌 수 있는 태그. 태그를 찍었을 때 다 읽혔을 때까지 기다린다 */
    private lateinit var ringInfoLoad: Deferred<RingInfo>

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
        ringInfoLoad = lifecycleScope.async { RingingTags.load(app).also { ringInfo = it } }

        setContent {
            SleepAlarmTheme {
                val tappedIds by RingingTags.tapped.collectAsState()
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

    private fun onTagDiscovered(tag: Tag) {
        val payload = tag.tagPayload()
        Log.d(AppConfig.LOG_TAG, "알람 화면 태그: $payload")
        runOnUiThread { handleTag(payload) }
    }

    private fun handleTag(payload: TagPayload?) {
        lifecycleScope.launch {
            tagMessage = RingingTags.onTag(this@AlarmActivity, payload, ringInfoLoad.await())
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

/** 화면에 보여 줄 태그와 찍었는지 여부 */
private data class TagProgress(val alias: String, val tapped: Boolean)

/** 시는 앞에 0을 붙이지 않고(7:05), 분은 두 자리로 보여 준다. 오전·오후는 옆에 작게 붙인다 */
private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm", Locale.US)
private val amPmFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("a", Locale.US)
private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)

/** 시각을 담는 원의 최대 크기. 화면이 좁으면 줄인다 */
private val CircleMaxSize = 280.dp

/** 태그 안내와 끄기 버튼이 들어가는 칸. 두 경우 모두 같은 크기·위치다 */
private val ActionPanelHeight = 168.dp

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
            .background(MaterialTheme.colorScheme.background),
    ) {
        val circleSize = minOf(CircleMaxSize, maxWidth - 48.dp)
        // 원과 아래 칸의 위치는 화면 크기로만 정한다. 안내 문구가 늘어도 아래쪽 칸 안에서만 늘어나므로 원은 움직이지 않는다
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DatePill(now.format(dateFormat), colors)
            Spacer(Modifier.weight(0.35f))

            ClockCircle(
                time = now.format(clockFormat),
                amPm = now.format(amPmFormat),
                label = labels.joinToString().ifEmpty { "일어날 시간이에요!" },
                size = circleSize,
                pulse = pulse,
                colors = colors,
            )

            // 원 아래쪽 끝과 화면 맨 아래 사이의 한가운데에 태그 칸(또는 끄기 버튼)을 둔다.
            // 위아래 빈칸의 비중이 같아서 안내 문구가 늘어도 가운데 칸은 움직이지 않는다
            Column(
                modifier = Modifier
                    .weight(2f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(ActionPanelHeight),
                contentAlignment = Alignment.Center,
            ) {
                if (basicReason != null) {
                    DismissButton(colors, onBasicDismiss)
                } else {
                    TagPanel(tags, needAll, colors)
                }
            }

            // 이유·오류 문구와 보조 버튼. 이 칸 안에서만 스크롤한다
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (basicReason != null) {
                    if (basicReason.isNotBlank()) {
                        Text(
                            basicReason,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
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
            }
            }
        }
    }
}

/** 동심원 가운데에 시각과 알람 레이블을 고정해 둔다 */
@Composable
private fun ClockCircle(
    time: String,
    amPm: String,
    label: String,
    size: Dp,
    pulse: Float,
    colors: BbeonColors,
) {
    Box(
        modifier = Modifier
            .size(size)
            .drawBehind { drawRingingBackground(colors, pulse) },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    time,
                    style = TextStyle(
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        shadow = Shadow(colors.primary.copy(alpha = 0.45f), blurRadius = 36f),
                    ),
                    color = colors.text,
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    amPm,
                    modifier = Modifier.padding(bottom = 12.dp),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.primary,
                )
            }
            Spacer(Modifier.height(10.dp))
            NowRingingPill(label, colors, Modifier.widthIn(max = size * 0.78f))
        }
    }
}

/** 원 둘레: 가운데 빛 번짐과 동심원. 가장 안쪽 원이 바깥으로 퍼지며 사라진다 */
private fun DrawScope.drawRingingBackground(colors: BbeonColors, pulse: Float) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val base = size.minDimension
    drawCircle(
        brush = Brush.radialGradient(
            0f to colors.primary.copy(alpha = 0.20f),
            0.45f to colors.secondary.copy(alpha = 0.10f),
            1f to Color.Transparent,
            center = center,
            radius = base * 0.95f,
        ),
        radius = base * 0.95f,
        center = center,
    )
    val inner = base * 0.46f
    drawCircle(colors.primary.copy(alpha = 0.28f), inner, center, style = Stroke(1.5.dp.toPx()))
    drawCircle(colors.overlay.copy(alpha = 0.06f), base * 0.58f, center, style = Stroke(1.dp.toPx()))
    drawCircle(
        colors.secondary.copy(alpha = 0.30f),
        base * 0.70f,
        center,
        style = Stroke(
            width = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 8.dp.toPx())),
        ),
    )
    drawCircle(
        colors.primary.copy(alpha = 0.5f * (1f - pulse)),
        inner + base * 0.30f * pulse,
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
private fun NowRingingPill(text: String, colors: BbeonColors, modifier: Modifier = Modifier) {
    val phase by rememberInfiniteTransition(label = "eq").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_000, easing = LinearEasing)),
        label = "phase",
    )
    Row(
        modifier = modifier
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
            color = colors.text,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 찍어야 할 태그 별칭을 크게 보여 준다. 박스 없이 배경 위에 바로 둔다:
 * 작은 태그 아이콘 → 안내 문구 → 빛이 번지는 큰 태그 이름. 칸 크기는 고정이고, 이름이 길거나 많으면 글자를 줄인다
 */
@Composable
private fun TagPanel(tags: List<TagProgress>?, needAll: Boolean, colors: BbeonColors) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (tags == null) return@Column  // 읽는 중
        if (tags.isEmpty()) {
            Text(
                "등록된 기상 태그가 없어요.",
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            return@Column
        }
        Icon(
            painterResource(R.drawable.ic_tag),
            contentDescription = null,
            tint = colors.primary.copy(alpha = 0.8f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                tags.size == 1 -> "태그를 찍어 주세요"
                needAll -> "다음 태그를 모두 찍어 주세요 (${tags.count { it.tapped }}/${tags.size})"
                else -> "다음 태그 중 하나를 찍어 주세요"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        val fontSize = tagFontSize(tags)
        // 찍은 태그는 ✓을 붙이고 흐리게 보여 준다
        tags.forEach { tag ->
            Text(
                if (tag.tapped) "✓ ${tag.alias}" else tag.alias,
                style = TextStyle(
                    fontSize = fontSize,
                    lineHeight = fontSize * 1.1f,
                    fontWeight = FontWeight.Black,
                    // 박스 대신 포인트 색 빛 번짐으로 눈에 띄게 한다(시각과 같은 방식)
                    shadow = if (tag.tapped) null else Shadow(colors.primary.copy(alpha = 0.45f), blurRadius = 28f),
                ),
                color = if (tag.tapped) colors.textMuted.copy(alpha = 0.5f) else colors.primary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 가장 긴 이름(한글은 2칸, 영문·숫자는 1칸으로 셈)과 태그 수에 맞춰 칸 안에 들어가는 글자 크기를 고른다 */
private fun tagFontSize(tags: List<TagProgress>): TextUnit {
    val longest = tags.maxOf { displayWidth(it.alias) }
    val byLength = when {
        longest <= 8 -> 48.sp
        longest <= 12 -> 40.sp
        longest <= 16 -> 32.sp
        else -> 26.sp
    }
    val limit = when (tags.size) {
        1 -> 48.sp
        2 -> 30.sp
        else -> 22.sp
    }
    return if (byLength.value < limit.value) byLength else limit
}

private fun displayWidth(text: String): Int = text.sumOf { if (it.code < 0x80) 1 else 2 }

/** 기본 알람의 끄기 버튼. 태그 칸과 같은 위치(가운데)에, 문구를 감쌀 만큼만의 크기로 둔다 */
@Composable
private fun DismissButton(colors: BbeonColors, onDismiss: () -> Unit) {
    Button(
        onClick = onDismiss,
        modifier = Modifier
            .shadow(14.dp, CircleShape, ambientColor = colors.primary, spotColor = colors.primary),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
        ),
    ) {
        Text("알람 끄기", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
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
            tagMessage = RingingTags.WRONG_TAG_MESSAGE,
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
