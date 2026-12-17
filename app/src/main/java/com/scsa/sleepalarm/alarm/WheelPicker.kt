package com.scsa.sleepalarm.alarm

import com.scsa.sleepalarm.ui.theme.BbeonTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/** 순환 휠은 항목을 이만큼 반복해 놓고 가운데에서 시작한다. 끝까지 갈 일이 없을 만큼 크게 둔다 */
private const val CYCLE_REPEAT = 1000

/** 휠 한 칸 높이 */
private val ITEM_HEIGHT = 44.dp

/** 휠에 보이는 칸 수(홀수). 가운데 칸이 선택값이다 */
private const val VISIBLE_COUNT = 5

/** 휠 글자 모양(굵은 숫자). 시간 사이의 ":"도 같은 모양으로 쓴다 */
@Composable
fun wheelTextStyle(): TextStyle = MaterialTheme.typography.headlineMedium

/**
 * 휠 여러 개(시·분·AM/PM)를 가로로 묶는 줄. 가운데 선택 칸에 옐은 띠 하나를 깔아 휠을 함께 감싼다.
 * 카드 위에서도 보이도록 띠는 반투명 흰색으로 칠한다.
 */
@Composable
fun WheelRow(
    modifier: Modifier = Modifier,
    visibleCount: Int = VISIBLE_COUNT,
    content: @Composable RowScope.() -> Unit,
) {
    Box(modifier = modifier.height(ITEM_HEIGHT * visibleCount)) {
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(ITEM_HEIGHT)
                .background(BbeonTheme.colors.overlay.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

/**
 * 위아래로 스크롤해서 하나를 고르는 휠. [visibleCount]칸(기본 5, 홀수)이 보이고 가운데 칸이 선택값이다.
 * [WheelRow]에도 같은 [visibleCount]를 준다.
 * LazyColumn + 스냅으로 만든다. 선택 칸 배경은 [WheelRow]가 그린다.
 * - [cyclic]이 false면 앞뒤에 빈 칸을 두어 첫 항목과 마지막 항목도 가운데에 올 수 있다.
 * - [cyclic]이 true면 마지막 다음에 다시 첫 항목이 온다(12시 → 1시, 59분 → 00분).
 */
@Composable
fun WheelPicker(
    items: List<String>,
    initialIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cyclic: Boolean = false,
    visibleCount: Int = VISIBLE_COUNT,
) {
    val half = visibleCount / 2
    val count = if (cyclic) items.size * CYCLE_REPEAT else items.size
    // 비순환: 맨 위 빈 칸이 half개라서 "첫 번째로 보이는 줄"의 번호가 곧 가운데 항목의 번호다
    // 순환: 빈 칸이 없으므로 첫 번째로 보이는 줄에서 half만큼 아래가 가운데다
    val centerOffset = if (cyclic) half else 0
    val startRow = if (cyclic) items.size * (CYCLE_REPEAT / 2) + initialIndex else initialIndex
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startRow - centerOffset)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
    val itemHeightPx = with(LocalDensity.current) { ITEM_HEIGHT.toPx() }
    val currentOnSelect by rememberUpdatedState(onSelect)

    val centerRow by remember {
        derivedStateOf {
            val row = state.firstVisibleItemIndex + centerOffset +
                if (state.firstVisibleItemScrollOffset > itemHeightPx / 2) 1 else 0
            row.coerceIn(0, count - 1)
        }
    }
    val centerIndex by remember { derivedStateOf { centerRow % items.size } }
    LaunchedEffect(centerIndex) { currentOnSelect(centerIndex) }

    LazyColumn(
        state = state,
        flingBehavior = flingBehavior,
        modifier = modifier.height(ITEM_HEIGHT * visibleCount),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!cyclic) items(half) { Spacer(Modifier.height(ITEM_HEIGHT)) }
        items(count) { row ->
            Box(
                modifier = Modifier
                    .height(ITEM_HEIGHT)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    items[row % items.size],
                    style = wheelTextStyle(),
                    color = if (row == centerRow) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                )
            }
        }
        if (!cyclic) items(half) { Spacer(Modifier.height(ITEM_HEIGHT)) }
    }
}
