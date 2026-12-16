package com.scsa.sleepalarm.data

import androidx.room.withTransaction
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.TagRepository
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

class RoomTagRepository(private val db: AppDatabase) : TagRepository {

    private val tagDao = db.tagDao()
    private val alarmDao = db.alarmDao()

    override fun tags(): Flow<List<NfcTag>> = tagDao.tags().map { list -> list.map { it.toModel() } }

    override suspend fun find(id: String): NfcTag? = tagDao.find(id)?.toModel()

    override suspend fun register(tag: NfcTag) {
        db.withTransaction {
            // 침대 태그는 1개만 둔다. 이전 침대 태그는 더 이상 인정하지 않는다
            if (tag.type == TagType.BED) tagDao.deleteByType(TagType.BED.name)
            tagDao.upsert(tag.toEntity())
        }
    }

    override suspend fun rename(id: String, alias: String) = tagDao.rename(id, alias)

    override suspend fun delete(id: String) {
        // 알람에서 뺀다. 태그가 하나도 안 남은 알람은 끄기 버튼으로 끄는 기본 알람으로 남는다
        db.withTransaction {
            alarmDao.removeTag(id)
            tagDao.delete(id)
        }
    }
}

private fun TagEntity.toModel() = NfcTag(
    id = id,
    type = TagType.valueOf(type),
    alias = alias,
    createdAt = Instant.ofEpochMilli(createdAt),
)

private fun NfcTag.toEntity() = TagEntity(
    id = id,
    type = type.name,
    alias = alias,
    createdAt = createdAt.toEpochMilli(),
)
