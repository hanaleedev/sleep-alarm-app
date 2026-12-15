package com.scsa.sleepalarm

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scsa.sleepalarm.alarm.AlarmActivity
import com.scsa.sleepalarm.alarm.AlarmSettingsSection
import com.scsa.sleepalarm.core.SleepState
import com.scsa.sleepalarm.nfc.BedTagHandler
import com.scsa.sleepalarm.ui.home.HomeScreen
import com.scsa.sleepalarm.ui.permission.PermissionScreen
import com.scsa.sleepalarm.ui.permission.allPermissionsGranted
import com.scsa.sleepalarm.ui.theme.SleepAlarmTheme

class MainActivity : ComponentActivity() {

    override fun onResume() {
        super.onResume()
        // 알람이 울리는 중에 앱을 열면 알람 화면으로 보낸다
        if ((application as SleepAlarmApp).stateStore.state.value == SleepState.RINGING) {
            startActivity(Intent(this, AlarmActivity::class.java))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }

    /** NFC #1(bed) 처리. 처리한 인텐트는 비워서 화면이 다시 만들어져도 중복 처리하지 않는다. */
    private fun handleNfcIntent(intent: Intent?) {
        if (BedTagHandler.handleIntent(this, intent)) setIntent(Intent())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SleepAlarmApp
        // 회전 등으로 다시 만들어질 때는 같은 태그를 다시 처리하지 않는다
        if (savedInstanceState == null) handleNfcIntent(intent)

        setContent {
            SleepAlarmTheme {
                val state by app.stateStore.state.collectAsStateWithLifecycle()
                var showPermissions by rememberSaveable { mutableStateOf(!allPermissionsGranted()) }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                    if (showPermissions) {
                        PermissionScreen(onDone = { showPermissions = false }, modifier = contentModifier)
                    } else {
                        Column(contentModifier.verticalScroll(rememberScrollState())) {
                            HomeScreen(
                                state = state,
                                permissionsOk = allPermissionsGranted(),
                                onOpenPermissions = { showPermissions = true },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AlarmSettingsSection(
                                scheduler = app.alarmScheduler,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
