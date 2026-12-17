package com.scsa.sleepalarm.sleep

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.SleepRecord
import com.scsa.sleepalarm.ui.SubScreenHeader
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset


/** 기록 추가([record] == null)와 수정·삭제. 직접 입력한 기록으로 저장한다(manual = true). */
@Composable
fun RecordEditScreen(record: SleepRecord?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onDone)
    val app = LocalContext.current.applicationContext as SleepAlarmApp
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }

    var wakeDate by rememberSaveable { mutableStateOf(record?.wokeAt?.atZone(zone)?.toLocalDate() ?: LocalDate.now()) }
    var bedtime by rememberSaveable {
        mutableStateOf(record?.startedAt?.atZone(zone)?.toLocalTime()?.withSecond(0)?.withNano(0) ?: LocalTime.of(23, 0))
    }
    var wakeTime by rememberSaveable {
        mutableStateOf(record?.wokeAt?.atZone(zone)?.toLocalTime()?.withSecond(0)?.withNano(0) ?: LocalTime.of(7, 0))
    }
    // 하루에 기록은 1개만. 다른 기록이 이미 있는 기상 날짜(수정 중인 기록 자신은 뺀다)
    val history by remember { app.sleepRepository.history() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val takenDates = remember(history, record?.id) {
        history.filter { it.id != record?.id }.mapNotNull { it.wokeAt?.atZone(zone)?.toLocalDate() }.toSet()
    }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    // 직접 입력할 때는 취침·기상 시각을 항상 둘 다 기록한다
    val times = manualRecordTimes(wakeDate, bedtime, wakeTime, zone)
    val error = when {
        wakeDate in takenDates -> "이 날은 이미 기록이 있어요.\n날짜를 다시 선택해주세요."
        bedtime == wakeTime -> "취침 시각과 기상 시각이 같아요."
        times.wokeAt.isAfter(Instant.now()) -> "아직 오지 않은 시각은 저장할 수 없어요."
        else -> null
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 다른 하위 화면과 같은 머리글(왼쪽 뒤로, 가운데 제목, 오른쪽 저장)
        SubScreenHeader(
            if (record == null) "기록 추가" else "기록 수정",
            onBack = onDone,
            onSave = {
                scope.launch {
                    app.sleepRepository.saveManual(
                        SleepRecord(record?.id ?: 0L, times.startedAt, times.wokeAt, record?.alarmId, manual = true)
                    )
                    onDone()
                }
            },
            saveEnabled = error == null,
        )

        FieldRow("기상 날짜", formatDayTitle(wakeDate)) { pickingDate = true }

        // 한 화면에 다 들어가도록 휠은 3칸만 보여 준다
        Text("취침 시각", style = MaterialTheme.typography.titleMedium)
        TimeWheel(initial = bedtime, onChange = { bedtime = it }, visibleCount = 3)
        Text("기상 시각", style = MaterialTheme.typography.titleMedium)
        TimeWheel(initial = wakeTime, onChange = { wakeTime = it }, visibleCount = 3)

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (record != null) {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("기록 삭제", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (pickingDate) {
        DatePickDialog(wakeDate, onPick = { wakeDate = it; pickingDate = false }) { pickingDate = false }
    }

    if (confirmDelete && record != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("기록 삭제") },
            text = { Text("이 기록을 삭제할까요? 통계에서도 빠져요.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        app.sleepRepository.delete(record.id)
                        onDone()
                    }
                }) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun FieldRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = onClick) { Text(value) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // DatePicker는 UTC 자정 기준 millis를 쓴다
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    ?: onDismiss()
            }) { Text("확인") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    ) {
        // 선택한 날짜를 크게 보여 주는 제목·머리글과 입력 방식 전환은 빼고 달력만 둔다
        DatePicker(state = state, title = null, headline = null, showModeToggle = false)
    }
}
