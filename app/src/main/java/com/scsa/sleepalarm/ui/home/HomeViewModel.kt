package com.scsa.sleepalarm.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scsa.sleepalarm.beacon.BeaconScanState
import com.scsa.sleepalarm.beacon.BeaconScanner
import com.scsa.sleepalarm.beacon.ZoneTracker
import com.scsa.sleepalarm.core.ZoneState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

data class BeaconUi(
    val scan: BeaconScanState = BeaconScanState.Searching,
    val zone: ZoneState = ZoneState.UNKNOWN,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = BeaconScanner(app)
    private val retryCount = MutableStateFlow(0)

    /**
     * 홈이 보일 때만 스캔한다(A4에서 서비스로 옮김).
     * 화면을 잠깐 벗어났다 돌아오는 경우 스캔을 재시작하지 않도록 5초간 유지한다.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val beacon: StateFlow<BeaconUi> = retryCount
        .flatMapLatest { scanWithZone() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BeaconUi())

    fun retry() {
        retryCount.update { it + 1 }
    }

    /** 스캔 결과와 1초 타이머로 존을 판정한다. 모두 메인 스레드에서 실행된다. */
    private fun scanWithZone(): Flow<BeaconUi> = channelFlow {
        val tracker = ZoneTracker(startedAt = Instant.now())
        var scan: BeaconScanState = BeaconScanState.Searching

        fun publish() {
            val canScan = scan is BeaconScanState.Searching || scan is BeaconScanState.Found
            trySend(BeaconUi(scan, if (canScan) tracker.state else ZoneState.UNKNOWN))
        }

        // 신호가 없을 때도 OUTSIDE 판정이 되도록 시간을 흘려 준다
        launch {
            while (true) {
                delay(1_000)
                tracker.onTick(Instant.now())
                publish()
            }
        }

        scanner.scan().collect { result ->
            scan = result
            if (result is BeaconScanState.Found) tracker.onReading(result.rssi, result.at)
            publish()
        }
    }
}
