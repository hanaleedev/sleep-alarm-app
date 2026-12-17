package com.scsa.sleepalarm.ui

import com.scsa.sleepalarm.ui.theme.ambientGlow
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.alarm.AlarmTabScreen
import com.scsa.sleepalarm.alarm.AndroidAlarmScheduler
import com.scsa.sleepalarm.settings.SettingsTabScreen
import com.scsa.sleepalarm.sleep.SleepTabScreen

/** 화면 아래에 떠 있는 둥근 유리 느낌 탭 바. 고른 탭은 포인트 색으로 칠한다 */
@Composable
private fun FloatingTabBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    val colors = BbeonTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .height(64.dp)
            .clip(shape)
            .background(BbeonTheme.colors.tabBar)
            .border(1.dp, BbeonTheme.colors.overlay.copy(alpha = 0.1f), shape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainTab.entries.forEach { item ->
            val isSelected = item == selected
            val tint = if (isSelected) colors.primary else BbeonTheme.colors.overlay.copy(alpha = 0.45f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) colors.primarySoft else Color.Transparent)
                    .clickable { onSelect(item) },
            ) {
                Icon(painterResource(item.icon), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                Text(
                    item.label,
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                )
            }
        }
    }
}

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
    scheduler: AndroidAlarmScheduler,
    modifier: Modifier = Modifier,
    startInSettings: Boolean = false,
) {
    var tab by rememberSaveable { mutableStateOf(if (startInSettings) MainTab.SETTINGS else MainTab.ALARM) }
    // 알람 상세의 "태그 등록하기"로 설정 탭에 가면 태그 등록 화면을 바로 연다
    var openTagRegister by rememberSaveable { mutableStateOf(false) }
    // 알람 목록 경고의 "비콘 등록"으로 설정 탭에 가면 비콘 화면을 바로 연다
    var openBeacon by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            FloatingTabBar(
                selected = tab,
                onSelect = {
                    openTagRegister = false
                    openBeacon = false
                    tab = it
                },
            )
        },
    ) { innerPadding ->
        val content = Modifier
            .fillMaxSize()
            .ambientGlow(BbeonTheme.colors)
            .padding(innerPadding)
        when (tab) {
            MainTab.ALARM -> AlarmTabScreen(
                scheduler = scheduler,
                onRegisterTag = {
                    openTagRegister = true
                    tab = MainTab.SETTINGS
                },
                onOpenBeacon = {
                    openBeacon = true
                    tab = MainTab.SETTINGS
                },
                modifier = content,
            )
            MainTab.SLEEP -> SleepTabScreen(modifier = content)
            MainTab.SETTINGS -> SettingsTabScreen(
                startWithTagRegister = openTagRegister,
                startWithBeacon = openBeacon,
                modifier = content,
            )
        }
    }
}
