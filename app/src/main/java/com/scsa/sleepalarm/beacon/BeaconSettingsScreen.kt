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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.scsa.sleepalarm.core.BeaconConfig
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
import com.scsa.sleepalarm.ui.SubScreenHeader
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
 * 비콘 등록·수정·삭제, 연결 확인(지금 잡히는지), 스캔할 수 없는 이유를 보여 준다.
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
    val registered by homeBeacon.beacon.collectAsState()
    var editing by remember { mutableStateOf(false) }
    // 주변 비콘 목록에 없을 때 직접 입력
    var manual by remember { mutableStateOf(false) }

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
        val config = registered ?: return
        val scanner = context.bluetoothScanner()
        if (scanner == null) {
            testState = TestState.Failed
            return
        }
        testState = TestState.Scanning
        testJob = scope.launch {
            val result = withTimeoutOrNull(AppConfig.BEACON_SCAN_TIMEOUT_MS) { scanUntilFound(context, scanner, config) }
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
        SubScreenHeader("비콘 연결", onBack)

        // 알람 시각에 스캔할 수 없는 이유. 등록이 안 됐으면 아래 등록 칸이 보인다
        val problem = alarmProblem
        if (problem != null && problem != BeaconProblem.NOT_REGISTERED) {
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

        val current = registered
        if (current == null || editing) {
            val save = { config: BeaconConfig ->
                testJob?.cancel()
                homeBeacon.register(config)
                editing = false
                manual = false
                testState = TestState.Idle
                refresh()
            }
            if (manual) {
                BeaconForm(initial = current, onSave = save, onCancel = { manual = false })
            } else {
                NearbyBeaconPicker(
                    scanProblem = if (canScanNow) null else context.beaconProblem(background = false),
                    onFix = ::fixProblem,
                    onPick = { save(it.toConfig()) },
                    onManual = { manual = true },
                    onCancel = if (current != null) ({ editing = false }) else null,
                )
            }
            return@Column
        }

        // 등록된 비콘 정보
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("등록된 비콘", style = MaterialTheme.typography.titleMedium)
                InfoRow("MAC", current.mac)
                InfoRow("UUID", current.uuid ?: "-")
                InfoRow("Major", current.major?.toString() ?: "-")
                InfoRow("Minor", current.minor?.toString() ?: "-")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { editing = true }) { Text("수정") }
                    TextButton(onClick = {
                        testJob?.cancel()
                        homeBeacon.unregister()
                        testState = TestState.Idle
                        refresh()
                    }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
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

    }
}

/**
 * 주변 iBeacon을 검색해 목록에서 고른다. 화면에 들어오면 바로 검색한다.
 * 목록에 없으면 다시 검색하거나 직접 입력한다.
 */
@Composable
private fun NearbyBeaconPicker(
    scanProblem: BeaconProblem?,
    onFix: (BeaconProblem) -> Unit,
    onPick: (NearbyBeacon) -> Unit,
    onManual: () -> Unit,
    onCancel: (() -> Unit)?,
) {
    val context = LocalContext.current
    var nearby by remember { mutableStateOf(emptyList<NearbyBeacon>()) }
    var scanning by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }

    // 다시 검색(round)하거나 스캔할 수 있게 되면 새로 검색한다. 화면을 떠나면 취소되어 스캔이 멈춘다
    LaunchedEffect(round, scanProblem == null) {
        if (scanProblem != null) return@LaunchedEffect
        nearby = emptyList()
        failed = false
        val scanner = context.bluetoothScanner()
        if (scanner == null) {
            failed = true
            return@LaunchedEffect
        }
        scanning = true
        val result = withTimeoutOrNull(AppConfig.BEACON_SCAN_TIMEOUT_MS) {
            scanNearby(context, scanner) { found -> nearby = addNearby(nearby, found) }
        }
        scanning = false
        if (result == false) failed = true
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "주변 비콘",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            when {
                scanProblem != null -> Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("${scanProblem.message()} 비콘을 검색할 수 없어요.", color = MaterialTheme.colorScheme.error)
                    if (scanProblem != BeaconProblem.NOT_SUPPORTED) {
                        TextButton(onClick = { onFix(scanProblem) }) { Text(scanProblem.fixLabel()) }
                    }
                }
                failed -> Text(
                    "검색을 시작하지 못했어요. 블루투스를 껐다 켜고 다시 검색해 주세요.",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                scanning && nearby.isEmpty() -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                    Text("찾는 중…")
                }
                nearby.isEmpty() -> Text(
                    "주변에서 비콘을 찾지 못했어요.",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            nearby.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider()
                ListItem(
                    headlineContent = { Text(item.mac) },
                    supportingContent = {
                        Text("${item.beacon.uuid}\nMajor ${item.beacon.major} · Minor ${item.beacon.minor}")
                    },
                    trailingContent = { Text("${item.rssi} dBm") },
                    modifier = Modifier.clickable { onPick(item) },
                )
            }
            if (scanning && nearby.isNotEmpty()) {
                Text(
                    "계속 찾는 중…",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                if (onCancel != null) {
                    TextButton(onClick = onCancel) { Text("취소") }
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = onManual) { Text("직접 입력") }
                Button(
                    onClick = { round++ },
                    enabled = scanProblem == null && !scanning,
                ) { Text("다시 검색") }
            }
        }
    }
}

/** 비콘 등록·수정 칸. MAC은 필수, UUID·Major·Minor는 선택 */
@Composable
private fun BeaconForm(initial: BeaconConfig?, onSave: (BeaconConfig) -> Unit, onCancel: (() -> Unit)?) {
    var mac by remember { mutableStateOf(initial?.mac.orEmpty()) }
    var uuid by remember { mutableStateOf(initial?.uuid.orEmpty()) }
    var major by remember { mutableStateOf(initial?.major?.toString().orEmpty()) }
    var minor by remember { mutableStateOf(initial?.minor?.toString().orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (initial == null) "비콘 등록" else "비콘 수정", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = mac,
                onValueChange = { mac = it; error = null },
                label = { Text("MAC 주소 (필수)") },
                placeholder = { Text("AC:23:3F:5B:DE:33") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = uuid,
                onValueChange = { uuid = it; error = null },
                label = { Text("UUID (선택)") },
                placeholder = { Text("e2c56db5-dffb-48d2-b060-d0f5a71096e0") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = major,
                    onValueChange = { major = it; error = null },
                    label = { Text("Major (선택)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = minor,
                    onValueChange = { minor = it; error = null },
                    label = { Text("Minor (선택)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onCancel != null) {
                    TextButton(onClick = onCancel) { Text("취소") }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    when (val result = parseBeaconInput(mac, uuid, major, minor)) {
                        is BeaconInputResult.Ok -> onSave(result.config)
                        is BeaconInputResult.Error -> error = result.message
                    }
                }) { Text("등록") }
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
    BeaconProblem.NOT_REGISTERED -> "비콘 등록"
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
