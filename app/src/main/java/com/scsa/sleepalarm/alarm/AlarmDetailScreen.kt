package com.scsa.sleepalarm.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.ui.theme.BbeonColors
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import com.scsa.sleepalarm.ui.theme.bbeonCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

private val HOUR_ITEMS = (1..12).map { it.toString() }
private val MINUTE_ITEMS = (0..59).map { String.format(Locale.ROOT, "%02d", it) }

private const val DEFAULT_LABEL = "알람"
private const val NO_TAG_TITLE = "선택 안 함"

/**
 * 알람 상세 (B, F3). [alarmId]가 0이면 새 알람.
 * 시각(휠), 반복 요일(일~토 복수 선택), 레이블, 해제할 기상 태그(없으면 끄기 버튼으로 끄는 기본 알람),
 * 알람음(번쩍 사운드) 순서로 고른다.
 * 기상 태그가 하나도 없을 때 태그 팝업에서 등록을 고르면 [onRegisterTag]로 설정의 태그 등록 화면을 연다.
 */
@Composable
fun AlarmDetailScreen(
    alarmId: Long,
    onClose: () -> Unit,
    onRegisterTag: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    val app = LocalContext.current.applicationContext as SleepAlarmApp
    // 휠의 처음 위치를 정해야 하므로 알람을 다 읽은 뒤에 편집 화면을 그린다
    val loaded by produceState<Alarm?>(initialValue = null, alarmId) {
        value = if (alarmId == 0L) newAlarm() else app.alarmRepository.get(alarmId) ?: newAlarm()
    }
    val alarm = loaded ?: return
    AlarmEditor(
        initial = alarm,
        isNew = alarm.id == 0L,
        onClose = onClose,
        onRegisterTag = onRegisterTag,
        modifier = modifier,
    )
}

/** 새 알람의 기본값: 현재 시각, 반복 없음, 기본 알람음 */
private fun newAlarm(): Alarm {
    val now = LocalTime.now()
    return Alarm(
        id = 0L, hour = now.hour, minute = now.minute, days = emptySet(), label = "",
        enabled = true, soundUri = null, tagIds = emptySet(),
    )
}

