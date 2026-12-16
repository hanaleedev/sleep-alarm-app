package com.scsa.sleepalarm.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// 테이블 구조는 PRD 6절을 따른다. 시각은 epoch millis로 저장한다.

@Entity(tableName = "nfc_tag")
data class TagEntity(
    @PrimaryKey val id: String,
    val type: String,          // TagType.name (BED, WAKE)
    val alias: String,
    val createdAt: Long,
)

@Entity(tableName = "alarm")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val hour: Int,
    val minute: Int,
    val days: Int,             // 요일 비트마스크(월=1 … 일=64). 0이면 1회
    val label: String,
    val enabled: Boolean,
    val soundUri: String?,
)

/** 알람 ↔ 기상 태그(다대다). 알람을 지우면 함께 지워진다. 태그 삭제는 RoomTagRepository가 처리한다. */
@Entity(
    tableName = "alarm_tag",
    primaryKeys = ["alarmId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = AlarmEntity::class,
            parentColumns = ["id"],
            childColumns = ["alarmId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("tagId")],
)
data class AlarmTagEntity(
    val alarmId: Long,
    val tagId: String,
)

@Entity(tableName = "sleep_record")
data class SleepRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val startedAt: Long?,
    val wokeAt: Long?,         // 진행 중이면 null. 진행 중 기록은 최대 1개
    val alarmId: Long?,
    val manual: Boolean,
)
