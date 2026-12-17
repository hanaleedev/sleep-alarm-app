package com.scsa.sleepalarm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.res.painterResource
import com.scsa.sleepalarm.R
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import com.scsa.sleepalarm.ui.theme.bbeonCard

/**
 * 탭 안에서 여는 하위 화면의 머리글: 왼쪽 둥근 뒤로 버튼, 가운데 제목, 오른쪽 저장 버튼(있을 때만).
 * 모든 하위 화면(알람 추가·편집, 수면 알림, 기록 추가, 설정 하위 화면)이 같은 모양을 쓴다.
 * [onSave]가 있으면 오른쪽에 포인트 색 ✓ 저장 버튼을 둔다. [saveEnabled]가 false면 흐리게 보이고 눌리지 않는다.
 */
@Composable
fun SubScreenHeader(
    title: String,
    onBack: () -> Unit,
    onSave: (() -> Unit)? = null,
    saveEnabled: Boolean = true,
) {
    val colors = BbeonTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(BUTTON_SIZE)
                .bbeonCard(colors, shape = CircleShape)
                .clickable(onClick = onBack)
                .clearAndSetSemantics {
                    contentDescription = "뒤로"
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("‹", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 3.dp))
        }
        // 양옆 버튼과 겹치지 않게 가운데 제목 폭을 줄여 둔다
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 72.dp),
        )
        if (onSave != null) {
            // 저장: 테마 포인트 색 동그라미에 ✓. 빛 번짐(그림자)은 넣지 않는다
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(BUTTON_SIZE)
                    .clip(CircleShape)
                    .background(if (saveEnabled) colors.primary else colors.overlay.copy(alpha = 0.08f))
                    .clickable(enabled = saveEnabled, onClick = onSave),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = "저장",
                    tint = if (saveEnabled) colors.onPrimary else colors.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** 뒤로·저장 버튼 크기(둘이 같다) */
private val BUTTON_SIZE = 34.dp