@Composable
private fun AlarmEditor(
    initial: Alarm,
    isNew: Boolean,
    onClose: () -> Unit,
    onRegisterTag: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext as SleepAlarmApp
    val scope = rememberCoroutineScope()

    val (initialHour12, initialPm) = to12Hour(initial.hour)
    var hour12 by remember { mutableIntStateOf(initialHour12) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var isPm by remember { mutableStateOf(initialPm) }
    var days by remember { mutableStateOf(initial.days) }
    var label by remember { mutableStateOf(initial.label) }
    // 새 알람은 첫 번째 번쩍 사운드로 시작한다. 예전에 기본·시스템 알람음으로 저장한 알람은 곡을 고르기 전까지 그대로 울린다
    var soundUri by remember {
        mutableStateOf(if (isNew) BBEON_SOUNDS.first().uri(context) else initial.soundUri)
    }

    val tags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val wakeTags = tags.filter { it.type == TagType.WAKE }
    var chosenTagIds by remember { mutableStateOf(initial.tagIds) }
    var showLabelDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    // 지워진 태그는 빼고 등록된 기상 태그만 저장한다. 비어 있으면 끄기 버튼으로 끄는 기본 알람
    val tagIds = chosenTagIds.filter { id -> wakeTags.any { it.id == id } }.toSet()

    val colors = BbeonTheme.colors
    val preview = rememberSoundPreview()

    fun save() {
        scope.launch {
            app.alarmRepository.save(
                initial.copy(
                    hour = to24Hour(hour12, isPm),
                    minute = minute,
                    days = days,
                    label = label.trim().ifEmpty { DEFAULT_LABEL },
                    enabled = true,
                    soundUri = soundUri,
                    tagIds = tagIds,
                )
            )
            app.alarmScheduler.rescheduleAll()
            onClose()
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 취소 · 제목 · 저장(포인트 색 버튼)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(
                "취소",
                fontWeight = FontWeight.SemiBold,
                color = BbeonTheme.colors.overlay.copy(alpha = 0.5f),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            Text(
                if (isNew) "새 알람" else "알람 편집",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Text(
                "저장",
                fontWeight = FontWeight.ExtraBold,
                color = colors.onPrimary,
                modifier = Modifier
                    .shadow(10.dp, RoundedCornerShape(50), ambientColor = colors.glowPrimary, spotColor = colors.glowPrimary)
                    .clip(RoundedCornerShape(50))
                    .background(colors.primary)
                    .clickable(onClick = ::save)
                    .padding(horizontal = 18.dp, vertical = 7.dp),
            )
        }

        // 시각: 시 : 분 휠과 AM/PM 알약 버튼을 한 카드에
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .bbeonCard(colors)
                .padding(horizontal = 12.dp),
        ) {
            WheelRow(modifier = Modifier.weight(1f)) {
                WheelPicker(
                    items = HOUR_ITEMS,
                    initialIndex = initialHour12 - 1,
                    onSelect = { hour12 = it + 1 },
                    modifier = Modifier.weight(1f),
                    cyclic = true,
                )
                Text(":", style = wheelTextStyle(), color = colors.primary)
                WheelPicker(
                    items = MINUTE_ITEMS,
                    initialIndex = initial.minute,
                    onSelect = { minute = it },
                    modifier = Modifier.weight(1f),
                    cyclic = true,
                )
            }
            AmPmPills(isPm = isPm, onChange = { isPm = it }, colors = colors)
        }

        SectionLabel("반복")
        DaySelector(selected = days, onToggle = { day -> days = if (day in days) days - day else days + day })

        // 레이블·해제할 태그는 같은 모양의 줄로 두고, 누르면 팝업에서 고른다
        Column(
            Modifier
                .fillMaxWidth()
                .bbeonCard(colors)
                .padding(horizontal = 16.dp)
        ) {
            SettingRow(title = "레이블", value = label.trim().ifEmpty { DEFAULT_LABEL }) { showLabelDialog = true }
            HorizontalDivider(color = BbeonTheme.colors.overlay.copy(alpha = 0.05f))
            SettingRow(
                title = "해제할 태그",
                value = wakeTags.filter { it.id in tagIds }.joinToString { it.alias }.ifEmpty { NO_TAG_TITLE },
            ) { showTagDialog = true }
        }

        // 알람음은 번쩍 사운드에서만 고른다. 누르면 선택하고 미리 듣기, 다시 누르면 멈춤
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_music),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(16.dp),
            )
            SectionLabel("번쩍 사운드", Modifier.padding(start = 6.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BBEON_SOUNDS.forEach { sound ->
                val uri = sound.uri(context)
                SoundCard(
                    sound = sound,
                    selected = soundUri == uri,
                    playing = preview.playing == uri,
                    colors = colors,
                ) {
                    soundUri = uri
                    if (preview.playing == uri) preview.stop() else preview.play(uri)
                }
            }
        }

        if (showLabelDialog) {
            LabelDialog(
                current = label,
                onConfirm = { label = it; showLabelDialog = false },
                onDismiss = { showLabelDialog = false },
            )
        }

        if (showTagDialog) {
            TagPickerDialog(
                tags = wakeTags,
                initialSelection = tagIds,
                onConfirm = { chosenTagIds = it; showTagDialog = false },
                onRegisterTag = {
                    showTagDialog = false
                    onRegisterTag()
                },
                onDismiss = { showTagDialog = false },
            )
        }

        if (!isNew) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        app.alarmRepository.delete(initial.id)
                        app.alarmScheduler.rescheduleAll()
                        onClose()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("알람 삭제", color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** 일~토 둥근 사각 버튼. 여러 개를 고를 수 있고, 고른 요일은 포인트 색으로 칠한다. */
@Composable
private fun DaySelector(selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    val colors = BbeonTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DAYS_SUNDAY_FIRST.forEach { day ->
            val isSelected = day in selected
            val shape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .then(
                        if (isSelected) {
                            Modifier.shadow(8.dp, shape, ambientColor = colors.glowPrimary, spotColor = colors.glowPrimary)
                        } else {
                            Modifier
                        }
                    )
                    .clip(shape)
                    .background(if (isSelected) colors.primary else BbeonTheme.colors.overlay.copy(alpha = 0.05f))
                    .clickable { onToggle(day) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    day.koreanShort(),
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isSelected) colors.onPrimary else BbeonTheme.colors.overlay.copy(alpha = 0.4f),
                )
            }
        }
    }
}

/** AM/PM 알약 버튼 두 개를 세로로. 고른 쪽을 포인트 색으로 칠한다 */
@Composable
private fun AmPmPills(isPm: Boolean, onChange: (Boolean) -> Unit, colors: BbeonColors) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 4.dp, end = 4.dp)) {
        listOf(false to "AM", true to "PM").forEach { (pm, text) ->
            val selected = pm == isPm
            Text(
                text,
                fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                fontSize = 13.sp,
                color = if (selected) colors.onPrimary else BbeonTheme.colors.overlay.copy(alpha = 0.35f),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) colors.primary else BbeonTheme.colors.overlay.copy(alpha = 0.05f))
                    .clickable { onChange(pm) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** 작은 구역 제목(반복, 번쩍 사운드) */
@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = BbeonTheme.colors.overlay.copy(alpha = 0.8f),
        modifier = modifier,
    )
}

