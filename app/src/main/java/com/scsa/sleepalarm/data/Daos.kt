package com.scsa.sleepalarm.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Query("SELECT * FROM nfc_tag ORDER BY createdAt, id")
    fun tags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM nfc_tag WHERE id = :id")
    suspend fun find(id: String): TagEntity?

    @Upsert
    suspend fun upsert(tag: TagEntity)

    @Query("DELETE FROM nfc_tag WHERE type = :type")
    suspend fun deleteByType(type: String)

    @Query("UPDATE nfc_tag SET alias = :alias WHERE id = :id")
    suspend fun rename(id: String, alias: String)

    @Query("DELETE FROM nfc_tag WHERE id = :id")
    suspend fun delete(id: String)
}

data class AlarmWithTags(
    @Embedded val alarm: AlarmEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "alarmId",
        entity = AlarmTagEntity::class,
        projection = ["tagId"],
    )
    val tagIds: List<String>,
)

@Dao
interface AlarmDao {
    @Transaction
    @Query("SELECT * FROM alarm ORDER BY hour, minute, id")
    fun alarms(): Flow<List<AlarmWithTags>>

    @Transaction
    @Query("SELECT * FROM alarm WHERE id = :id")
    suspend fun get(id: Long): AlarmWithTags?

    @Insert
    suspend fun insert(alarm: AlarmEntity): Long

    @Upsert
    suspend fun upsert(alarm: AlarmEntity)

    @Query("UPDATE alarm SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM alarm WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertTags(tags: List<AlarmTagEntity>)

    @Query("DELETE FROM alarm_tag WHERE alarmId = :alarmId")
    suspend fun deleteTagsOf(alarmId: Long)

    @Query("SELECT alarmId FROM alarm_tag WHERE tagId = :tagId")
    suspend fun alarmIdsUsing(tagId: String): List<Long>

    @Query("DELETE FROM alarm_tag WHERE tagId = :tagId")
    suspend fun removeTag(tagId: String)

    /** 주어진 알람 중 남은 태그가 없는 것을 끈다 */
    @Query("UPDATE alarm SET enabled = 0 WHERE id IN (:ids) AND id NOT IN (SELECT alarmId FROM alarm_tag)")
    suspend fun disableIfNoTags(ids: List<Long>)
}

@Dao
interface SleepDao {
    @Query("SELECT * FROM sleep_record WHERE wokeAt IS NULL LIMIT 1")
    suspend fun inProgress(): SleepRecordEntity?

    @Insert
    suspend fun insert(record: SleepRecordEntity): Long

    @Upsert
    suspend fun upsert(record: SleepRecordEntity)

    @Query("DELETE FROM sleep_record WHERE wokeAt IS NULL")
    suspend fun deleteInProgress()

    @Query("DELETE FROM sleep_record WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM sleep_record ORDER BY COALESCE(wokeAt, startedAt) DESC, id DESC")
    fun history(): Flow<List<SleepRecordEntity>>
}
