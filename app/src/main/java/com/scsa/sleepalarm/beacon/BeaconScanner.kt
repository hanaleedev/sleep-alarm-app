package com.scsa.sleepalarm.beacon

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.ui.permission.isBluetoothOn
import com.scsa.sleepalarm.ui.permission.isGranted
import com.scsa.sleepalarm.ui.permission.isLocationOn
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.Instant

sealed interface BeaconScanState {
    /** 스캔은 시작했지만 아직 대상 비콘을 못 찾음 */
    data object Searching : BeaconScanState

    data class Found(val beacon: IBeacon, val rssi: Int, val at: Instant) : BeaconScanState

    /** 권한, 블루투스, 위치 문제로 스캔하지 못함 */
    data class Unavailable(val reason: String) : BeaconScanState

    /** 시스템이 스캔 시작을 거부함 (ScanCallback.SCAN_FAILED_*) */
    data class Failed(val errorCode: Int) : BeaconScanState
}

/** 대상 UUID의 iBeacon만 스캔한다. 수집을 멈추면 스캔도 멈춘다. */
class BeaconScanner(context: Context) {

    private val context = context.applicationContext

    private fun adapter(): BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    /** 스캔할 수 없는 이유. 스캔할 수 있으면 null */
    fun unavailableReason(): String? = when {
        adapter() == null -> "이 기기는 블루투스를 지원하지 않습니다."
        !context.isGranted(Manifest.permission.BLUETOOTH_SCAN) -> "근처 기기 권한이 필요합니다."
        !context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION) -> "정확한 위치 권한이 필요합니다."
        !context.isBluetoothOn() -> "블루투스가 꺼져 있습니다."
        !context.isLocationOn() -> "위치 기능이 꺼져 있습니다."
        else -> null
    }

    fun scan(): Flow<BeaconScanState> = callbackFlow {
        val reason = unavailableReason()
        val scanner = adapter()?.bluetoothLeScanner
        if (reason != null || scanner == null) {
            send(BeaconScanState.Unavailable(reason ?: "블루투스가 꺼져 있습니다."))
            close()
            return@callbackFlow
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val data = result.scanRecord?.getManufacturerSpecificData(IBeaconParser.APPLE_COMPANY_ID)
                val beacon = IBeaconParser.parseTarget(data) ?: return
                trySend(BeaconScanState.Found(beacon, result.rssi, Instant.now()))
            }

            override fun onScanFailed(errorCode: Int) {
                Log.w(AppConfig.LOG_TAG, "비콘 스캔 실패: $errorCode")
                trySend(BeaconScanState.Failed(errorCode))
                close()
            }
        }

        send(BeaconScanState.Searching)
        if (!startScan(scanner, callback)) {
            send(BeaconScanState.Unavailable("근처 기기 권한이 필요합니다."))
            close()
            return@callbackFlow
        }
        Log.d(AppConfig.LOG_TAG, "비콘 스캔 시작")

        awaitClose {
            stopScan(scanner, callback)
            Log.d(AppConfig.LOG_TAG, "비콘 스캔 중지")
        }
    }

    private fun hasScanPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED

    private fun startScan(scanner: BluetoothLeScanner, callback: ScanCallback): Boolean {
        if (!hasScanPermission()) return false
        return try {
            // 화면이 꺼져도 결과가 오도록 필터를 반드시 넣는다.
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
            true
        } catch (e: SecurityException) {
            Log.w(AppConfig.LOG_TAG, "비콘 스캔 권한 없음", e)
            false
        }
    }

    private fun stopScan(scanner: BluetoothLeScanner, callback: ScanCallback) {
        if (!hasScanPermission()) return
        try {
            scanner.stopScan(callback)
        } catch (e: SecurityException) {
            Log.w(AppConfig.LOG_TAG, "비콘 스캔 중지 실패", e)
        } catch (e: IllegalStateException) {
            // 스캔 중에 블루투스를 끄면 발생할 수 있다
            Log.w(AppConfig.LOG_TAG, "비콘 스캔 중지 실패", e)
        }
    }
}
