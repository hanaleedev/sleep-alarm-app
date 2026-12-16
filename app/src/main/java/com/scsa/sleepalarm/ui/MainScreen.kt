package com.scsa.sleepalarm.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.alarm.AlarmTabScreen
import com.scsa.sleepalarm.alarm.AndroidAlarmScheduler
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.settings.SettingsTabScreen
import com.scsa.sleepalarm.sleep.SleepTabScreen

enum class MainTab(val label: String, @param:DrawableRes val icon: Int) {
    ALARM("알람", R.drawable.ic_tab_alarm),
    SLEEP("수면", R.drawable.ic_tab_sleep),
    SETTINGS("설정", R.drawable.ic_tab_settings),
}

/**
 * 하단 탭 3개(알람·수면·설정) 골격. 화면 이동 라이브러리 없이 상태로 전환한다.
 * 각 탭의 상세 화면은 탭 안에서 상태와 BackHandler로 연다.
 */
@Composable
fun MainScreen(
    state: SleepState,
    scheduler: AndroidAlarmScheduler,
    modifier: Modifier = Modifier,
    startInSettings: Boolean = false,
) {
    var tab by rememberSaveable { mutableStateOf(if (startInSettings) MainTab.SETTINGS else MainTab.ALARM) }
    // 알람 탭의 "비콘 등록하러 가기"로 설정 탭에 가면 비콘 연결 화면을 바로 연다
    var openBeacon by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = {
                            openBeacon = false
                            tab = item
                        },
                        icon = { Icon(painterResource(item.icon), contentDescription = null) },
                        label = { Text(item.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        val content = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        when (tab) {
            MainTab.ALARM -> AlarmTabScreen(
                scheduler = scheduler,
                onOpenSettings = {
                    openBeacon = true
                    tab = MainTab.SETTINGS
                },
                modifier = content,
            )
            MainTab.SLEEP -> SleepTabScreen(state = state, modifier = content)
            MainTab.SETTINGS -> SettingsTabScreen(
                startWithBeacon = openBeacon,
                modifier = content,
            )
        }
    }
}
