package com.scsa.sleepalarm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import com.scsa.sleepalarm.ui.theme.bbeonCard

/** 탭 안에서 여는 하위 화면의 머리글: 왼쪽 둥근 뒤로 버튼, 가운데 제목 */
@Composable
fun SubScreenHeader(title: String, onBack: () -> Unit) {
    val colors = BbeonTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(BUTTON_SIZE)
                .bbeonCard(colors, shape = CircleShape)
                .clickable(onClick = onBack)
                .clearAndSetSemantics {
                    contentDescription = "뒤로"
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("‹", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        // 제목을 가운데에 두기 위한 빈 자리
        Spacer(Modifier.width(BUTTON_SIZE))
    }
}

private val BUTTON_SIZE = 40.dp
