package com.scsa.sleepalarm.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.beacon.BeaconSettingsScreen
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.launch

/** 설정 탭 (A): 계정 표시, NFC 태그 목록·등록, 비콘 연결 항목, 권한 확인. */
@Composable
fun SettingsTabScreen(onOpenPermissions: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as SleepAlarmApp
    val scope = rememberCoroutineScope()

    val tags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle(emptyList())
    val alarms by remember { app.alarmRepository.alarms() }.collectAsStateWithLifecycle(emptyList())
    val bedTag = tags.firstOrNull { it.type == TagType.BED }
    val wakeTags = tags.filter { it.type == TagType.WAKE }

    var registering by rememberSaveable { mutableStateOf(false) }
    var showBeacon by rememberSaveable { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<NfcTag?>(null) }
    var deleteTarget by remember { mutableStateOf<NfcTag?>(null) }

    if (registering) {
        TagRegisterScreen(
            tags = app.tagRepository,
            hasBedTag = bedTag != null,
            onDone = { registering = false },
            modifier = modifier,
        )
        return
    }

    if (showBeacon) {
        BeaconSettingsScreen(onBack = { showBeacon = false }, modifier = modifier)
        return
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("설정", style = MaterialTheme.typography.headlineMedium)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(
                    "NFC 태그",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )

                SectionTitle("침대 태그")
                if (bedTag != null) {
                    TagRow(bedTag, onRename = { renameTarget = bedTag }, onDelete = { deleteTarget = bedTag })
                } else {
                    Text(
                        "침대 태그가 없어 취침 시각을 기록할 수 없습니다.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionTitle("기상 태그")
                if (wakeTags.isEmpty()) {
                    Text(
                        "기상 태그가 없어 알람을 만들 수 없어요.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                wakeTags.forEach { tag ->
                    TagRow(tag, onRename = { renameTarget = tag }, onDelete = { deleteTarget = tag })
                }

                Button(
                    onClick = { registering = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) { Text("태그 등록") }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            ListItem(
                headlineContent = { Text("비콘 연결") },
                modifier = Modifier.clickable { showBeacon = true },
            )
        }

        OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
            Text("권한 및 기기 설정 확인")
        }
    }

    renameTarget?.let { tag ->
        RenameDialog(
            tag = tag,
            onConfirm = { alias ->
                scope.launch { app.tagRepository.rename(tag.id, alias) }
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { tag ->
        DeleteDialog(
            tag = tag,
            usedBy = alarms.filter { tag.id in it.tagIds },
            onConfirm = {
                scope.launch {
                    app.tagRepository.delete(tag.id)
                    // 태그가 0개가 된 알람은 기본 알람으로 울린다. 예약을 다시 맞춘다
                    app.alarmScheduler.rescheduleAll()
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun TagRow(tag: NfcTag, onRename: () -> Unit, onDelete: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        ListItem(
            headlineContent = { Text(tag.alias) },
            supportingContent = { Text(tag.type.label()) },
            modifier = Modifier.clickable { menuOpen = true },
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text("이름 바꾸기") }, onClick = {
                menuOpen = false
                onRename()
            })
            DropdownMenuItem(text = { Text("삭제") }, onClick = {
                menuOpen = false
                onDelete()
            })
        }
    }
}

@Composable
private fun RenameDialog(tag: NfcTag, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var alias by rememberSaveable { mutableStateOf(tag.alias) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이름 바꾸기") },
        text = {
            OutlinedTextField(
                value = alias,
                onValueChange = { alias = it.take(20) },
                label = { Text("별칭") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(alias.trim()) }, enabled = alias.isNotBlank()) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
private fun DeleteDialog(tag: NfcTag, usedBy: List<Alarm>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("'${tag.alias}' 삭제") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("삭제하면 이 태그를 찍어도 인정되지 않아요.")
                if (usedBy.isNotEmpty()) {
                    Text("이 태그를 쓰는 알람:")
                    usedBy.forEach { Text("• ${it.timeText()} ${it.label}") }
                    if (usedBy.any { it.tagIds == setOf(tag.id) }) {
                        Text(
                            "이 태그만 쓰던 알람은 끄기 버튼으로 끄는 기본 알람으로 바뀌어요.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("삭제") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

private fun Alarm.timeText(): String {
    val amPm = if (hour < 12) "오전" else "오후"
    val h = (hour % 12).let { if (it == 0) 12 else it }
    return "$amPm $h:%02d".format(minute)
}
