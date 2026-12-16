package com.scsa.sleepalarm.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

// A1(Room 구현) 전까지 쓰는 메모리 저장소. 앱을 종료하면 내용이 사라진다.

class FakeAlarmRepository : AlarmRepository {

    private val items = MutableStateFlow<List<Alarm>>(emptyList())
    private var nextId = 1L

    override fun alarms(): Flow<List<Alarm>> =
        items.map { list -> list.sortedWith(compareBy({ it.hour }, { it.minute }, { it.id })) }

    override suspend fun get(id: Long): Alarm? = items.value.firstOrNull { it.id == id }

    override suspend fun save(alarm: Alarm): Long {
        val id = if (alarm.id == 0L) nextId++ else alarm.id
        items.update { list -> list.filterNot { it.id == id } + alarm.copy(id = id) }
        return id
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        items.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
    }

    override suspend fun delete(id: Long) {
        items.update { list -> list.filterNot { it.id == id } }
    }

    /** 태그 삭제 시 FakeTagRepository가 호출한다. 태그가 0개가 된 알람은 끈다. */
    fun removeTag(tagId: String) {
        items.update { list ->
            list.map { alarm ->
                if (tagId !in alarm.tagIds) return@map alarm
                val left = alarm.tagIds - tagId
                alarm.copy(tagIds = left, enabled = alarm.enabled && left.isNotEmpty())
            }
        }
    }
}

class FakeTagRepository(private val alarms: FakeAlarmRepository) : TagRepository {

    // B가 알람 상세의 NFC 선택(B4)을 A3 없이 개발할 수 있도록 예시 태그를 넣어 둔다
    private val items = MutableStateFlow(
        listOf(
            NfcTag("fake-bed", TagType.BED, "침대 (예시)", Instant.EPOCH),
            NfcTag("fake-wake-1", TagType.WAKE, "화장실 (예시)", Instant.EPOCH),
            NfcTag("fake-wake-2", TagType.WAKE, "현관문 (예시)", Instant.EPOCH),
        )
    )

    override fun tags(): Flow<List<NfcTag>> = items

    override suspend fun find(id: String): NfcTag? = items.value.firstOrNull { it.id == id }

    override suspend fun register(tag: NfcTag) {
        items.update { list ->
            list.filterNot { it.id == tag.id || (tag.type == TagType.BED && it.type == TagType.BED) } + tag
        }
    }

    override suspend fun rename(id: String, alias: String) {
        items.update { list -> list.map { if (it.id == id) it.copy(alias = alias) else it } }
    }

    override suspend fun delete(id: String) {
        items.update { list -> list.filterNot { it.id == id } }
        alarms.removeTag(id)
    }
}

class FakeSleepRepository : SleepRepository {

    private val records = MutableStateFlow<List<SleepRecord>>(emptyList())
    private var nextId = 1L

    override suspend fun startSleep(at: Instant) {
        records.update { list ->
            if (list.any { it.isInProgress() }) list  // 이미 진행 중이면 취침 시각 유지
            else list + SleepRecord(nextId++, startedAt = at, wokeAt = null, alarmId = null, manual = false)
        }
    }

    override suspend fun cancelSleep() {
        records.update { list -> list.filterNot { it.isInProgress() } }
    }

    override suspend fun finish(wokeAt: Instant, alarmId: Long?) {
        records.update { list ->
            val current = list.firstOrNull { it.isInProgress() }
            if (current != null) {
                list.map { if (it.id == current.id) it.copy(wokeAt = wokeAt, alarmId = alarmId) else it }
            } else {
                list + SleepRecord(nextId++, startedAt = null, wokeAt = wokeAt, alarmId = alarmId, manual = false)
            }
        }
    }

    override suspend fun saveManual(record: SleepRecord): Long {
        val id = if (record.id == 0L) nextId++ else record.id
        records.update { list -> list.filterNot { it.id == id } + record.copy(id = id, manual = true) }
        return id
    }

    override suspend fun delete(id: Long) {
        records.update { list -> list.filterNot { it.id == id } }
    }

    override fun history(): Flow<List<SleepRecord>> =
        records.map { list -> list.sortedByDescending { it.wokeAt ?: it.startedAt } }

    private fun SleepRecord.isInProgress() = wokeAt == null
}
