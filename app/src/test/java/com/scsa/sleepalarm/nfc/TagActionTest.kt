package com.scsa.sleepalarm.nfc

import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.TagType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class TagActionTest {

    private val bedId = "11111111-1111-4111-8111-111111111111"
    private val wakeId = "22222222-2222-4222-8222-222222222222"

    private val bed = TagPayload(TagType.BED, bedId)
    private val wake = TagPayload(TagType.WAKE, wakeId)
    private val bedTag = NfcTag(bedId, TagType.BED, "침대", Instant.EPOCH)
    private val wakeTag = NfcTag(wakeId, TagType.WAKE, "화장실", Instant.EPOCH)

    @Test
    fun idleBedStartsSleep() {
        assertEquals(TagAction.START_SLEEP, decideTagAction(SleepState.IDLE, bed, bedTag))
    }

    @Test
    fun sleepingBedDoesNothing() {
        assertEquals(TagAction.ALREADY_SLEEPING, decideTagAction(SleepState.SLEEPING, bed, bedTag))
    }

    @Test
    fun sleepingWakeFinishesSleep() {
        assertEquals(TagAction.FINISH_SLEEP, decideTagAction(SleepState.SLEEPING, wake, wakeTag))
    }

    @Test
    fun idleWakeOnlyGuides() {
        assertEquals(TagAction.WAKE_WITHOUT_SLEEP, decideTagAction(SleepState.IDLE, wake, wakeTag))
    }

    @Test
    fun ringingNeverChangesStateFromIntent() {
        assertEquals(TagAction.RINGING, decideTagAction(SleepState.RINGING, bed, bedTag))
        assertEquals(TagAction.RINGING, decideTagAction(SleepState.RINGING, wake, wakeTag))
        assertEquals(TagAction.RINGING, decideTagAction(SleepState.RINGING, wake, null))
        assertEquals(TagAction.RINGING, decideTagAction(SleepState.RINGING, null, null))
    }

    @Test
    fun unregisteredTagIsUnknown() {
        assertEquals(TagAction.UNKNOWN_TAG, decideTagAction(SleepState.IDLE, bed, null))
        assertEquals(TagAction.UNKNOWN_TAG, decideTagAction(SleepState.SLEEPING, wake, null))
    }

    @Test
    fun malformedTagIsUnknown() {
        assertEquals(TagAction.UNKNOWN_TAG, decideTagAction(SleepState.IDLE, null, null))
        assertEquals(TagAction.UNKNOWN_TAG, decideTagAction(SleepState.SLEEPING, null, null))
    }

    @Test
    fun typeMismatchWithDbIsUnknown() {
        // 태그에는 bed라고 쓰여 있는데 DB에는 같은 ID가 기상 태그로 등록된 경우
        val forged = TagPayload(TagType.BED, wakeId)
        assertEquals(TagAction.UNKNOWN_TAG, decideTagAction(SleepState.IDLE, forged, wakeTag))
    }

    @Test
    fun idMismatchWithDbIsUnknown() {
        assertEquals(TagAction.UNKNOWN_TAG, decideTagAction(SleepState.IDLE, bed, wakeTag))
    }
}
