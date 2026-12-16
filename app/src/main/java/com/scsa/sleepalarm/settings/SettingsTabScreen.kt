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
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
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
import android.Manifest
import androidx.activity.compose.BackHandler
import com.scsa.sleepalarm.beacon.BeaconSettingsScreen
import com.scsa.sleepalarm.ui.SubScreenHeader
import com.scsa.sleepalarm.ui.permission.PermissionScreen
import com.scsa.sleepalarm.ui.permission.allPermissionsGranted
import com.scsa.sleepalarm.ui.permission.isGranted
import com.scsa.sleepalarm.ui.tutorial.TutorialScreen
import com.scsa.sleepalarm.R
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.launch

/** 설정 탭에서 여는 하위 화면 */
private enum class SettingsPage { MAIN, NFC, BEACON, PERMISSION, TUTORIAL }

/** 설정 탭 (A): NFC 태그 연결, 비콘 연결, 권한 설정 항목. 누르면 각 화면을 연다. */
@Composable
fun SettingsTabScreen(
    modifier: Modifier = Modifier,
    startWithBeacon: Boolean = false,
) {
    val context = LocalContext.current
    val app = context.applicationContext as SleepAlarmApp
    val scope = rememberCoroutineScope()

    // 불러오기 전(null)에는 "태그 없음"을 보여 주지 않는다
    val loadedTags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle<List<NfcTag>?>(null)
    val tags = loadedTags.orEmpty()
    val alarms by remember { app.alarmRepository.alarms() }.collectAsStateWithLifecycle(emptyList())
    val bedTag = tags.firstOrNull { it.type == TagType.BED }
    val wakeTags = tags.filter { it.type == TagType.WAKE }
    val beacon by app.homeBeacon.beacon.collectAsState()

    var page by rememberSaveable {
        mutableStateOf(if (startWithBeacon) SettingsPage.BEACON else SettingsPage.MAIN)
    }
    var registering by rememberSaveable { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<NfcTag?>(null) }
    var deleteTarget by remember { mutableStateOf<NfcTag?>(null) }

    when (page) {
        SettingsPage.MAIN -> Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("설정", style = MaterialTheme.typography.headlineMedium)

            // 알람을 끄는 기상 태그가 없으면 미등록으로 본다. 불러오기 전에는 표시하지 않는다
            SettingsEntry(
                "NFC 태그 연결",
                onClick = { page = SettingsPage.NFC },
                unregistered = loadedTags != null && wakeTags.isEmpty(),
            ) {
                if (loadedTags != null) Text("침대 ${if (bedTag != null) 1 else 0}개 · 기상 ${wakeTags.size}개")
            }

            SettingsEntry(
                "비콘 연결",
                onClick = { page = SettingsPage.BEACON },
                unregistered = beacon == null,
            ) {
                beacon?.let { Text(it.mac) }
            }

            SettingsEntry("권한 설정", onClick = { page = SettingsPage.PERMISSION }) {
                val granted = context.allPermissionsGranted() &&
                    context.isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                if (granted) {
                    Text("모두 허용됨")
                } else {
                    Text("허용 필요", color = MaterialTheme.colorScheme.error)
                }
            }

            SettingsEntry("사용 튜토리얼", onClick = { page = SettingsPage.TUTORIAL }) {
                Text("앱 사용법 다시 보기")
            }
        }

        SettingsPage.TUTORIAL -> {
            BackHandler { page = SettingsPage.MAIN }
            TutorialScreen(
                onSkip = { page = SettingsPage.MAIN },
                onGoToSettings = { page = SettingsPage.MAIN },
                modifier = modifier,
            )
        }

        SettingsPage.BEACON -> BeaconSettingsScreen(onBack = { page = SettingsPage.MAIN }, modifier = modifier)

        SettingsPage.PERMISSION -> PermissionScreen(onBack = { page = SettingsPage.MAIN }, modifier = modifier)

        SettingsPage.NFC -> if (registering) {
            TagRegisterScreen(
                tags = app.tagRepository,
                hasBedTag = bedTag != null,
                onDone = { registering = false },
                modifier = modifier,
            )
        } else Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BackHandler { page = SettingsPage.MAIN }
            SubScreenHeader("NFC 태그 연결") { page = SettingsPage.MAIN }

            Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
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

/** 미등록 표시용 노란색 */
private val WarningYellow = Color(0xFFFFC107)

/**
 * 설정 첫 화면의 항목: 제목, 현재 상태, 오른쪽 › 표시. 누르면 하위 화면을 연다.
 * [unregistered]면 오른쪽에 노란 경고 세모와 "미등록"을 보여 준다.
 */
@Composable
private fun SettingsEntry(
    title: String,
    onClick: () -> Unit,
    unregistered: Boolean = false,
    status: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(title, style = MaterialTheme.typography.titleLarge) },
            supportingContent = status,
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (unregistered) {
                        Icon(
                            painterResource(R.drawable.ic_warning),
                            contentDescription = null,
                            tint = WarningYellow,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            "미등록",
                            color = WarningYellow,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 4.dp, end = 12.dp),
                        )
                    }
                    Text("›", style = MaterialTheme.typography.headlineMedium)
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onClick),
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
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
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
