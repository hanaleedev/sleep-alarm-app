package com.scsa.sleepalarm.ui.permission

import com.scsa.sleepalarm.ui.theme.BbeonTheme
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import com.scsa.sleepalarm.ui.theme.BbeonCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.scsa.sleepalarm.R
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.scsa.sleepalarm.ui.SubScreenHeader

/** 팝업으로 요청하는 런타임 권한. 백그라운드 위치는 이것들을 허용한 뒤 따로 요청한다 */
fun requiredPermissions(): List<String> = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
    add(Manifest.permission.BLUETOOTH_SCAN)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
}

fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

fun Context.allPermissionsGranted(): Boolean = requiredPermissions().all { isGranted(it) }

private const val PREFS_NAME = "permission"
private const val KEY_INTRO_DONE = "intro_done"

/** 맨 처음 실행 때의 권한 안내를 이미 거쳤는지 */
fun Context.permissionIntroDone(): Boolean =
    getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_INTRO_DONE, false)

private fun Context.markPermissionIntroDone() {
    getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_INTRO_DONE, true).apply()
}

/**
 * 맨 처음 안내에서 요청하는 권한. 화면의 불렛과 팝업이 이 순서대로 나온다.
 * 한 번에 요청하면 팝업 순서를 기기가 정하므로 하나씩 차례로 요청한다.
 */
private class IntroStep(val label: String, val permissions: Array<String>)

private val introSteps = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(IntroStep("알림", arrayOf(Manifest.permission.POST_NOTIFICATIONS)))
    }
    add(IntroStep("근처 기기", arrayOf(Manifest.permission.BLUETOOTH_SCAN)))
    add(
        IntroStep(
            "위치 (항상 허용)",
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    )
}

/**
 * 맨 처음 실행 때 한 번 보여 주는 권한 안내.
 * 버튼을 누르면 불렛 순서대로 시스템 권한 팝업이 하나씩 뜨고, 위치를 허용했으면 이어서 '항상 허용'을 요청한다.
 * 거부해도 앱은 계속 쓸 수 있다(알람 목록·비콘 화면에서 다시 안내).
 */
@Composable
fun PermissionIntroScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // 지금 요청할 단계(introSteps의 위치). -1이면 아직 버튼을 안 눌렀다
    var step by remember { mutableIntStateOf(-1) }
    // '항상 허용'은 설정 화면에서만 고를 수 있어서, 넘어가기 전에 무엇을 누를지 알려 준다
    var showBackgroundGuide by remember { mutableStateOf(false) }

    fun finish() {
        context.markPermissionIntroDone()
        onDone()
    }

    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        finish()
    }
    // 한 단계의 결과가 오면(허용·거부 모두) 다음 단계로 넘어간다
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        step++
    }

    LaunchedEffect(step) {
        when {
            step < 0 -> Unit
            step < introSteps.size -> launcher.launch(introSteps[step].permissions)
            else -> {
                // 위치를 허용했을 때만 '항상 허용'을 이어서 요청할 수 있다
                val needBackground = context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION) &&
                    !context.isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                if (needBackground) showBackgroundGuide = true else finish()
            }
        }
    }

    if (showBackgroundGuide) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("위치를 '항상 허용'으로 바꿔 주세요") },
            text = { Text("다음 화면에서 '항상 허용'을 눌러 주세요.") },
            confirmButton = {
                TextButton(onClick = {
                    showBackgroundGuide = false
                    backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }) { Text("확인") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBackgroundGuide = false
                    finish()
                }) { Text("나중에") }
            },
        )
    }

    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Text("원활한 앱 사용을 위해\n권한 허용이 필요해요.", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        introSteps.forEach { Text("• ${it.label}", style = MaterialTheme.typography.titleMedium) }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { step = 0 },
            enabled = step < 0,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("권한 허용하기") }
    }
}

/** 설정 탭의 "권한 설정"에서 여는 상태 화면 */
@Composable
fun PermissionScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    // 값이 바뀌면 화면을 다시 계산하기 위한 신호 (권한 결과, 설정에서 돌아옴)
    var refresh by remember { mutableIntStateOf(0) }

    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh++
    }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }

    // refresh가 바뀔 때마다 권한을 다시 확인한다
    key(refresh) {
    val fineGranted = context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION)
    val backgroundGranted = context.isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SubScreenHeader("권한", onBack)

        // 미허용을 누르면 시스템 설정으로 보낸다. 팝업은 두 번 거부하면 더 뜨지 않기 때문이다
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            StatusCard(
                title = "알림",
                ok = context.isGranted(Manifest.permission.POST_NOTIFICATIONS),
                hint = "알림을 허용해 주세요.",
                onAction = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                },
            )
        }
        StatusCard(
            title = "근처 기기",
            ok = context.isGranted(Manifest.permission.BLUETOOTH_SCAN),
            hint = "근처 기기를 허용해 주세요.",
            onAction = { context.openAppSettings() },
        )
        // 위치는 '항상 허용'이어야 허용으로 본다.
        // 일반 위치가 허용돼 있으면 위치 권한 화면으로 바로 가고, 아니면 앱 설정을 연다
        StatusCard(
            title = "위치 항상 허용",
            ok = backgroundGranted,
            hint = "위치를 '항상 허용'으로 바꿔 주세요.",
            onAction = {
                if (fineGranted) {
                    backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                } else {
                    context.openAppSettings()
                }
            },
        )
    }
    }
}

/** 미등록·미허용 표시색. 경고 카드와 같은 주황 */
val WarningYellow: Color
    @Composable get() = BbeonTheme.colors.warning

/** 노란 경고 세모와 글자("미등록", "미허용") */
@Composable
fun WarningBadge(text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = WarningYellow,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text,
            color = WarningYellow,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun StatusCard(
    title: String,
    ok: Boolean,
    hint: String,
    onAction: () -> Unit,
) {
    BbeonCard(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                // 허용이 안 됐으면 무엇을 해야 하는지 작게 알려 준다
                if (!ok) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            // 허용이면 글자만 두고, 미허용이면 눌러서 설정으로 갈 수 있다
            if (ok) {
                Text("허용", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            } else {
                WarningBadge(
                    "미허용",
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
}

fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    )
}
