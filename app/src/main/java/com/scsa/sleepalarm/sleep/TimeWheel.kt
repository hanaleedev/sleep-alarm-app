package com.scsa.sleepalarm.sleep

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.scsa.sleepalarm.alarm.WheelPicker
import com.scsa.sleepalarm.alarm.WheelRow
import com.scsa.sleepalarm.alarm.wheelTextStyle
import com.scsa.sleepalarm.alarm.to12Hour
import com.scsa.sleepalarm.alarm.to24Hour
import java.time.LocalTime
import java.util.Locale

// 알람 상세 화면과 같은 휠 모양 (시 : 분  AM/PM)
private val HOUR_ITEMS = (1..12).map { it.toString() }
private val MINUTE_ITEMS = (0..59).map { String.format(Locale.ROOT, "%02d", it) }
private val AM_PM_ITEMS = listOf("AM", "PM")

/**
 * 알람 시각 설정과 같은 시·분·AM/PM 휠. 휠을 돌릴 때마다 [onChange]를 부른다.
 * 한 화면에 휠을 여러 개 두는 곳(기록 추가)에서는 [visibleCount]를 3으로 줄여 쓴다.
 */
@Composable
fun TimeWheel(
    initial: LocalTime,
    onChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    visibleCount: Int = 5,
) {
    val initial12 = remember { to12Hour(initial.hour) }
    var hour12 by remember { mutableIntStateOf(initial12.first) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var isPm by remember { mutableStateOf(initial12.second) }
    val currentOnChange by rememberUpdatedState(onChange)

    fun notifyChange() = currentOnChange(LocalTime.of(to24Hour(hour12, isPm), minute))

    WheelRow(modifier = modifier, visibleCount = visibleCount) {
        WheelPicker(
            items = HOUR_ITEMS,
            initialIndex = initial12.first - 1,
            onSelect = { hour12 = it + 1; notifyChange() },
            modifier = Modifier.weight(1f),
            cyclic = true,
            visibleCount = visibleCount,
        )
        Text(":", style = wheelTextStyle())
        WheelPicker(
            items = MINUTE_ITEMS,
            initialIndex = initial.minute,
            onSelect = { minute = it; notifyChange() },
            modifier = Modifier.weight(1f),
            cyclic = true,
            visibleCount = visibleCount,
        )
        WheelPicker(
            items = AM_PM_ITEMS,
            initialIndex = if (initial12.second) 1 else 0,
            onSelect = { isPm = it == 1; notifyChange() },
            modifier = Modifier.weight(1f),
            visibleCount = visibleCount,
        )
    }
}
