package com.scsa.sleepalarm.data

import androidx.room.withTransaction
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.AlarmRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomAlarmRepository(private val db: AppDatabase) : AlarmRepository {

    private val dao = db.alarmDao()

    override fun alarms(): Flow<List<Alarm>> = dao.alarms().map { list -> list.map { it.toModel() } }

    override suspend fun get(id: Long): Alarm? = dao.get(id)?.toModel()

    override suspend fun save(alarm: Alarm): Long = db.withTransaction {
        val entity = alarm.toEntity()
        val id = if (alarm.id == 0L) {
            dao.insert(entity)
        } else {
            dao.upsert(entity)
            alarm.id
        }
        dao.deleteTagsOf(id)
        dao.insertTags(alarm.tagIds.map { AlarmTagEntity(alarmId = id, tagId = it) })
        id
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    // alarm_tag는 외래 키 CASCADE로 함께 지워진다
    override suspend fun delete(id: Long) = dao.delete(id)
}

private fun AlarmWithTags.toModel() = Alarm(
    id = alarm.id,
    hour = alarm.hour,
    minute = alarm.minute,
    days = alarm.days.toDays(),
    label = alarm.label,
    enabled = alarm.enabled,
    soundUri = alarm.soundUri,
    tagIds = tagIds.toSet(),
)

private fun Alarm.toEntity() = AlarmEntity(
    id = id,
    hour = hour,
    minute = minute,
    days = days.toDayMask(),
    label = label,
    enabled = enabled,
    soundUri = soundUri,
)
