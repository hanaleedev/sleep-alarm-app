package com.scsa.sleepalarm.alarm

import android.content.Context
import android.util.Log
import com.scsa.sleepalarm.SleepAlarmApp
import com.scsa.sleepalarm.core.AppConfig
import com.scsa.sleepalarm.core.NfcTag
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.core.TagType
import com.scsa.sleepalarm.nfc.TagPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 울린 알람의 레이블과 끌 수 있는 태그 */
class RingInfo(
    val labels: List<String>,
    val rule: DismissRule,
    val allowedTags: List<NfcTag>,
    val registeredIds: Set<String>,
)

/**
 * 울리는 알람을 끄는 태그 처리. 알람 화면(ReaderMode)과, 알람 화면이 떠 있지 않을 때 찍은 태그
 * (MainActivity의 태그 인텐트 → BedTagHandler)가 같은 기록을 쓰므로 어디서 찍어도 한 번만 찍으면 된다.
 */
object RingingTags {

    private val _tapped = MutableStateFlow(emptySet<String>())

    /** 이번 알람에서 지금까지 찍은 지정 태그 ID */
    val tapped: StateFlow<Set<String>> = _tapped.asStateFlow()

    /** 지정되지 않은 태그를 찍었을 때 보여 주는 문구 */
    const val WRONG_TAG_MESSAGE = "지정된 태그를 사용해주세요"

    // 알람 화면과 태그 인텐트가 거의 동시에 와도 한 번에 하나씩 처리한다
    private val mutex = Mutex()

    /** 새 알람이 울리기 시작할 때, 알람을 끈 뒤에 부른다 */
    fun reset() {
        _tapped.value = emptySet()
    }

    /** 울린 알람들의 레이블과 끌 수 있는 태그를 읽는다. 실패해도 등록된 기상 태그로는 끌 수 있게 한다 */
    suspend fun load(app: SleepAlarmApp): RingInfo {
        val tags = runCatching { app.tagRepository.tags().first() }
            .onFailure { Log.e(AppConfig.LOG_TAG, "태그 목록 읽기 실패", it) }
            .getOrDefault(emptyList())
        val alarms = app.alarmScheduler.ringingAlarmIds.mapNotNull { id ->
            runCatching { app.alarmRepository.get(id) }
                .onFailure { Log.e(AppConfig.LOG_TAG, "울린 알람 읽기 실패: $id", it) }
                .getOrNull()
        }
        val wakeIds = tags.filter { it.type == TagType.WAKE }.map { it.id }.toSet()
        val rule = dismissRule(alarms.map { it.tagIds }, wakeIds)
        return RingInfo(
            labels = alarms.map { it.label }.filter { it.isNotBlank() }.distinct(),
            rule = rule,
            allowedTags = tags.filter { it.id in rule.tagIds },
            registeredIds = tags.map { it.id }.toSet(),
        )
    }

    /**
     * 찍은 태그를 처리한다. 지정되지 않은 태그면 [WRONG_TAG_MESSAGE]를, 그 외에는 null을 돌려준다.
     * 지정 태그를 다 찍으면 알람을 둔다. 일부만 찍었거나 이미 찍은 태그면 문구 없이 넘어간다(화면에 ✓로 보인다).
     * 울리는 중이 아니면 아무것도 하지 않는다. [info]가 없으면 지금 읽는다.
     */
    suspend fun onTag(context: Context, payload: TagPayload?, info: RingInfo? = null): String? = mutex.withLock {
        val app = context.applicationContext as SleepAlarmApp
        if (app.stateStore.state.value != SleepState.RINGING) return null
        val ring = info ?: load(app)
        val rule = ring.rule
        when (checkTag(payload, rule.tagIds, ring.registeredIds)) {
            TagCheck.MATCH -> {
                val id = payload?.id ?: return null
                val now = _tapped.value + id
                _tapped.value = now
                if (isDismissed(now, rule)) AlarmDismisser.dismiss(app)
                null
            }
            // 취침 태그, 다른 기상 태그, 등록되지 않은 태그 모두 같은 문구
            TagCheck.BED, TagCheck.NOT_ASSIGNED, TagCheck.UNKNOWN -> WRONG_TAG_MESSAGE
        }
    }
}
