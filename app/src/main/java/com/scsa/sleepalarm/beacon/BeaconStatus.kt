package com.scsa.sleepalarm.beacon

import com.scsa.sleepalarm.core.ZoneState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import java.time.Instant

data class BeaconStatus(
    val scan: BeaconScanState = BeaconScanState.Searching,
    val zone: ZoneState = ZoneState.UNKNOWN,
)

/**
 * 스캔 결과와 1초 타이머로 존을 판정한다. 홈 화면과 BedtimeService가 함께 쓴다.
 * 메인 스레드에서 수집한다(스캔 콜백과 타이머가 같은 스레드에서 ZoneTracker를 다룸).
 * 수집을 멈추면 스캔도 멈춘다.
 */
fun BeaconScanner.statusFlow(): Flow<BeaconStatus> = channelFlow {
    val tracker = ZoneTracker(startedAt = Instant.now())
    var scan: BeaconScanState = BeaconScanState.Searching

    fun publish() {
        val canScan = scan is BeaconScanState.Searching || scan is BeaconScanState.Found
        trySend(BeaconStatus(scan, if (canScan) tracker.state else ZoneState.UNKNOWN))
    }

    // 신호가 없을 때도 OUTSIDE 판정이 되도록 시간을 흘려 준다
    launch {
        while (true) {
            delay(1_000)
            tracker.onTick(Instant.now())
            publish()
        }
    }

    scan().collect { result ->
        scan = result
        if (result is BeaconScanState.Found) tracker.onReading(result.rssi, result.at)
        publish()
    }
}
