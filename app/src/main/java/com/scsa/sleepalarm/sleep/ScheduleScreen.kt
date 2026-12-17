package com.scsa.sleepalarm.sleep

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.scsa.sleepalarm.ui.theme.BbeonCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.scsa.sleepalarm.ui.SubScreenHeader
import java.time.LocalTime

/** 수면 알림: 목표 취침 시각과 알림 켜기/끄기(PRD F9). 바꾸면 바로 저장·예약한다. */
@Composable
fun ScheduleScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val initial = remember { BedtimeReminder.load(context) }
    var enabled by remember { mutableStateOf(initial.enabled) }
    var time by remember { mutableStateOf(LocalTime.of(initial.hour, initial.minute)) }
    var notificationsOn by remember { mutableStateOf(true) }

    // 설정 화면에서 돌아오면 알림 허용 여부를 다시 확인한다
    LifecycleResumeEffect(Unit) {
        notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }

    // 바뀔 때마다 바로 저장·재예약한다. 화면을 금방 닫아도 마지막 값이 남는다
    val schedule = BedtimeSchedule(enabled, time.hour, time.minute)
    LaunchedEffect(schedule) {
        if (schedule != BedtimeReminder.load(context)) BedtimeReminder.save(context, schedule)
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SubScreenHeader("수면 알림", onBack)

        BbeonCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("목표 취침 알림", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Text("목표 취침 시각", style = MaterialTheme.typography.titleMedium)
                TimeWheel(initial = time, onChange = { time = it })
            }
        }

        // 카드 밖, 배경 위에 바로 두는 안내 문구
        Text(
            "취침 태그가 찍혀있지 않으면 푸시 알림을 보내요",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        if (enabled && !notificationsOn) {
            Text("앱 알림이 꺼져 있어 취침 알림을 받을 수 없어요.", color = MaterialTheme.colorScheme.error)
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }) { Text("알림 설정") }
        }
    }
}
