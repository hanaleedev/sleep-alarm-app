package com.scsa.sleepalarm.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

private val HOUR_ITEMS = (1..12).map { it.toString() }
private val MINUTE_ITEMS = (0..59).map { String.format(Locale.ROOT, "%02d", it) }
private val AM_PM_ITEMS = listOf("AM", "PM")

private const val DEFAULT_LABEL = "알람"
/** 휴대폰 기본 알람음의 이름을 읽지 못했을 때 보여 주는 이름 */
private const val DEFAULT_SOUND_TITLE = "기본"
private const val NO_TAG_TITLE = "선택 안 함"

/**
 * 알람 상세 (B, F3). [alarmId]가 0이면 새 알람.
 * 시각(휠), 반복 요일(일~토 복수 선택), 레이블, 알람음(번쩍 알람음 또는 시스템 알람음),
 * 해제할 기상 태그(없으면 끄기 버튼으로 끄는 기본 알람)를 고른다.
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
    var soundUri by remember { mutableStateOf(initial.soundUri) }

    val tags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val wakeTags = tags.filter { it.type == TagType.WAKE }
    var chosenTagIds by remember { mutableStateOf(initial.tagIds) }
    var showLabelDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showSoundDialog by remember { mutableStateOf(false) }
    // 지워진 태그는 빼고 등록된 기상 태그만 저장한다. 비어 있으면 끄기 버튼으로 끄는 기본 알람
    val tagIds = chosenTagIds.filter { id -> wakeTags.any { it.id == id } }.toSet()

    val soundName = remember(soundUri) { context.ringtoneTitle(soundUri) }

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
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onClose) { Text("취소") }
            Text(
                if (isNew) "알람 추가" else "알람 편집",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = ::save) { Text("저장") }
        }

        // 시각: 시 : 분  AM/PM
        WheelRow {
            WheelPicker(
                items = HOUR_ITEMS,
                initialIndex = initialHour12 - 1,
                onSelect = { hour12 = it + 1 },
                modifier = Modifier.weight(1f),
                cyclic = true,
            )
            Text(":", style = wheelTextStyle())
            WheelPicker(
                items = MINUTE_ITEMS,
                initialIndex = initial.minute,
                onSelect = { minute = it },
                modifier = Modifier.weight(1f),
                cyclic = true,
            )
            WheelPicker(
                items = AM_PM_ITEMS,
                initialIndex = if (initialPm) 1 else 0,
                onSelect = { isPm = it == 1 },
                modifier = Modifier.weight(1f),
            )
        }

        Text("반복", style = MaterialTheme.typography.titleMedium)
        DaySelector(selected = days, onToggle = { day -> days = if (day in days) days - day else days + day })

        // 레이블·알람음·해제할 태그는 같은 모양의 줄로 두고, 누르면 팝업에서 고른다
        Column {
            HorizontalDivider()
            SettingRow(title = "레이블", value = label.trim().ifEmpty { DEFAULT_LABEL }) { showLabelDialog = true }
            HorizontalDivider()
            SettingRow(title = "알람음", value = soundName) { showSoundDialog = true }
            HorizontalDivider()
            SettingRow(
                title = "해제할 태그",
                value = wakeTags.filter { it.id in tagIds }.joinToString { it.alias }.ifEmpty { NO_TAG_TITLE },
            ) { showTagDialog = true }
            HorizontalDivider()
        }

        if (showLabelDialog) {
            LabelDialog(
                current = label,
                onConfirm = { label = it; showLabelDialog = false },
                onDismiss = { showLabelDialog = false },
            )
        }

        if (showSoundDialog) {
            SoundPickerDialog(
                current = soundUri,
                onConfirm = { soundUri = it; showSoundDialog = false },
                onDismiss = { showSoundDialog = false },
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

/** 일~토 원형 버튼. 여러 개를 고를 수 있다. */
@Composable
private fun DaySelector(selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DAYS_SUNDAY_FIRST.forEach { day ->
            val isSelected = day in selected
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .clickable { onToggle(day) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    day.koreanShort(),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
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

/** 시스템 알람음 한 개: 이름과 알람에 저장할 URI */
private class SystemSound(val title: String, val uri: String)

/** 휴대폰 설정에서 고른 기본 알람음의 실제 URI. 없거나 읽지 못하면 null */
private fun Context.defaultAlarmUri(): Uri? =
    runCatching { RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM) }.getOrNull()

/** 휴대폰 기본 알람음의 이름(예: 실제 곡 이름). 읽지 못하면 "기본" */
private fun Context.defaultAlarmTitle(): String =
    defaultAlarmUri()?.let { uri -> runCatching { RingtoneManager.getRingtone(this, uri)?.getTitle(this) }.getOrNull() }
        ?: DEFAULT_SOUND_TITLE

/** 같은 소리 파일인지. URI 뒤의 ?title= 같은 값은 보지 않는다 */
private fun sameSound(a: Uri, b: Uri): Boolean =
    a.scheme == b.scheme && a.authority == b.authority && a.path == b.path

/**
 * 휴대폰에 들어 있는 시스템 알람음 목록. 읽지 못하면 빈 목록.
 * 기본 알람음과 같은 소리는 맨 위 기본 줄과 겹치므로 뺀다.
 */
private fun Context.systemAlarmSounds(): List<SystemSound> = runCatching {
    val defaultUri = defaultAlarmUri()
    val manager = RingtoneManager(this).apply { setType(RingtoneManager.TYPE_ALARM) }
    val cursor = manager.cursor
    buildList {
        while (cursor.moveToNext()) {
            val uri = manager.getRingtoneUri(cursor.position) ?: continue
            if (defaultUri != null && sameSound(uri, defaultUri)) continue
            add(SystemSound(cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX), uri.toString()))
        }
    }
}.getOrDefault(emptyList())

/**
 * 알람음 선택 팝업. "번쩍 알람음"과 "시스템 알람음"을 한 목록에 보여 준다.
 * 누르면 미리 듣기를 하고, 확인을 눌러야 반영된다.
 * 시스템 알람음 맨 위는 휴대폰 기본 알람음(곡 이름으로 표시)이고 null로 저장한다.
 */
@Composable
private fun SoundPickerDialog(
    current: String?,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var selection by remember { mutableStateOf(current) }
    val preview = remember { mutableStateOf<MediaPlayer?>(null) }
    val systemSounds by produceState(initialValue = emptyList<SystemSound>()) {
        value = withContext(Dispatchers.IO) { context.systemAlarmSounds() }
    }
    val defaultTitle by produceState(initialValue = DEFAULT_SOUND_TITLE) {
        value = withContext(Dispatchers.IO) { context.defaultAlarmTitle() }
    }

    fun stopPreview() {
        // release()만 불러도 재생이 멈춘다
        preview.value?.release()
        preview.value = null
    }

    // 알람과 같은 USAGE_ALARM으로 재생해 휴대폰 알람 음량으로 들리게 한다
    fun play(uri: String) {
        stopPreview()
        val player = MediaPlayer()
        runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setDataSource(context, uri.toUri())
            player.prepare()
            player.start()
        }.onSuccess { preview.value = player }
            .onFailure { player.release() }  // 못 열면 미리 듣기만 안 되고 선택은 그대로 된다
    }
    // 팝업을 닫으면 미리 듣기를 멈춘다
    DisposableEffect(Unit) { onDispose { stopPreview() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("알람음") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SectionTitle("번쩍 알람음")
                BBEON_SOUNDS.forEach { sound ->
                    val uri = sound.uri(context)
                    SoundRow(sound.title, selected = selection == uri) {
                        selection = uri
                        play(uri)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionTitle("시스템 알람음")
                SoundRow(defaultTitle, selected = selection == null) {
                    selection = null
                    // 휴대폰에 설정된 기본 알람음을 미리 듣는다. 알람에는 null(기본 알람음)로 저장한다
                    play(Settings.System.DEFAULT_ALARM_ALERT_URI.toString())
                }
                systemSounds.forEach { sound ->
                    SoundRow(sound.title, selected = selection == sound.uri) {
                        selection = sound.uri
                        play(sound.uri)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(selection) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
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

@Composable
private fun SoundRow(title: String, selected: Boolean, onClick: () -> Unit) {
    PickerRow(title, onClick = onClick) { RadioButton(selected = selected, onClick = null) }
}

/** 팝업 목록의 한 줄: 왼쪽 선택 표시(없을 수 있음)와 이름 */
@Composable
private fun PickerRow(
    title: String,
    onClick: () -> Unit,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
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

/** 알람음 이름. 번쩍 알람음이면 곡 제목, null이면 휴대폰 기본 알람음 이름, 읽을 수 없으면 "기본" */
private fun Context.ringtoneTitle(uri: String?): String {
    if (uri == null) return defaultAlarmTitle()
    bbeonSoundOf(uri)?.let { return it.title }
    return runCatching { RingtoneManager.getRingtone(this, Uri.parse(uri))?.getTitle(this) }
        .getOrNull() ?: DEFAULT_SOUND_TITLE
}
