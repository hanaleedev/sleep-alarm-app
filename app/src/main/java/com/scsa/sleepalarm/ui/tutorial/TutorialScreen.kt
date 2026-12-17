package com.scsa.sleepalarm.ui.tutorial

import androidx.compose.foundation.border
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import kotlinx.coroutines.launch

/** 슬라이드 칸 높이. 제목은 두 줄, 그림은 가장 큰 앱 아이콘, 본문은 두 줄이 들어간다 */
private val TITLE_HEIGHT = 80.dp
private val PICTURE_HEIGHT = 170.dp
private val TEXT_HEIGHT = 56.dp

private const val PREFS_NAME = "tutorial"
private const val KEY_DONE = "done"

/** 맨 처음 실행 때의 튜토리얼을 이미 봤는지 */
fun Context.tutorialDone(): Boolean =
    getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_DONE, false)

fun Context.markTutorialDone() {
    getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_DONE, true).apply()
}

/** 슬라이드 한 장: 제목, 그림, 짧은 본문(없으면 null) */
private class Slide(
    val title: String,
    val picture: @Composable () -> Unit,
    val text: String? = null,
)

private val slides = listOf(
    Slide(
        title = "무조건 깨우는 알람",
        picture = { AppIconPicture() },
        text = "원활한 알람 사용을 위해\n몇 가지 설정이 필요해요",
    ),
    Slide(
        title = "알람 설정을 위해\n준비해 주세요",
        picture = {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LabeledIcon(R.drawable.ic_tut_bluetooth, "비콘")
                LabeledIcon(R.drawable.ic_tut_nfc, "NFC 태그")
            }
        },
    ),
    Slide(
        title = "집에서는 태그로만 꺼져요",
        picture = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleIcon(R.drawable.ic_tut_home, 96.dp)
                Arrow()
                CircleIcon(R.drawable.ic_tut_nfc, 96.dp)
            }
        },
        text = "집 밖이라 비콘이 안 잡히면\n버튼으로 끌 수 있어요",
    ),
    Slide(
        title = "수면은 자동 기록",
        picture = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleIcon(R.drawable.ic_tut_bed, 96.dp)
                Arrow()
                CircleIcon(R.drawable.ic_tut_chart, 96.dp)
            }
        },
        text = "잘 때 취침 태그, 일어나서 기상 태그.\n찍기만 하면 수면 시간이 기록돼요",
    ),
)

/**
 * 앱 사용 튜토리얼. 맨 처음 실행 때 보여 주고, 설정의 "사용 튜토리얼"에서 다시 볼 수 있다.
 * 옆으로 넘기거나 [다음]을 눌러 넘긴다. [onSkip]은 건너뛰기, [onGoToSettings]는 마지막 장의 "설정하러 가기".
 */
@Composable
fun TutorialScreen(onSkip: () -> Unit, onGoToSettings: () -> Unit, modifier: Modifier = Modifier) {
    val pagerState = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val last = pagerState.currentPage == slides.lastIndex

    Column(modifier = modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onSkip) { Text("건너뛰기") }
        }

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            SlidePage(slides[page])
        }

        // 지금 몇 번째 장인지 보여 주는 점
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(slides.size) { index ->
                val selected = index == pagerState.currentPage
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .size(width = if (selected) 24.dp else 8.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (pagerState.currentPage > 0) {
                TextButton(onClick = {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                }) { Text("이전") }
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = {
                if (last) onGoToSettings()
                else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            }) { Text(if (last) "설정하러 가기" else "다음") }
        }
    }
}

@Composable
private fun SlidePage(slide: Slide) {
    // 제목 → 그림 → 본문을 화면 가운데에 둔다.
    // 칸마다 높이를 고정해서 제목 줄 수나 그림 크기가 달라도 모든 장에서 같은 자리에 보인다
    // 스크롤을 넣으면 세로 가운데 정렬이 안 되므로 넣지 않는다(칸 높이 합이 화면보다 작다)
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        // 제목은 칸 아래쪽에 붙여 한 줄짜리 제목도 그림과 가깝게 둔다
        Box(Modifier.fillMaxWidth().height(TITLE_HEIGHT), contentAlignment = Alignment.BottomCenter) {
            Text(
                slide.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
        Box(Modifier.fillMaxWidth().height(PICTURE_HEIGHT), contentAlignment = Alignment.Center) {
            slide.picture()
        }
        Box(Modifier.fillMaxWidth().height(TEXT_HEIGHT), contentAlignment = Alignment.TopCenter) {
            slide.text?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AppIconPicture() {
    Box(
        Modifier
            .size(160.dp)
            .clip(RoundedCornerShape(36.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // 앱 아이콘 배경 위에 아이콘 모양을 겹친다. 라이트 핑크 테마면 밝은 핑크판을 쓴다(시작 화면과 같음)
        val light = BbeonTheme.colors.isLight
        Image(
            painterResource(if (light) R.drawable.ic_launcher_background_light else R.drawable.ic_launcher_background),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painterResource(if (light) R.drawable.ic_launcher_foreground_light else R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(230.dp),
        )
    }
}

@Composable
private fun CircleIcon(@DrawableRes icon: Int, size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

@Composable
private fun LabeledIcon(@DrawableRes icon: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CircleIcon(icon, 110.dp)
        Text(label, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Arrow() {
    Text(
        "→",
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}
