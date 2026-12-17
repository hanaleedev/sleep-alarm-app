package com.scsa.sleepalarm.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.ui.theme.BbeonColors
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import com.scsa.sleepalarm.ui.theme.ambientGlow
import com.scsa.sleepalarm.ui.theme.bbeonCard
import kotlinx.coroutines.launch
import com.scsa.sleepalarm.sleep.BedtimeReminder
import com.scsa.sleepalarm.sleep.BedtimeSchedule
import com.scsa.sleepalarm.sleep.ScheduleScreen
import com.scsa.sleepalarm.sleep.formatClock
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

/** 새 알람을 연다는 뜻의 editingId 값 */
private const val NEW_ALARM_ID = 0L

/**
 * 알람 탭 (B, F2). 알람 목록을 켜진 알람부터, 그 안에서는 하루 중 시각 순으로 카드로 보여 준다.
 * + 또는 카드를 누르면 알람 상세를 연다. 상세 화면은 상태로 전환하고 BackHandler로 닫는다.
 */
@Composable
fun AlarmTabScreen(
    scheduler: AndroidAlarmScheduler,
    onRegisterTag: () -> Unit,
    onOpenBeacon: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as SleepAlarmApp
    val savedAlarms by remember { app.alarmRepository.alarms() }.collectAsStateWithLifecycle(initialValue = emptyList())
    // 켜진 알람을 위에, 각각 하루 중 시각 순으로 보여 준다
    val alarms = remember(savedAlarms) {
        savedAlarms.sortedWith(compareByDescending<Alarm> { it.enabled }.thenBy { it.hour }.thenBy { it.minute })
    }
    val tags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val colors = BbeonTheme.colors

    // null이면 목록, NEW_ALARM_ID면 새 알람, 그 외는 수정할 알람 ID
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    // 수면 스케줄(목표 취침 알림) 화면. 화면은 A의 sleep/ScheduleScreen을 그대로 쓴다
    var showSchedule by rememberSaveable { mutableStateOf(false) }
    // 편집 모드: 각 알람 왼쪽에 삭제 버튼을 보여 준다. 알람이 다 지워지면 저절로 끝난다
    var deleteMode by rememberSaveable { mutableStateOf(false) }
    val noAlarms = savedAlarms.isEmpty()
    LaunchedEffect(noAlarms) { if (noAlarms) deleteMode = false }

    if (showSchedule) {
        ScheduleScreen(onBack = { showSchedule = false }, modifier = modifier)
        return
    }

    val editing = editingId
    if (editing != null) {
        AlarmDetailScreen(
            alarmId = editing,
            onClose = { editingId = null },
            onRegisterTag = onRegisterTag,
            modifier = modifier,
        )
        return
    }

    Column(modifier = modifier) {
        Header(
            colors = colors,
            showEdit = alarms.isNotEmpty(),
            editing = deleteMode,
            onToggleEdit = { deleteMode = !deleteMode },
            onAdd = { editingId = NEW_ALARM_ID },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AlarmWarnings(scheduler = scheduler, onOpenBeacon = onOpenBeacon, onRegisterTag = onRegisterTag)
            }

            item { SectionTitle("수면 알림") }
            item {
                // 스케줄 화면에서 바꾼 값을 돌아와서 다시 읽는다
                val context = LocalContext.current
                val schedule = remember(showSchedule) { BedtimeReminder.load(context) }
                SleepScheduleCard(schedule, colors, onClick = { showSchedule = true })
            }

            item { SectionTitle("알람") }
            if (alarms.isEmpty()) {
                item {
                    Text(
                        "+ 를 눌러 알람을 추가하세요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            items(alarms, key = { it.id }) { alarm ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (deleteMode) {
                        IconButton(onClick = {
                            scope.launch {
                                app.alarmRepository.delete(alarm.id)
                                scheduler.rescheduleAll()
                            }
                        }) {
                            Icon(
                                painterResource(R.drawable.ic_delete),
                                contentDescription = "알람 삭제",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        AlarmCard(
                            alarm = alarm,
                            tags = tags,
                            colors = colors,
                            // 편집 모드에서는 카드를 눌러도 상세를 열지 않는다
                            onClick = { if (!deleteMode) editingId = alarm.id },
                            onToggle = { enabled ->
                                scope.launch {
                                    app.alarmRepository.setEnabled(alarm.id, enabled)
                                    scheduler.rescheduleAll()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 머리글의 + 왼쪽 "편집" 버튼. 누르면 포인트 색 ✓ 버튼으로 바뀌고, ✓를 누르면 편집이 끝난다.
 */
@Composable
private fun EditToggle(editing: Boolean, colors: BbeonColors, onToggle: () -> Unit) {
    if (editing) {
        Box(
            modifier = Modifier
                .size(HEADER_BUTTON_SIZE)
                .clip(CircleShape)
                .background(colors.primary)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = "편집 끝",
                tint = colors.onPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    } else {
        Box(
            modifier = Modifier
                .height(HEADER_BUTTON_SIZE)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onToggle)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "편집",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textMuted,
            )
        }
    }
}

/** 머리글 버튼(편집 ✓, +) 크기. 수면 탭의 기록 추가 버튼과 같다 */
private val HEADER_BUTTON_SIZE = 36.dp

/** 탭 안 구역 제목(수면 알림, 알람). 수면 탭의 통계·기록 제목과 같은 크기 */
@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

/** 목표 취침 알림 요약. 누르면 수면 스케줄 화면을 연다 */
@Composable
private fun SleepScheduleCard(schedule: BedtimeSchedule, colors: BbeonColors, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bbeonCard(colors)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 켜져 있으면 알람 카드처럼 "11:00 PM", 꺼져 있으면 "알림 꺼짐"
        if (schedule.enabled) {
            val (hour12, isPm) = to12Hour(schedule.hour)
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.weight(1f)) {
                Text(
                    String.format(Locale.ROOT, "%02d:%02d", hour12, schedule.minute),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 26.sp,
                )
                Text(
                    if (isPm) "PM" else "AM",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.primary,
                    modifier = Modifier.padding(start = 6.dp, bottom = 3.dp),
                )
            }
        } else {
            Text(
                "알림 꺼짐",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textMuted,
                modifier = Modifier.weight(1f),
            )
        }
        Text("›", style = MaterialTheme.typography.headlineMedium, color = colors.textMuted)
    }
}

/** 왼쪽 번개 로고와 앱 이름, 오른쪽 편집 버튼(알람이 있을 때만)과 알람 추가 버튼 */
@Composable
private fun Header(
    colors: BbeonColors,
    showEdit: Boolean,
    editing: Boolean,
    onToggleEdit: () -> Unit,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "번쩍알람",
            fontSize = 19.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            modifier = Modifier.weight(1f),
        )
        if (showEdit) {
            EditToggle(editing = editing, colors = colors, onToggle = onToggleEdit)
            Spacer(Modifier.width(8.dp))
        }
        // 배경에 가까운 둥근 버튼에 포인트 색 + (수면 탭 기록 추가 버튼과 같은 모양)
        Box(
            modifier = Modifier
                .size(HEADER_BUTTON_SIZE)
                .bbeonCard(colors, shape = CircleShape)
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_add),
                contentDescription = "알람 추가",
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 일요일부터 보여 주는 요일 줄 */
private val WeekOrder = listOf(
    DayOfWeek.SUNDAY to "일", DayOfWeek.MONDAY to "월", DayOfWeek.TUESDAY to "화", DayOfWeek.WEDNESDAY to "수",
    DayOfWeek.THURSDAY to "목", DayOfWeek.FRIDAY to "금", DayOfWeek.SATURDAY to "토",
)

/**
 * 알람 카드: 위에 요일 줄(반복하는 요일만 밝게), 큰 시각과 AM/PM,
 * 아래에 레이블과 (태그로 끄는 알람이면) 태그 아이콘 + "태그해서 해제".
 * 꺼진 알람은 흐리게 보여 준다.
 */
@Composable
private fun AlarmCard(
    alarm: Alarm,
    tags: List<NfcTag>,
    colors: BbeonColors,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val on = alarm.enabled
    val (hour12, isPm) = to12Hour(alarm.hour)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (on) 1f else 0.62f)
            .bbeonCard(colors)
            .border(1.dp, if (on) colors.primary.copy(alpha = 0.22f) else Color.Transparent, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // 요일 줄: 반복하는 요일만 밝게, 나머지는 어둡게(무채색)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeekOrder.forEach { (day, name) ->
                        val active = day in alarm.days
                        Text(
                            name,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            // 반복 요일은 시각 글자보다 조금 연하게, 나머지는 더 흐리게
                            color = colors.text.copy(alpha = if (active) 0.7f else 0.22f),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        String.format(Locale.ROOT, "%02d:%02d", hour12, alarm.minute),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 32.sp,
                    )
                    Text(
                        if (isPm) "PM" else "AM",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (on) colors.primary else colors.textMuted,
                        modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
                    )
                }
                // 레이블, 태그로 끄는 알람이면 옆에 태그 아이콘과 "태그해서 해제"
                val needsTag = tags.any { it.id in alarm.tagIds }
                if (alarm.label.isNotBlank() || needsTag) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        if (alarm.label.isNotBlank()) {
                            Text(
                                alarm.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.overlay.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (needsTag) {
                            Icon(
                                painterResource(R.drawable.ic_tag),
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier
                                    .padding(start = if (alarm.label.isNotBlank()) 10.dp else 0.dp)
                                    .size(13.dp),
                            )
                            Text(
                                "태그해서 해제",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                }
            }
            Switch(
                checked = on,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary,
                    checkedTrackColor = colors.primary,
                    checkedBorderColor = colors.primary,
                    uncheckedThumbColor = Color(0xFF888888),
                    uncheckedTrackColor = BbeonTheme.colors.overlay.copy(alpha = 0.12f),
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

