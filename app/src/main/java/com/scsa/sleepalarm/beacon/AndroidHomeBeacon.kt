package com.scsa.sleepalarm.beacon

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.BeaconProblem
import com.scsa.sleepalarm.core.HomeBeacon
import com.scsa.sleepalarm.core.HomeCheck
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 알람 시각에 비콘을 한 번 스캔해서 집에 있는지 확인한다(PRD F11). 상시 스캔은 하지 않는다.
 * 화면이 꺼져도 결과가 오도록 ScanFilter(제조사 데이터 + MAC)를 건다.
 */
class AndroidHomeBeacon(context: Context) : HomeBeacon {

    private val appContext = context.applicationContext

    override fun problem(): BeaconProblem? = appContext.beaconProblem(background = true)

    override suspend fun check(): HomeCheck {
        problem()?.let {
            Log.w(AppConfig.LOG_TAG, "집 확인 불가: $it")
            return HomeCheck.UNKNOWN
        }
        val scanner = appContext.bluetoothScanner() ?: return HomeCheck.UNKNOWN
        val result = withTimeoutOrNull(AppConfig.BEACON_SCAN_TIMEOUT_MS) { scanUntilFound(appContext, scanner) }
        Log.d(AppConfig.LOG_TAG, "집 확인 결과: ${result ?: "시간 안에 못 찾음"}")
        return when (result) {
            null -> HomeCheck.AWAY
            is BeaconScanResult.Found -> HomeCheck.HOME
            BeaconScanResult.Failed -> HomeCheck.UNKNOWN
        }
    }
}

sealed interface BeaconScanResult {
    data class Found(val rssi: Int) : BeaconScanResult
    data object Failed : BeaconScanResult
}

/**
 * 대상 비콘이 처음 잡힐 때까지 스캔한다. 끝나거나 취소되면 스캔을 멈춘다.
 * 시간 제한은 호출하는 쪽이 withTimeoutOrNull로 건다. 비콘 연결 화면(B9)에서도 쓴다.
 */
suspend fun scanUntilFound(context: Context, scanner: BluetoothLeScanner): BeaconScanResult {
    var callback: ScanCallback? = null
    try {
        return suspendCancellableCoroutine { cont ->
            val cb = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val data = result.scanRecord?.getManufacturerSpecificData(IBeaconParser.APPLE_COMPANY_ID)
                    if (IBeaconParser.parseTarget(data) != null && cont.isActive) {
                        cont.resume(BeaconScanResult.Found(result.rssi))
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    Log.w(AppConfig.LOG_TAG, "비콘 스캔 실패: $errorCode")
                    if (cont.isActive) cont.resume(BeaconScanResult.Failed)
                }
            }
            callback = cb
            if (!startScan(context, scanner, cb) && cont.isActive) cont.resume(BeaconScanResult.Failed)
        }
    } finally {
        callback?.let { stopScan(context, scanner, it) }
    }
}

/** 스캔할 수 없는 이유. [background]면 위치 '항상 허용'까지 확인한다. 스캔할 수 있으면 null */
fun Context.beaconProblem(background: Boolean): BeaconProblem? = when {
    getSystemService(BluetoothManager::class.java)?.adapter == null -> BeaconProblem.NOT_SUPPORTED
    !isGranted(Manifest.permission.BLUETOOTH_SCAN) || !isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ->
        BeaconProblem.NO_PERMISSION
    background && !isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) -> BeaconProblem.NO_BACKGROUND_LOCATION
    !isBluetoothOn() -> BeaconProblem.BLUETOOTH_OFF
    !isLocationOn() -> BeaconProblem.LOCATION_OFF
    else -> null
}

fun Context.isBluetoothOn(): Boolean =
    getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

fun Context.isLocationOn(): Boolean =
    getSystemService(LocationManager::class.java)?.isLocationEnabled == true

fun Context.bluetoothScanner(): BluetoothLeScanner? =
    getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner

private fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun hasScanPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
        PackageManager.PERMISSION_GRANTED

private fun startScan(context: Context, scanner: BluetoothLeScanner, callback: ScanCallback): Boolean {
    if (!hasScanPermission(context)) return false
    return try {
        // 같은 값을 방송하는 다른 비콘이 있어 MAC까지 함께 거른다(모든 조건 AND)
        val filter = ScanFilter.Builder()
            .setDeviceAddress(AppConfig.BEACON_MAC)
            .setManufacturerData(
                IBeaconParser.APPLE_COMPANY_ID,
                IBeaconParser.filterData(),
                IBeaconParser.filterMask(),
            )
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(listOf(filter), settings, callback)
        Log.d(AppConfig.LOG_TAG, "비콘 스캔 시작")
        true
    } catch (e: SecurityException) {
        Log.w(AppConfig.LOG_TAG, "비콘 스캔 권한 없음", e)
        false
    } catch (e: IllegalStateException) {
        // 블루투스가 꺼지는 중이면 발생할 수 있다
        Log.w(AppConfig.LOG_TAG, "비콘 스캔 시작 실패", e)
        false
    }
}

private fun stopScan(context: Context, scanner: BluetoothLeScanner, callback: ScanCallback) {
    if (!hasScanPermission(context)) return
    try {
        scanner.stopScan(callback)
        Log.d(AppConfig.LOG_TAG, "비콘 스캔 중지")
    } catch (e: SecurityException) {
        Log.w(AppConfig.LOG_TAG, "비콘 스캔 중지 실패", e)
    } catch (e: IllegalStateException) {
        // 스캔 중에 블루투스를 끄면 발생할 수 있다
        Log.w(AppConfig.LOG_TAG, "비콘 스캔 중지 실패", e)
    }
}
