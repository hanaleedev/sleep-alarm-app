package com.scsa.sleepalarm

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.alarm.AlarmActivity
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.nfc.BedTagHandler
import com.scsa.sleepalarm.ui.MainScreen
import com.scsa.sleepalarm.ui.permission.PermissionIntroScreen
import com.scsa.sleepalarm.ui.permission.permissionIntroDone
import com.scsa.sleepalarm.ui.theme.SleepAlarmTheme
import com.scsa.sleepalarm.ui.tutorial.TutorialScreen
import com.scsa.sleepalarm.ui.tutorial.markTutorialDone
import com.scsa.sleepalarm.ui.tutorial.tutorialDone
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }

    /** 태그 인텐트 처리(A4에서 기상 태그까지 확장). 처리한 인텐트는 비워서 중복 처리하지 않는다. */
    private fun handleNfcIntent(intent: Intent?) {
        if (BedTagHandler.handleIntent(this, intent)) setIntent(Intent())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SleepAlarmApp
        // 회전 등으로 다시 만들어질 때는 같은 태그를 다시 처리하지 않는다
        if (savedInstanceState == null) handleNfcIntent(intent)

        // 앱이 보이는 동안 알람이 울리면(또는 울리는 중에 앱을 열면) 알람 화면으로 보낸다.
        // 폰을 사용 중이면 전체 화면 알림이 헤드업 알림으로만 뜨므로 여기서 직접 띄운다
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.stateStore.state.collect { state ->
                    if (state == SleepState.RINGING) {
                        startActivity(Intent(this@MainActivity, AlarmActivity::class.java))
                    }
                }
            }
        }

        setContent {
            SleepAlarmTheme {
                val state by app.stateStore.state.collectAsStateWithLifecycle()
                // 맨 처음 실행 때만 튜토리얼 → 권한 안내를 보여 준다. 이후에는 설정 탭에서 다시 연다
                var showTutorial by rememberSaveable { mutableStateOf(!tutorialDone()) }
                var showIntro by rememberSaveable { mutableStateOf(!permissionIntroDone()) }
                // 튜토리얼의 "설정하러 가기"를 누르면 설정 탭에서 시작한다
                var startInSettings by rememberSaveable { mutableStateOf(false) }

                if (showTutorial) {
                    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                        TutorialScreen(
                            onSkip = {
                                markTutorialDone()
                                showTutorial = false
                            },
                            onGoToSettings = {
                                markTutorialDone()
                                startInSettings = true
                                showTutorial = false
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        )
                    }
                } else if (showIntro) {
                    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                        PermissionIntroScreen(
                            onDone = { showIntro = false },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        )
                    }
                } else {
                    MainScreen(
                        state = state,
                        scheduler = app.alarmScheduler,
                        startInSettings = startInSettings,
                    )
                }
            }
        }
    }
}
