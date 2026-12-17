package com.scsa.sleepalarm.settings

import com.scsa.sleepalarm.ui.theme.BbeonTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import com.scsa.sleepalarm.ui.theme.BbeonCard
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
import com.scsa.sleepalarm.ui.permission.WarningBadge
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.scsa.sleepalarm.ui.permission.allPermissionsGranted
import com.scsa.sleepalarm.ui.permission.isGranted
import com.scsa.sleepalarm.ui.tutorial.TutorialScreen
import com.scsa.sleepalarm.R
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import com.scsa.sleepalarm.ui.theme.AppPalette
import com.scsa.sleepalarm.ui.theme.ThemeStore
import com.scsa.sleepalarm.ui.theme.colors

/** 설정 탭에서 여는 하위 화면 */
private enum class SettingsPage { MAIN, NFC, BEACON, PERMISSION, TUTORIAL }

/**
 * 설정 탭 (A): NFC 태그 연결, 비콘 연결, 권한 설정 항목. 누르면 각 화면을 연다.
 * [startWithTagRegister]면 기상 태그 등록 화면부터 연다(알람 상세의 "태그 등록하기").
 * [startWithBeacon]이면 비콘 화면부터 연다(알람 목록 경고의 "비콘 등록").
 */
@Composable
fun SettingsTabScreen(
    modifier: Modifier = Modifier,
    startWithTagRegister: Boolean = false,
    startWithBeacon: Boolean = false,
) {
    val context = LocalContext.current
    val app = context.applicationContext as SleepAlarmApp
    val scope = rememberCoroutineScope()
    var page by rememberSaveable {
        mutableStateOf(
            when {
                startWithTagRegister -> SettingsPage.NFC
                startWithBeacon -> SettingsPage.BEACON
                else -> SettingsPage.MAIN
            }
        )
    }

    // 불러오기 전(null)에는 "태그 없음"을 보여 주지 않는다
    val loadedTags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle<List<NfcTag>?>(null)
    val tags = loadedTags.orEmpty()
    val alarms by remember { app.alarmRepository.alarms() }.collectAsStateWithLifecycle(emptyList())
    val bedTag = tags.firstOrNull { it.type == TagType.BED }
    val wakeTags = tags.filter { it.type == TagType.WAKE }
    val beacon by app.homeBeacon.beacon.collectAsState()
    // 시스템 설정에서 권한을 바꾸고 돌아오면 다시 확인한다
    var resumeCount by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeCount++
        onPauseOrDispose { }
    }
    val permissionsGranted = remember(resumeCount, page) {
        context.allPermissionsGranted() && context.isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }

    // 등록 중인 태그 종류. null이면 목록
    var registerType by rememberSaveable { mutableStateOf(if (startWithTagRegister) TagType.WAKE else null) }
    var renameTarget by remember { mutableStateOf<NfcTag?>(null) }
    var deleteTarget by remember { mutableStateOf<NfcTag?>(null) }

    when (page) {
        SettingsPage.MAIN -> Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 다른 탭의 구역 제목(통계·기록, 수면 알림·알람)과 같은 크기
            Text("설정", style = MaterialTheme.typography.titleLarge)

            // 알람을 끄는 기상 태그가 없으면 미등록으로 본다. 불러오기 전에는 표시하지 않는다
            SettingsEntry(
                "NFC 태그",
                onClick = { page = SettingsPage.NFC },
                warning = "미등록".takeIf { loadedTags != null && wakeTags.isEmpty() },
            ) {
                if (loadedTags != null) Text("기상 ${wakeTags.size}개 · 취침 ${if (bedTag != null) 1 else 0}개")
            }

            SettingsEntry(
                "비콘",
                onClick = { page = SettingsPage.BEACON },
                warning = "미등록".takeIf { beacon == null },
            ) {
                beacon?.let { Text(it.mac) }
            }

            // 하나라도 허용되지 않았으면(위치는 '항상 허용'까지) 미허용으로 표시한다
            SettingsEntry(
                "권한",
                onClick = { page = SettingsPage.PERMISSION },
                warning = "미허용".takeIf { !permissionsGranted },
            ) {
                Text(if (permissionsGranted) "모두 허용" else "허용이 필요한 권한이 있어요")
            }

            SettingsEntry("사용 튜토리얼", onClick = { page = SettingsPage.TUTORIAL }) {
                Text("앱 사용법 다시 보기")
            }

            ThemePicker()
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

        SettingsPage.NFC -> registerType?.let { type ->
            TagRegisterScreen(
                tags = app.tagRepository,
                type = type,
                // 종류 이름은 카드 제목에 있으므로 기본 레이블에는 "태그"를 붙이지 않는다
                defaultLabel = if (type == TagType.BED) "취침" else "기상 ${wakeTags.size + 1}",
                hasBedTag = bedTag != null,
                onDone = { registerType = null },
                modifier = modifier,
            )
        } ?: Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BackHandler { page = SettingsPage.MAIN }
            SubScreenHeader("NFC 태그", onBack = { page = SettingsPage.MAIN })

            // 기상 태그를 위에, 취침 태그를 아래에 따로된 카드로 둔다
            BbeonCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
                SectionTitle("기상 태그")
                if (wakeTags.isEmpty()) {
                    Text(
                        "기상 태그가 없어 태그로 끄는 알람을 만들 수 없어요.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                wakeTags.forEach { tag ->
                    TagRow(tag, onRename = { renameTarget = tag }, onDelete = { deleteTarget = tag })
                }
                RegisterButton { registerType = TagType.WAKE }
            }
            }

            BbeonCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
                SectionTitle("취침 태그")
                if (bedTag != null) {
                    TagRow(bedTag, onRename = { renameTarget = bedTag }, onDelete = { deleteTarget = bedTag })
                } else {
                    Text(
                        "취침 태그가 없어 취침 시각을 기록할 수 없어요.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                RegisterButton { registerType = TagType.BED }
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

/**
 * 설정 첫 화면의 항목: 제목, 현재 상태, 오른쪽 › 표시. 누르면 하위 화면을 연다.
 * [warning]이 있으면 오른쪽에 노란 경고 세모와 그 글자("미등록", "미허용")를 보여 준다.
 */
@Composable
private fun SettingsEntry(
    title: String,
    onClick: () -> Unit,
    warning: String? = null,
    status: @Composable () -> Unit,
) {
    BbeonCard(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(title, style = MaterialTheme.typography.titleLarge) },
            supportingContent = status,
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (warning != null) WarningBadge(warning, Modifier.padding(end = 12.dp))
                    Text("›", style = MaterialTheme.typography.headlineMedium)
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onClick),
        )
    }
}

