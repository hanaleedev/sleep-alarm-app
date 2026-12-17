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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import java.util.Locale

/** 새 알람을 연다는 뜻의 editingId 값 */
private const val NEW_ALARM_ID = 0L

/**
 * 알람 탭 (B, F2). 알람 목록을 하루 중 시각 순으로 카드로 보여 준다.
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
    val alarms by remember { app.alarmRepository.alarms() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by remember { app.tagRepository.tags() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val colors = BbeonTheme.colors

    // null이면 목록, NEW_ALARM_ID면 새 알람, 그 외는 수정할 알람 ID
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }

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
        Header(colors = colors, onAdd = { editingId = NEW_ALARM_ID })

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AlarmWarnings(scheduler = scheduler, onOpenBeacon = onOpenBeacon, onRegisterTag = onRegisterTag)
            }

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
                AlarmCard(
                    alarm = alarm,
                    tags = tags,
                    colors = colors,
                    onClick = { editingId = alarm.id },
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

/** 왼쪽 번개 로고와 앱 이름, 오른쪽 알람 추가 버튼 */
@Composable
private fun Header(colors: BbeonColors, onAdd: () -> Unit) {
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
        Box(
            modifier = Modifier
                .shadow(12.dp, RoundedCornerShape(14.dp), ambientColor = colors.glowPrimary, spotColor = colors.glowPrimary)
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.primary)
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = "알람 추가", tint = colors.onPrimary)
        }
    }
}

/**
 * 알람 카드: 큰 시각과 AM/PM, 레이블·반복 요일, 아래쪽에 알람음 칩과 해제 방식 칩.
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
                val sub = listOfNotNull(
                    alarm.label.ifBlank { null },
                    formatDays(alarm.days).replace(" ", "·").ifEmpty { null },
                ).joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(
                        sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = BbeonTheme.colors.overlay.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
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

        Box(
            Modifier
                .padding(top = 12.dp, bottom = 10.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(BbeonTheme.colors.overlay.copy(alpha = 0.05f))
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip(text = soundLabel(alarm.soundUri), modifier = Modifier.weight(1f, fill = false))
            val aliases = tags.filter { it.id in alarm.tagIds }.joinToString { it.alias }
            Chip(
                text = if (aliases.isEmpty()) "버튼으로 끄기" else "NFC $aliases",
                color = if (aliases.isEmpty() || !on) BbeonTheme.colors.text else colors.primary,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

@Composable
private fun Chip(text: String, modifier: Modifier = Modifier, color: Color = BbeonTheme.colors.text) {
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(BbeonTheme.colors.overlay.copy(alpha = 0.06f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** 목록에 보여 줄 알람음 이름. 시스템 알람음 이름은 읽는 데 시간이 걸려 목록에서는 묶어서 부른다 */
private fun soundLabel(uri: String?): String = when {
    uri == null -> "♪ 기본 알람음"
    else -> bbeonSoundOf(uri)?.let { "♪ ${it.title}" } ?: "♪ 시스템 알람음"
}
