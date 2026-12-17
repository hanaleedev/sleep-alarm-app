package com.scsa.sleepalarm.ui.theme

import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemColors
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 시안의 카드 모서리 */
val CardShape = RoundedCornerShape(22.dp)

/**
 * 어두운 카드 배경과 얇은 테두리. [highlighted]면 포인트 색을 옅게 깔고 테두리를 포인트 색으로 칠한다.
 * 클릭은 이 뒤에 붙인다(모서리 밖으로 물결이 퍼지지 않게).
 */
fun Modifier.bbeonCard(
    colors: BbeonColors,
    highlighted: Boolean = false,
    shape: Shape = CardShape,
): Modifier = this
    .clip(shape)
    .background(if (highlighted) colors.primarySoft else colors.card)
    .border(1.dp, if (highlighted) colors.primary.copy(alpha = 0.45f) else colors.cardBorder, shape)

/**
 * 화면 배경의 은은한 빛 번짐. 오른쪽 위에 보조 색, 왼쪽 가운데에 포인트 색 원을 흐리게 깐다.
 */
fun Modifier.ambientGlow(colors: BbeonColors): Modifier = drawBehind {
    val big = size.minDimension
    drawCircle(
        brush = Brush.radialGradient(
            listOf(colors.secondary.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(size.width * 0.95f, big * 0.05f),
            radius = big * 0.7f,
        ),
        radius = big * 0.7f,
        center = Offset(size.width * 0.95f, big * 0.05f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(colors.primary.copy(alpha = 0.10f), Color.Transparent),
            center = Offset(0f, big * 0.75f),
            radius = big * 0.6f,
        ),
        radius = big * 0.6f,
        center = Offset(0f, big * 0.75f),
    )
}

/** 경고 한 줄. [button]이 null이면 설명만 보여 준다(설정으로 고칠 수 없는 경우) */
class WarningItem(val text: String, val button: String? = null, val onClick: () -> Unit = {})


/** 경고 묶음 카드: 어두운 카드 안에 경고를 한 줄씩, 사이에 얇은 구분선을 둔다. 비어 있으면 그리지 않는다 */
@Composable
fun WarningCard(items: List<WarningItem>, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    val colors = BbeonTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .bbeonCard(colors)
            .padding(vertical = 6.dp),
    ) {
        items.forEachIndexed { i, item ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.cardBorder)
            WarningRow(item, colors)
        }
    }
}

/** 작은 느낌표 표시, 설명, 설정으로 가는 알약 버튼 */
@Composable
private fun WarningRow(item: WarningItem, colors: BbeonColors) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(colors.warning.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("!", color = colors.warning, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.text, style = MaterialTheme.typography.bodyMedium, color = colors.text.copy(alpha = 0.86f))
            val button = item.button ?: return@Column
            Spacer(Modifier.height(10.dp))
            Text(
                button,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.primarySoft)
                    .clickable(onClick = item.onClick)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
            )
        }
    }
}

/** Material Card 대신 쓰는 카드: 어두운 배경, 얇은 테두리, 22dp 모서리 */
@Composable
fun BbeonCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = modifier.bbeonCard(BbeonTheme.colors), content = content)
}

/** 카드 안의 ListItem이 화면 배경색으로 칠해지지 않게 투명하게 둔다 */
@Composable
fun transparentListItemColors(): ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent)