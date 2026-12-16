package com.scsa.sleepalarm.beacon

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.BeaconProblem
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 연결 확인 버튼을 누른 결과 */
private sealed interface TestState {
    data object Idle : TestState
    data object Scanning : TestState
    data class Found(val rssi: Int) : TestState
    data object NotFound : TestState
    data object Failed : TestState
}

/**
 * 비콘 연결 화면 (B, PRD F11). 설정 탭의 "비콘 연결"에서 연다.
 * 등록된 비콘 정보, 연결 확인(지금 잡히는지), 스캔할 수 없는 이유를 보여 준다.
 * 비콘이 잡히면 기상 태그로만 끄고, 안 잡히면 끄기 버튼이 있는 기본 알람으로 울린다.
 */
@Composable
fun BeaconSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val homeBeacon = (context.applicationContext as SleepAlarmApp).homeBeacon
    val scope = rememberCoroutineScope()

    // 알람 시각(백그라운드) 기준 문제와, 지금 화면에서 스캔할 수 있는지를 따로 본다
    var alarmProblem by remember { mutableStateOf(homeBeacon.problem()) }
    var canScanNow by remember { mutableStateOf(context.beaconProblem(background = false) == null) }
    var testState by remember { mutableStateOf<TestState>(TestState.Idle) }
    var testJob by remember { mutableStateOf<Job?>(null) }

    fun refresh() {
        alarmProblem = homeBeacon.problem()
        canScanNow = context.beaconProblem(background = false) == null
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refresh() }
    val backgroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refresh() }

    LifecycleResumeEffect(Unit) {
        refresh()
        // 화면을 떠나면 확인 중인 스캔을 멈춘다
        onPauseOrDispose {
            testJob?.cancel()
            if (testState == TestState.Scanning) testState = TestState.Idle
        }
    }

    fun startTest() {
        val scanner = context.bluetoothScanner()
        if (scanner == null) {
            testState = TestState.Failed
            return
        }
        testState = TestState.Scanning
        testJob = scope.launch {
            val result = withTimeoutOrNull(AppConfig.BEACON_SCAN_TIMEOUT_MS) { scanUntilFound(context, scanner) }
            testState = when (result) {
                null -> TestState.NotFound
                is BeaconScanResult.Found -> TestState.Found(result.rssi)
                BeaconScanResult.Failed -> TestState.Failed
            }
        }
    }

    fun fixProblem(problem: BeaconProblem) {
        when (problem) {
            BeaconProblem.NO_PERMISSION -> permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
            BeaconProblem.NO_BACKGROUND_LOCATION ->
                backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            else -> context.startActivity(problem.settingsIntent(context))
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("뒤로") }
            Text(
                "비콘 연결",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            // 제목을 가운데에 두기 위한 빈 자리
            Spacer(Modifier.width(64.dp))
        }

        // 알람 시각에 스캔할 수 없는 이유
        val problem = alarmProblem
        if (problem != null) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${problem.message()} 이대로면 태그 없이 버튼으로 끄는 기본 알람으로 울려요.",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    if (problem != BeaconProblem.NOT_SUPPORTED) {
                        TextButton(onClick = { fixProblem(problem) }) { Text(problem.fixLabel()) }
                    }
                }
            }
        }

        // 연결 확인
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("연결 확인", style = MaterialTheme.typography.titleMedium)
                when (val state = testState) {
                    TestState.Idle -> Unit
                    TestState.Scanning -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(end = 12.dp))
                        Text("찾는 중… (최대 ${AppConfig.BEACON_SCAN_TIMEOUT_MS / 1000}초)")
                    }
                    is TestState.Found -> Text(
                        "연결됨 · 신호 세기 ${state.rssi} dBm",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TestState.NotFound -> Text(
                        "비콘을 찾지 못했어요. 비콘 전원과 거리를 확인해 주세요.",
                        color = MaterialTheme.colorScheme.error,
                    )
                    TestState.Failed -> Text(
                        "스캔을 시작하지 못했어요. 블루투스를 껐다 켜고 다시 시도해 주세요.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = ::startTest,
                    enabled = canScanNow && testState != TestState.Scanning,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("연결 확인") }
            }
        }

        // 등록된 비콘 정보
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("등록된 비콘", style = MaterialTheme.typography.titleMedium)
                InfoRow("UUID", AppConfig.BEACON_UUID)
                InfoRow("Major", AppConfig.BEACON_MAJOR.toString())
                InfoRow("Minor", AppConfig.BEACON_MINOR.toString())
                InfoRow("MAC", AppConfig.BEACON_MAC)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(64.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 문제를 고치는 버튼 문구 */
fun BeaconProblem.fixLabel(): String = when (this) {
    BeaconProblem.NO_PERMISSION -> "권한 허용"
    BeaconProblem.NO_BACKGROUND_LOCATION -> "항상 허용으로 바꾸기"
    BeaconProblem.BLUETOOTH_OFF -> "블루투스 설정"
    BeaconProblem.LOCATION_OFF -> "위치 설정"
    BeaconProblem.NOT_SUPPORTED -> "앱 설정"
}

/** 문제를 고칠 수 있는 설정 화면. 권한 문제는 앱 설정으로 보낸다 */
fun BeaconProblem.settingsIntent(context: Context): Intent = when (this) {
    BeaconProblem.BLUETOOTH_OFF -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
    BeaconProblem.LOCATION_OFF -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    else -> Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
}
