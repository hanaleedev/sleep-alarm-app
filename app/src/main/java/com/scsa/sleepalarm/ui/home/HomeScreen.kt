package com.scsa.sleepalarm.ui.home

import android.bluetooth.le.ScanCallback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.scsa.sleepalarm.beacon.BeaconScanState
import com.scsa.sleepalarm.beacon.BeaconStatus
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.ZoneState
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 홈 화면. A6에서 취침 취소, 기록 보기를 채운다. */
@Composable
fun HomeScreen(
    state: SleepState,
    permissionsOk: Boolean,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel(),
) {
    val beacon by viewModel.beacon.collectAsStateWithLifecycle()
    val watchError by viewModel.watchError.collectAsStateWithLifecycle()

    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("수면 알람", style = MaterialTheme.typography.headlineMedium)
        Text("현재 상태: ${state.label()}", style = MaterialTheme.typography.titleLarge)
        when (state) {
            SleepState.IDLE -> Button(onClick = viewModel::startWatch, modifier = Modifier.fillMaxWidth()) {
                Text("감시 시작")
            }
            SleepState.BEDTIME_WATCH -> OutlinedButton(onClick = viewModel::stopWatch, modifier = Modifier.fillMaxWidth()) {
                Text("감시 중지")
            }
            else -> Unit
        }
        watchError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        BeaconCard(ui = beacon, onRetry = viewModel::retry)
        if (!permissionsOk) {
            Text("필요한 권한이 허용되지 않아 비콘 감지와 알림이 동작하지 않습니다.", color = MaterialTheme.colorScheme.error)
        }
        OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
            Text("권한 및 기기 설정 확인")
        }
    }
}

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

@Composable
private fun BeaconCard(ui: BeaconStatus, onRetry: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("침대 비콘", style = MaterialTheme.typography.titleMedium)
            when (val beacon = ui.scan) {
                BeaconScanState.Searching -> {
                    ZoneText(ui.zone)
                    Text("검색 중…")
                }

                is BeaconScanState.Found -> {
                    ZoneText(ui.zone)
                    Text("마지막 신호  ${beacon.rssi} dBm", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Major ${beacon.beacon.major} · Minor ${beacon.beacon.minor} · TxPower ${beacon.beacon.txPower} dBm",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text("마지막 감지 ${timeFormatter.format(beacon.at)}", style = MaterialTheme.typography.bodyMedium)
                }

                is BeaconScanState.Unavailable -> {
                    Text(beacon.reason, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetry) { Text("다시 검색") }
                }

                is BeaconScanState.Failed -> {
                    Text(scanErrorMessage(beacon.errorCode), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetry) { Text("다시 검색") }
                }
            }
        }
    }
}

@Composable
private fun ZoneText(zone: ZoneState) {
    val (text, color) = when (zone) {
        ZoneState.INSIDE -> "침대 근처" to MaterialTheme.colorScheme.primary
        ZoneState.OUTSIDE -> "침대에서 벗어남" to MaterialTheme.colorScheme.onSurfaceVariant
        ZoneState.UNKNOWN -> "판정 중" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, style = MaterialTheme.typography.headlineSmall, color = color)
}

private fun scanErrorMessage(code: Int): String = when (code) {
    ScanCallback.SCAN_FAILED_SCANNING_TOO_FREQUENTLY ->
        "검색을 너무 자주 시작했습니다. 30초쯤 뒤에 다시 검색하세요."
    else -> "비콘 검색을 시작하지 못했습니다. (오류 $code)"
}

fun SleepState.label(): String = when (this) {
    SleepState.IDLE -> "대기"
    SleepState.BEDTIME_WATCH -> "취침 감시 중"
    SleepState.SLEEPING -> "수면 중"
    SleepState.RINGING -> "알람 울림"
}
