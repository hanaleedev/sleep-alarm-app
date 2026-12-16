package com.scsa.sleepalarm.settings

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.scsa.sleepalarm.nfc.TagRegisterActivity

/** 설정 탭 (A). A3에서 NFC 태그 목록·등록 화면을 채운다. 계정은 F10(나중에). */
@Composable
fun SettingsTabScreen(onOpenPermissions: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("설정", style = MaterialTheme.typography.headlineMedium)
        Text("게스트로 사용 중", style = MaterialTheme.typography.titleMedium)
        Text("NFC 태그 목록과 등록은 A3에서 만듭니다.", style = MaterialTheme.typography.bodyMedium)
        // TODO(A3): v1 태그 등록 화면. 별칭·UUID 등록 화면으로 바꾼다
        OutlinedButton(
            onClick = { context.startActivity(Intent(context, TagRegisterActivity::class.java)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("NFC 태그 등록 (임시)") }
        OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
            Text("권한 및 기기 설정 확인")
        }
    }
}