/** 테마 색 고르기. 누르면 앱 전체 색이 바로 바뀐다 */
@Composable
private fun ThemePicker() {
    val context = LocalContext.current
    val current by remember { ThemeStore.palette(context) }.collectAsState()
    BbeonCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("테마", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppPalette.entries.forEach { palette ->
                    val colors = palette.colors()
                    val selected = palette == current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .background(if (selected) colors.primarySoft else BbeonTheme.colors.overlay.copy(alpha = 0.05f))
                            .border(
                                1.dp,
                                if (selected) colors.primary else Color.Transparent,
                                MaterialTheme.shapes.small,
                            )
                            .clickable { ThemeStore.set(context, palette) }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                    ) {
                        // 포인트 색과 보조 색을 겹쳐 보여 준다
                        Box {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(colors.primary))
                            Box(
                                Modifier
                                    .padding(start = 10.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondary)
                            )
                        }
                        Text(
                            palette.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RegisterButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) { Text("태그 추가") }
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
    // 종류는 카드 제목에 있으므로 레이블만 보여 주고, 오른쪽 끝에 수정·삭제 아이콘을 둔다
    ListItem(
        headlineContent = { Text(tag.alias) },
        trailingContent = {
            Row {
                // 선으만 그린 작은 아이콘, 회색 한 가지 색
                val iconTint = MaterialTheme.colorScheme.onSurfaceVariant
                IconButton(onClick = onRename) {
                    Icon(
                        painterResource(R.drawable.ic_edit),
                        contentDescription = "태그 이름 수정",
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = "태그 삭제",
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun RenameDialog(tag: NfcTag, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var alias by rememberSaveable { mutableStateOf(tag.alias) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("태그 이름 바꾸기") },
        text = {
            OutlinedTextField(
                value = alias,
                onValueChange = { alias = limitTagName(it) },
                label = { Text("태그 이름") },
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
