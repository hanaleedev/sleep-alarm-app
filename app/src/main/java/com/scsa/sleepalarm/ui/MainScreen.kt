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
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(MainTab.ALARM) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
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
                onOpenSettings = { tab = MainTab.SETTINGS },
                modifier = content,
            )
            MainTab.SLEEP -> SleepTabScreen(state = state, modifier = content)
            MainTab.SETTINGS -> SettingsTabScreen(onOpenPermissions = onOpenPermissions, modifier = content)
        }
    }
}
