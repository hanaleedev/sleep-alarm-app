package com.scsa.sleepalarm.alarm

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

private val HOUR_ITEMS = (1..12).map { String.format(Locale.ROOT, "%02d", it) }
private val MINUTE_ITEMS = (0..59).map { String.format(Locale.ROOT, "%02d", it) }
private val AM_PM_ITEMS = listOf("AM", "PM")

/**
 * 알람 상세 (B, F3). [alarmId]가 0이면 새 알람.
 * 시각(휠), 반복 요일(월~일 복수 선택), 레이블, 알람음, 해제할 기상 태그(1개 이상 필수)를 고른다.
 */
@Composable
fun AlarmDetailScreen(alarmId: Long, onClose: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onClose)

    val app = LocalContext.current.applicationContext as SleepAlarmApp
    // 휠의 처음 위치를 정해야 하므로 알람을 다 읽은 뒤에 편집 화면을 그린다
    val loaded by produceState<Alarm?>(initialValue = null, alarmId) {
        value = if (alarmId == 0L) newAlarm() else app.alarmRepository.get(alarmId) ?: newAlarm()
    }
    val alarm = loaded ?: return
    AlarmEditor(initial = alarm, isNew = alarm.id == 0L, onClose = onClose, modifier = modifier)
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
private fun AlarmEditor(initial: Alarm, isNew: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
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
    var showTagDialog by remember { mutableStateOf(false) }
    // 지워진 태그는 빼고 등록된 기상 태그만 저장한다
    val tagIds = chosenTagIds.filter { id -> wakeTags.any { it.id == id } }.toSet()
    val canSave = tagIds.isNotEmpty()

    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val picked = result.data?.let {
            IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        }
        // "기본 알람음"을 고르면 null로 저장한다
        soundUri = picked?.takeUnless { RingtoneManager.isDefault(it) }?.toString()
    }
    val soundName = remember(soundUri) { context.ringtoneTitle(soundUri) }

    fun save() {
        scope.launch {
            app.alarmRepository.save(
                initial.copy(
                    hour = to24Hour(hour12, isPm),
                    minute = minute,
                    days = days,
                    label = label.trim().ifEmpty { "알람" },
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
            TextButton(onClick = ::save, enabled = canSave) { Text("저장") }
        }

        // 시각: 시 : 분  AM/PM
        Row(verticalAlignment = Alignment.CenterVertically) {
            WheelPicker(
                items = HOUR_ITEMS,
                initialIndex = initialHour12 - 1,
                onSelect = { hour12 = it + 1 },
                modifier = Modifier.weight(1f),
            )
            Text(":", style = MaterialTheme.typography.headlineMedium)
            WheelPicker(
                items = MINUTE_ITEMS,
                initialIndex = initial.minute,
                onSelect = { minute = it },
                modifier = Modifier.weight(1f),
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

        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text("레이블") },
            placeholder = { Text("알람") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        HorizontalDivider()
        SettingRow(title = "알람음", value = soundName, onClick = { soundPicker.launch(ringtonePickerIntent(soundUri)) })
        HorizontalDivider()
        SettingRow(
            title = "해제할 태그",
            value = wakeTags.filter { it.id in tagIds }.joinToString { it.alias }.ifEmpty { "선택하세요" },
            onClick = { showTagDialog = true },
            valueIsError = tagIds.isEmpty(),
        )
        HorizontalDivider()
        if (tagIds.isEmpty()) {
            Text(
                "알람을 끌 기상 태그를 1개 이상 골라야 저장할 수 있어요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (showTagDialog) {
            TagPickerDialog(
                tags = wakeTags,
                initialSelection = tagIds,
                onConfirm = { chosenTagIds = it; showTagDialog = false },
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

/** 월~일 원형 버튼. 여러 개를 고를 수 있다. */
@Composable
private fun DaySelector(selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { day ->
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

/** 기상 태그 여러 개 선택 팝업. 확인을 눌러야 반영된다. */
@Composable
private fun TagPickerDialog(
    tags: List<NfcTag>,
    initialSelection: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selection by remember { mutableStateOf(initialSelection) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("해제할 태그") },
        text = {
            if (tags.isEmpty()) {
                Text("등록된 기상 태그가 없어요. 설정에서 먼저 등록하세요.")
            } else {
                Column {
                    tags.forEach { tag ->
                        val checked = tag.id in selection
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selection = if (checked) selection - tag.id else selection + tag.id }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(tag.alias, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selection) }, enabled = selection.isNotEmpty()) { Text("확인") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
private fun SettingRow(title: String, value: String, onClick: (() -> Unit)?, valueIsError: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            color = if (valueIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onClick != null) Text("  >", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 시스템 알람음 선택 화면. 무음은 고를 수 없다. */
private fun ringtonePickerIntent(current: String?): Intent =
    Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "알람음")
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        putExtra(
            RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
            current?.let(Uri::parse) ?: Settings.System.DEFAULT_ALARM_ALERT_URI,
        )
    }

/** 알람음 이름. null이거나 읽을 수 없으면 "기본 알람음" */
private fun Context.ringtoneTitle(uri: String?): String {
    if (uri == null) return "기본 알람음"
    return runCatching { RingtoneManager.getRingtone(this, Uri.parse(uri))?.getTitle(this) }
        .getOrNull() ?: "기본 알람음"
}