/**
 * 번쩍 사운드 카드: 곡 제목, 파형 막대(장식), 오른쪽 동그라미(선택되면 체크, 아니면 재생).
 * 미리 듣기 중이면 파형 막대가 움직인다.
 */
@Composable
private fun SoundCard(
    sound: BbeonSound,
    selected: Boolean,
    playing: Boolean,
    colors: BbeonColors,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .bbeonCard(colors, highlighted = selected, shape = RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                sound.title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Waveform(
                seed = sound.resName,
                color = if (selected) colors.primary else BbeonTheme.colors.overlay.copy(alpha = 0.22f),
                animate = playing,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (selected) colors.primary else BbeonTheme.colors.overlay.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (selected) R.drawable.ic_check else R.drawable.ic_play),
                contentDescription = if (selected) "선택됨" else "미리 듣기",
                tint = if (selected) colors.onPrimary else BbeonTheme.colors.text,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** 곡마다 다른(항상 같은) 높이의 장식용 파형 막대 12개. [animate]면 높이가 출렁인다 */
@Composable
private fun Waveform(seed: String, color: Color, animate: Boolean, modifier: Modifier = Modifier) {
    val heights = remember(seed) {
        val random = java.util.Random(seed.hashCode().toLong())
        List(12) { 0.35f + random.nextFloat() * 0.65f }
    }
    val phase = if (animate) {
        rememberInfiniteTransition(label = "wave").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
            label = "phase",
        ).value
    } else {
        0f
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(16.dp),
    ) {
        heights.forEachIndexed { i, h ->
            // 재생 중이면 막대마다 엇갈리게 줄었다 늘었다 한다
            val f = if (i % 2 == 0) phase else 1f - phase
            val height = if (animate) h * (0.55f + 0.45f * f) else h
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight(height)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}

/** 미리 듣기 플레이어. 한 번에 한 곡만 재생하고, 알람과 같은 USAGE_ALARM으로 휴대폰 알람 음량에 맞춘다 */
private class SoundPreview(private val context: Context) {
    /** 지금 미리 듣기 중인 URI. 없으면 null */
    var playing by mutableStateOf<String?>(null)
        private set
    private var player: MediaPlayer? = null

    fun stop() {
        // release()만 불러도 재생이 멈춘다
        player?.release()
        player = null
        playing = null
    }

    fun play(uri: String) {
        stop()
        val next = MediaPlayer()
        runCatching {
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            next.setDataSource(context, uri.toUri())
            next.prepare()
            next.start()
        }.onSuccess {
            player = next
            playing = uri
            next.setOnCompletionListener { if (player === next) stop() }
        }.onFailure { next.release() }  // 못 열면 미리 듣기만 안 되고 선택은 그대로 된다
    }
}

/** 화면(또는 팝업)을 떠나면 미리 듣기를 멈추는 플레이어 */
@Composable
private fun rememberSoundPreview(): SoundPreview {
    val context = LocalContext.current
    val preview = remember { SoundPreview(context) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }
    return preview
}

/** 레이블 입력 팝업. 비워 두면 "알람"으로 저장한다. */
@Composable
private fun LabelDialog(current: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("레이블") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(DEFAULT_LABEL) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/**
 * 해제할 태그 팝업. 맨 위 "태그 선택 안 함"(기본 알람), 그 아래 "내 태그"에서 여러 개를 고른다.
 * 기상 태그가 없으면 "태그 등록하기"를 보여 주고, 누르면 [onRegisterTag]로 설정의 태그 등록 화면을 연다.
 */
@Composable
private fun TagPickerDialog(
    tags: List<NfcTag>,
    initialSelection: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onRegisterTag: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selection by remember { mutableStateOf(initialSelection) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("해제할 태그") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PickerRow(NO_TAG_TITLE, onClick = { selection = emptySet() }) {
                    RadioButton(selected = selection.isEmpty(), onClick = null)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionTitle("내 태그")
                if (tags.isEmpty()) {
                    PickerRow("+ 태그 등록하기", onClick = onRegisterTag, color = MaterialTheme.colorScheme.primary)
                }
                tags.forEach { tag ->
                    val checked = tag.id in selection
                    PickerRow(tag.alias, onClick = { selection = if (checked) selection - tag.id else selection + tag.id }) {
                        Checkbox(checked = checked, onCheckedChange = null)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(selection) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
private fun SettingRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.width(16.dp))
        // 값은 오른쪽 끝에 붙이고, 길면 말줄임한다
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text("  >", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

/** 팝업 목록의 한 줄: 왼쪽 선택 표시(없을 수 있음)와 이름 */
@Composable
private fun PickerRow(
    title: String,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.onSurface,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            modifier = Modifier.padding(start = if (leading != null) 8.dp else 0.dp),
        )
    }
}
