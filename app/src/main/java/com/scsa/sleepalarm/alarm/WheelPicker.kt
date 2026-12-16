package com.scsa.sleepalarm.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 순환 휠은 항목을 이만큼 반복해 놓고 가운데에서 시작한다. 끝까지 갈 일이 없을 만큼 크게 둔다 */
private const val CYCLE_REPEAT = 1000

/**
 * 위아래로 스크롤해서 하나를 고르는 휠. 3칸이 보이고 가운데 칸이 선택값이다.
 * LazyColumn + 스냅으로 만든다.
 * - [cyclic]이 false면 앞뒤에 빈 칸을 하나씩 두어 첫 항목과 마지막 항목도 가운데에 올 수 있다.
 * - [cyclic]이 true면 마지막 다음에 다시 첫 항목이 온다(12시 → 1시, 59분 → 00분).
 */
@Composable
fun WheelPicker(
    items: List<String>,
    initialIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cyclic: Boolean = false,
    itemHeight: Dp = 48.dp,
) {
    val count = if (cyclic) items.size * CYCLE_REPEAT else items.size
    // 비순환: 맨 위 빈 칸 때문에 "첫 번째로 보이는 줄"의 번호가 곧 가운데 항목의 번호다
    // 순환: 빈 칸이 없으므로 첫 번째로 보이는 줄의 다음 줄이 가운데다
    val centerOffset = if (cyclic) 1 else 0
    val startRow = if (cyclic) items.size * (CYCLE_REPEAT / 2) + initialIndex else initialIndex
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startRow - centerOffset)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
    val itemHeightPx = with(LocalDensity.current) { itemHeight.toPx() }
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

    Box(modifier = modifier.height(itemHeight * 3)) {
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(itemHeight)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
        )
        LazyColumn(
            state = state,
            flingBehavior = flingBehavior,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!cyclic) item { Spacer(Modifier.height(itemHeight)) }
            items(count) { row ->
                Box(
                    modifier = Modifier
                        .height(itemHeight)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        items[row % items.size],
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (row == centerRow) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                    )
                }
            }
            if (!cyclic) item { Spacer(Modifier.height(itemHeight)) }
        }
    }
}
