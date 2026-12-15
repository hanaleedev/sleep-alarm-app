package com.scsa.sleepalarm.core

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PrefsSleepStateStore(context: Context) : SleepStateStore {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    override val state: StateFlow<SleepState> = _state.asStateFlow()

    override fun set(state: SleepState) {
        Log.d(AppConfig.LOG_TAG, "SleepState: ${_state.value} -> $state")
        // 알람 수신 직후 프로세스가 죽어도 상태가 남도록 commit 사용
        prefs.edit().putString(KEY_STATE, state.name).commit()
        _state.value = state
    }

    private fun load(): SleepState {
        val saved = prefs.getString(KEY_STATE, null)
        return SleepState.entries.firstOrNull { it.name == saved } ?: SleepState.IDLE
    }

    private companion object {
        const val PREFS_NAME = "sleep_state"
        const val KEY_STATE = "state"
    }
}
