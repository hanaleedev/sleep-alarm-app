package com.scsa.sleepalarm.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.scsa.sleepalarm.core.Alarm
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.SleepRecord
import com.scsa.sleepalarm.core.TagType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 메모리 DB로 저장소 규칙을 확인한다. 기기(또는 에뮬레이터)에서 실행한다. */
@RunWith(AndroidJUnit4::class)
class RoomRepositoriesTest {

    private lateinit var db: AppDatabase
    private lateinit var tags: RoomTagRepository
    private lateinit var alarms: RoomAlarmRepository
    private lateinit var sleep: RoomSleepRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        tags = RoomTagRepository(db)
        alarms = RoomAlarmRepository(db)
        sleep = RoomSleepRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private fun alarm(hour: Int, minute: Int, tagIds: Set<String> = setOf("w1"), days: Set<DayOfWeek> = emptySet()) =
        Alarm(0, hour, minute, days, label = "알람", enabled = true, soundUri = null, tagIds = tagIds)

    private fun tag(id: String, type: TagType) = NfcTag(id, type, alias = id, createdAt = Instant.ofEpochMilli(1000))

    @Test
    fun alarmsAreSortedByTimeOfDay() = runBlocking {
        alarms.save(alarm(23, 0))
        alarms.save(alarm(6, 30))
        alarms.save(alarm(6, 5))

        val times = alarms.alarms().first().map { it.hour to it.minute }
        assertEquals(listOf(6 to 5, 6 to 30, 23 to 0), times)
    }

    @Test
    fun alarmRoundTripAndUpdate() = runBlocking {
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)
        val id = alarms.save(alarm(7, 0, tagIds = setOf("w1", "w2"), days = days))

        val saved = alarms.get(id)!!
        assertEquals(days, saved.days)
        assertEquals(setOf("w1", "w2"), saved.tagIds)

        alarms.save(saved.copy(hour = 8, tagIds = setOf("w2"), label = "출근"))
        val updated = alarms.get(id)!!
        assertEquals(8, updated.hour)
        assertEquals("출근", updated.label)
        assertEquals(setOf("w2"), updated.tagIds)
        assertEquals(1, alarms.alarms().first().size)
    }

    @Test
    fun setEnabledAndDelete() = runBlocking {
        val id = alarms.save(alarm(7, 0))
        alarms.setEnabled(id, false)
        assertFalse(alarms.get(id)!!.enabled)

        alarms.delete(id)
        assertNull(alarms.get(id))
        assertTrue(alarms.alarms().first().isEmpty())
    }

    @Test
    fun registeringBedTagReplacesOldBedTag() = runBlocking {
        tags.register(tag("bed-old", TagType.BED))
        tags.register(tag("w1", TagType.WAKE))
        tags.register(tag("bed-new", TagType.BED))

        val ids = tags.tags().first().map { it.id }.toSet()
        assertEquals(setOf("bed-new", "w1"), ids)
        assertNull(tags.find("bed-old"))
    }

    @Test
    fun renameTag() = runBlocking {
        tags.register(tag("w1", TagType.WAKE))
        tags.rename("w1", "화장실")
        assertEquals("화장실", tags.find("w1")!!.alias)
    }

    @Test
    fun deletingTagRemovesItFromAlarmsAndKeepsEmptyOnesAsBasic() = runBlocking {
        tags.register(tag("w1", TagType.WAKE))
        tags.register(tag("w2", TagType.WAKE))
        val onlyW1 = alarms.save(alarm(6, 0, tagIds = setOf("w1")))
        val both = alarms.save(alarm(7, 0, tagIds = setOf("w1", "w2")))
        val onlyW2 = alarms.save(alarm(8, 0, tagIds = setOf("w2")))

        tags.delete("w1")

        assertNull(tags.find("w1"))
        alarms.get(onlyW1)!!.let {
            // 태그 없는 기본 알람으로 켜진 채 남는다
            assertTrue(it.tagIds.isEmpty())
            assertTrue(it.enabled)
        }
        alarms.get(both)!!.let {
            assertEquals(setOf("w2"), it.tagIds)
            assertTrue(it.enabled)
        }
        assertTrue(alarms.get(onlyW2)!!.enabled)
    }

    @Test
    fun startSleepTwiceKeepsLatestStart() = runBlocking {
        sleep.startSleep(Instant.ofEpochMilli(1_000))
        sleep.startSleep(Instant.ofEpochMilli(2_000))

        // 침대 태그를 마지막으로 찍은 시각이 취침 시각
        val history = sleep.history().first()
        assertEquals(1, history.size)
        assertEquals(Instant.ofEpochMilli(2_000), history[0].startedAt)
        assertNull(history[0].wokeAt)
    }

    @Test
    fun finishCompletesInProgressRecord() = runBlocking {
        sleep.startSleep(Instant.ofEpochMilli(1_000))
        sleep.finish(Instant.ofEpochMilli(5_000), alarmId = 3)

        val record = sleep.history().first().single()
        assertEquals(Instant.ofEpochMilli(1_000), record.startedAt)
        assertEquals(Instant.ofEpochMilli(5_000), record.wokeAt)
        assertEquals(3L, record.alarmId)
        assertFalse(record.manual)
    }

    @Test
    fun finishWithoutStartCreatesRecordWithoutStartedAt() = runBlocking {
        sleep.finish(Instant.ofEpochMilli(5_000), alarmId = null)

        val record = sleep.history().first().single()
        assertNull(record.startedAt)
        assertEquals(Instant.ofEpochMilli(5_000), record.wokeAt)
    }

    @Test
    fun laterAlarmSameDayDoesNotOverwriteWakeTime() = runBlocking {
        val seven = LocalDate.of(2026, 12, 16).atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant()
        sleep.startSleep(seven.minusSeconds(8 * 3600))
        sleep.finish(seven, alarmId = 1)
        sleep.finish(seven.plusSeconds(3600), alarmId = 2)

        // 7시에 끈 기록만 남고, 8시 알람은 저장하지 않는다
        val record = sleep.history().first().single()
        assertEquals(seven, record.wokeAt)
        assertEquals(1L, record.alarmId)

        // 다음 날 알람은 새 기록
        sleep.finish(seven.plusSeconds(24 * 3600), alarmId = 1)
        assertEquals(2, sleep.history().first().size)
    }

    @Test
    fun cancelSleepDeletesOnlyInProgressRecord() = runBlocking {
        sleep.finish(Instant.ofEpochMilli(5_000), alarmId = null)
        sleep.startSleep(Instant.ofEpochMilli(10_000))
        sleep.cancelSleep()

        val record = sleep.history().first().single()
        assertEquals(Instant.ofEpochMilli(5_000), record.wokeAt)
    }

    @Test
    fun manualRecordsAndHistoryOrder() = runBlocking {
        val older = sleep.saveManual(
            SleepRecord(0, Instant.ofEpochMilli(1_000), Instant.ofEpochMilli(2_000), alarmId = null, manual = false)
        )
        val newer = sleep.saveManual(
            SleepRecord(0, Instant.ofEpochMilli(3_000), Instant.ofEpochMilli(4_000), alarmId = null, manual = false)
        )

        val history = sleep.history().first()
        assertEquals(listOf(newer, older), history.map { it.id })
        assertTrue(history.all { it.manual })

        sleep.saveManual(history[1].copy(wokeAt = Instant.ofEpochMilli(9_000)))
        assertEquals(listOf(older, newer), sleep.history().first().map { it.id })

        sleep.delete(older)
        assertEquals(listOf(newer), sleep.history().first().map { it.id })
    }
}
