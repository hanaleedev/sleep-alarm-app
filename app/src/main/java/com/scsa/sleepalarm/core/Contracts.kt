package com.scsa.sleepalarm.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.DayOfWeek
import java.time.Instant

// 이름과 시그니처는 CLAUDE.md와 같게 유지한다. 바꿀 때는 A와 B가 합의한다.

data class NfcTag(
    val id: String,                // 태그에 쓴 UUID
    val type: TagType,
    val alias: String,             // 별칭. 예: "화장실 변기"
    val createdAt: Instant,
)

data class Alarm(
    val id: Long,                  // 새 알람은 0
    val hour: Int,                 // 0~23, 기기 시간대 기준
    val minute: Int,
    val days: Set<DayOfWeek>,      // 비어 있으면 1회 알람
    val label: String,
    val enabled: Boolean,
    val soundUri: String?,         // null이면 기본 알람음
    val tagIds: Set<String>,       // 해제할 기상 태그. 비어 있으면 끄기 버튼으로 끄는 기본 알람
)

data class SleepRecord(
    val id: Long,
    val startedAt: Instant?,       // 침대 태그. 없으면 null
    val wokeAt: Instant?,          // 진행 중이면 null
    val alarmId: Long?,
    val manual: Boolean,
)

/** SharedPreferences에 저장되어 앱이 종료돼도 유지된다. */
interface SleepStateStore {
    val state: StateFlow<SleepState>
    fun set(state: SleepState)
}

/** A 구현. */
interface TagRepository {
    fun tags(): Flow<List<NfcTag>>
    suspend fun find(id: String): NfcTag?
    /** BED면 기존 침대 태그를 대체한다. */
    suspend fun register(tag: NfcTag)
    suspend fun rename(id: String, alias: String)
    /** 알람에서 빼고, 태그가 0개가 된 알람은 끈다. */
    suspend fun delete(id: String)
}

/** A 구현, B가 호출. */
interface AlarmRepository {
    /** 하루 중 시각 순 */
    fun alarms(): Flow<List<Alarm>>
    suspend fun get(id: Long): Alarm?
    suspend fun save(alarm: Alarm): Long
    suspend fun setEnabled(id: Long, enabled: Boolean)
    suspend fun delete(id: Long)
}

/** A 구현, B가 호출. */
interface SleepRepository {
    /** 진행 중 기록이 있으면 취침 시각만 [at]으로 바꾼다(침대 태그를 마지막으로 찍은 시각) */
    suspend fun startSleep(at: Instant)
    /** 진행 중 기록 삭제 */
    suspend fun cancelSleep()
    /** 진행 중 기록 완료. 없으면 startedAt 없이 새로 만든다. 단, 같은 날 이미 알람으로 일어난 기록이 있으면 아무것도 하지 않는다 */
    suspend fun finish(wokeAt: Instant, alarmId: Long?)
    suspend fun saveManual(record: SleepRecord): Long
    suspend fun delete(id: Long)
    /** 최신순 */
    fun history(): Flow<List<SleepRecord>>
}

/** B 구현. */
interface AlarmScheduler {
    /** 켜진 알람의 다음 시각을 모두 다시 예약 */
    suspend fun rescheduleAll()
}

/** 알람 시각의 집 확인 결과(PRD F11). HOME일 때만 울린다. */
enum class HomeCheck { HOME, AWAY, UNKNOWN }

/** 비콘을 스캔할 수 없는 이유. 이 상태에서는 UNKNOWN이라 기본 알람(끄기 버튼)으로 울린다. */
enum class BeaconProblem { NOT_SUPPORTED, NOT_REGISTERED, NO_PERMISSION, NO_BACKGROUND_LOCATION, BLUETOOTH_OFF, LOCATION_OFF }

/**
 * 등록한 집 비콘. MAC은 필수(대문자, `AA:BB:CC:DD:EE:FF`).
 * UUID·Major·Minor는 선택이며, 넣으면 iBeacon 값까지 맞아야 인정한다. Major·Minor는 UUID가 있을 때만 쓴다.
 */
data class BeaconConfig(
    val mac: String,
    val uuid: String? = null,      // 소문자 8-4-4-4-12
    val major: Int? = null,        // 0~65535
    val minor: Int? = null,        // 0~65535
)

/** B 구현. 집 안 비콘으로 집에 있는지 확인한다. 비콘이 안 잡히면 기본 알람으로 울린다. */
interface HomeBeacon {
    /** 등록한 비콘. 없으면 null (SharedPreferences) */
    val beacon: StateFlow<BeaconConfig?>
    fun register(config: BeaconConfig)
    fun unregister()
    /** 알람 시각(백그라운드)에 스캔할 수 없는 이유. 스캔할 수 있으면 null */
    fun problem(): BeaconProblem?
    /** 최대 BEACON_SCAN_TIMEOUT_MS 스캔한다. 잡히면 즉시 HOME */
    suspend fun check(): HomeCheck
}
