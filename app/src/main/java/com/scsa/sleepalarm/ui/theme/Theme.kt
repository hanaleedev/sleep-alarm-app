package com.scsa.sleepalarm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 앱 배경색. 시작 화면 색(res/values/colors.xml의 app_background)과 같은 값으로 둔다 */
private val AppBackground = Color(0xFF141218)

/** 밤에 보기 편하도록 항상 어두운 테마를 쓴다. */
@Composable
fun SleepAlarmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(background = AppBackground, surface = AppBackground),
        content = content,
    )
}
