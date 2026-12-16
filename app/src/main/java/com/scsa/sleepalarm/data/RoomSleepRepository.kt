package com.scsa.sleepalarm.data

import androidx.room.withTransaction
import com.scsa.sleepalarm.core.SleepRecord
import com.scsa.sleepalarm.core.SleepRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId

class RoomSleepRepository(private val db: AppDatabase) : SleepRepository {

    private val dao = db.sleepDao()

    override suspend fun startSleep(at: Instant) {
        db.withTransaction {
            // 취침 시각은 침대 태그를 마지막으로 찍은 시각이다. 진행 중이면 시작 시각만 바꾼다
            val current = dao.inProgress()
            if (current != null) {
                dao.upsert(current.copy(startedAt = at.toEpochMilli()))
            } else {
                dao.insert(SleepRecordEntity(0, at.toEpochMilli(), wokeAt = null, alarmId = null, manual = false))
            }
        }
    }

    override suspend fun cancelSleep() = dao.deleteInProgress()

    override suspend fun finish(wokeAt: Instant, alarmId: Long?) {
        db.withTransaction {
            val current = dao.inProgress()
            if (current != null) {
                dao.upsert(current.copy(wokeAt = wokeAt.toEpochMilli(), alarmId = alarmId))
            } else {
                // 기상 시각은 그날 처음 끈 알람의 시각이다. 7시에 끈 뒤 8시 알람을 끄면 저장하지 않는다
                val lastWokeAt = dao.latestFinished()?.wokeAt?.let(Instant::ofEpochMilli)
                if (wokeOnSameDay(lastWokeAt, wokeAt, ZoneId.systemDefault())) return@withTransaction
                dao.insert(SleepRecordEntity(0, startedAt = null, wokeAt.toEpochMilli(), alarmId, manual = false))
            }
        }
    }

    override suspend fun saveManual(record: SleepRecord): Long {
        val entity = record.toEntity().copy(manual = true)
        return if (record.id == 0L) {
            dao.insert(entity)
        } else {
            dao.upsert(entity)
            record.id
        }
    }

    override suspend fun delete(id: Long) = dao.delete(id)

    override fun history(): Flow<List<SleepRecord>> = dao.history().map { list -> list.map { it.toModel() } }
}

/** [lastWokeAt]이 [wokeAt]과 같은 날([zone] 기준)이면 true. 그날 이미 일어난 기록이 있다는 뜻 */
internal fun wokeOnSameDay(lastWokeAt: Instant?, wokeAt: Instant, zone: ZoneId): Boolean =
    lastWokeAt != null && lastWokeAt.atZone(zone).toLocalDate() == wokeAt.atZone(zone).toLocalDate()

private fun SleepRecordEntity.toModel() = SleepRecord(
    id = id,
    startedAt = startedAt?.let(Instant::ofEpochMilli),
    wokeAt = wokeAt?.let(Instant::ofEpochMilli),
    alarmId = alarmId,
    manual = manual,
)

private fun SleepRecord.toEntity() = SleepRecordEntity(
    id = id,
    startedAt = startedAt?.toEpochMilli(),
    wokeAt = wokeAt?.toEpochMilli(),
    alarmId = alarmId,
    manual = manual,
)
