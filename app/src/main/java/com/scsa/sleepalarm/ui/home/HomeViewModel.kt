package com.scsa.sleepalarm.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.beacon.BeaconScanner
import com.scsa.sleepalarm.beacon.BeaconStatus
import com.scsa.sleepalarm.beacon.BedtimeService
import com.scsa.sleepalarm.beacon.statusFlow
import com.scsa.sleepalarm.core.SleepState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val stateStore = (app as SleepAlarmApp).stateStore
    private val scanner = BeaconScanner(app)
    private val retryCount = MutableStateFlow(0)

    /**
     * 홈 표시용 스캔. 홈이 보일 때만 스캔한다(감시는 BedtimeService가 따로 한다).
     * 화면을 잠깐 벗어났다 돌아오는 경우 스캔을 재시작하지 않도록 5초간 유지한다.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val beacon: StateFlow<BeaconStatus> = retryCount
        .flatMapLatest { scanner.statusFlow() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BeaconStatus())

    private val _watchError = MutableStateFlow<String?>(null)
    val watchError: StateFlow<String?> = _watchError.asStateFlow()

    init {
        // 앱 프로세스가 종료돼 서비스는 사라졌는데 상태만 BEDTIME_WATCH로 남은 경우 다시 시작한다
        if (stateStore.state.value == SleepState.BEDTIME_WATCH && !BedtimeService.isRunning) {
            startWatch()
        }
    }

    fun retry() {
        retryCount.update { it + 1 }
    }

    fun startWatch() {
        val problem = BedtimeService.startProblem(getApplication())
        _watchError.value = problem
        if (problem == null) BedtimeService.start(getApplication())
    }

    /** 상태만 바꾸면 서비스가 보고 스스로 멈춘다. */
    fun stopWatch() {
        _watchError.value = null
        if (stateStore.state.value == SleepState.BEDTIME_WATCH) stateStore.set(SleepState.IDLE)
    }
}
