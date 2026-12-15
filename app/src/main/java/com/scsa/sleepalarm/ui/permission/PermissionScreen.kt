package com.scsa.sleepalarm.ui.permission

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

/** 첫 실행 때 요청하는 런타임 권한 */
fun requiredPermissions(): List<String> = buildList {
    add(Manifest.permission.BLUETOOTH_SCAN)
    // FINE은 COARSE와 함께 요청해야 한다
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}

fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

fun Context.allPermissionsGranted(): Boolean = requiredPermissions().all { isGranted(it) }

private data class PermissionItem(val permissions: List<String>, val title: String, val reason: String)

private val permissionItems = buildList {
    add(PermissionItem(listOf(Manifest.permission.BLUETOOTH_SCAN), "근처 기기", "침대 옆 비콘을 찾는 데 필요합니다."))
    add(
        PermissionItem(
            listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            "정확한 위치",
            "Android에서 비콘 신호를 받으려면 위치 권한이 필요합니다. 위치를 저장하지 않습니다.",
        )
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(PermissionItem(listOf(Manifest.permission.POST_NOTIFICATIONS), "알림", "취침 경고와 알람을 알리는 데 필요합니다."))
    }
}

@Composable
fun PermissionScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // 값이 바뀌면 화면을 다시 계산하기 위한 신호 (권한 결과, 설정에서 돌아옴)
    var refresh by remember { mutableIntStateOf(0) }
    var requestedOnce by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        requestedOnce = true
        refresh++
    }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }

    // refresh가 바뀔 때마다 권한과 기기 상태를 다시 확인한다
    key(refresh) {
    val allGranted = context.allPermissionsGranted()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("권한 설정", style = MaterialTheme.typography.headlineMedium)
        Text("수면 감시와 알람을 위해 아래 권한과 기능이 필요합니다.")

        permissionItems.forEach { item ->
            StatusCard(
                title = item.title,
                reason = item.reason,
                ok = item.permissions.all { context.isGranted(it) },
            )
        }

        Text("기기 기능", style = MaterialTheme.typography.titleMedium)
        StatusCard(
            title = "블루투스",
            reason = "비콘 감지에 필요합니다.",
            ok = context.isBluetoothOn(),
            actionLabel = "블루투스 설정",
            onAction = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        )
        StatusCard(
            title = "위치",
            reason = "위치 기능이 꺼져 있으면 비콘이 검색되지 않습니다.",
            ok = context.isLocationOn(),
            actionLabel = "위치 설정",
            onAction = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        )
        StatusCard(
            title = "NFC",
            reason = if (NfcAdapter.getDefaultAdapter(context) == null) "이 기기는 NFC를 지원하지 않습니다."
            else "취침 시작과 알람 해제에 필요합니다.",
            ok = NfcAdapter.getDefaultAdapter(context)?.isEnabled == true,
            actionLabel = "NFC 설정",
            onAction = { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
        )

        if (!allGranted) {
            Button(
                onClick = { launcher.launch(requiredPermissions().toTypedArray()) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("권한 허용하기") }
        }
        if (!allGranted && requestedOnce) {
            Text(
                "거부한 권한은 앱 설정에서 직접 허용해야 할 수 있습니다.",
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(
                onClick = { context.openAppSettings() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("앱 설정 열기") }
        }
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
            enabled = allGranted,
        ) { Text("시작하기") }
        if (!allGranted) {
            TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text("나중에 설정하기")
            }
        }
    }
    }
}

@Composable
private fun StatusCard(
    title: String,
    reason: String,
    ok: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    if (ok) "켜짐/허용됨" else "필요",
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            Text(reason, style = MaterialTheme.typography.bodyMedium)
            if (!ok && actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

fun Context.isBluetoothOn(): Boolean =
    getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

fun Context.isLocationOn(): Boolean =
    getSystemService(LocationManager::class.java)?.isLocationEnabled == true

fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    )
}
