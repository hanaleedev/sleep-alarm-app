package com.scsa.sleepalarm.data

import androidx.room.withTransaction
import com.scsa.sleepalarm.core.SleepRecord
import com.scsa.sleepalarm.core.SleepRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

class RoomSleepRepository(private val db: AppDatabase) : SleepRepository {

    private val dao = db.sleepDao()

    override suspend fun startSleep(at: Instant) {
        db.withTransaction {
            // 이미 진행 중이면 취침 시각을 바꾸지 않는다
            if (dao.inProgress() == null) {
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
