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

/**
 * 위아래로 스크롤해서 하나를 고르는 휠. 3칸이 보이고 가운데 칸이 선택값이다.
 * LazyColumn + 스냅으로 만든다. 앞뒤에 빈 칸을 하나씩 두어 첫 항목과 마지막 항목도 가운데에 올 수 있다.
 */
@Composable
fun WheelPicker(
    items: List<String>,
    initialIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 48.dp,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
    val itemHeightPx = with(LocalDensity.current) { itemHeight.toPx() }
    val currentOnSelect by rememberUpdatedState(onSelect)

    // 맨 위 빈 칸 때문에 "첫 번째로 보이는 줄"의 번호가 곧 가운데 항목의 번호다
    val centerIndex by remember {
        derivedStateOf {
            val index = state.firstVisibleItemIndex +
                if (state.firstVisibleItemScrollOffset > itemHeightPx / 2) 1 else 0
            index.coerceIn(0, items.lastIndex)
        }
    }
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
            item { Spacer(Modifier.height(itemHeight)) }
            items(items.size) { index ->
                Box(
                    modifier = Modifier
                        .height(itemHeight)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        items[index],
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (index == centerIndex) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                    )
                }
            }
            item { Spacer(Modifier.height(itemHeight)) }
        }
    }
}
