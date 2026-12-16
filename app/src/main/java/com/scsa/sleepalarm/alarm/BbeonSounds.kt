package com.scsa.sleepalarm.alarm

import android.content.Context

/** 앱에 넣은 알람음 "번쩍 사운드". 파일은 res/raw에 있다. */
data class BbeonSound(val title: String, val resName: String)

val BBEON_SOUNDS = listOf(
    BbeonSound("Come into My World", "bbeon_come_into_my_world"),
    BbeonSound("It's Me", "bbeon_its_me"),
    BbeonSound("개학이 왔다잖아", "bbeon_gaehak"),
    BbeonSound("아침이 왔다잖아", "bbeon_achim"),
    BbeonSound("야르송", "bbeon_yareu"),
    BbeonSound("출근이 왔다잖아", "bbeon_chulgeun"),
)

/**
 * 알람에 저장할 URI. 리소스 번호는 빌드마다 바뀔 수 있어 이름으로 가리킨다.
 * AlarmService의 MediaPlayer가 이 URI를 그대로 재생한다.
 */
fun BbeonSound.uri(context: Context): String = "android.resource://${context.packageName}/raw/$resName"

/** 저장된 알람음 URI가 번쩍 사운드면 그 곡, 아니면 null */
fun bbeonSoundOf(uri: String?): BbeonSound? =
    uri?.let { u -> BBEON_SOUNDS.firstOrNull { u.endsWith("/raw/${it.resName}") } }
