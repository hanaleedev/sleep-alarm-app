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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.scsa.sleepalarm.R
import com.scsa.sleepalarm.ui.theme.BbeonTheme
import kotlinx.coroutines.launch

/**
 * 슬라이드 칸 높이. 제목은 두 줄, 그림은 가장 큰 앱 아이콘, 본문은 두 줄이 들어간다.
 * 제목 칸과 본문 칸 높이를 같게 두어 그림이 항상 가운데 오게 한다.
 */
private val TITLE_HEIGHT = 80.dp
private val PICTURE_HEIGHT = 170.dp
private val TEXT_HEIGHT = TITLE_HEIGHT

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
        title = "원활한 알람 사용을 위해\n몇 가지 설정이 필요해요",
        picture = { AppIconPicture() },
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
        title = "태그를 찍어야 꺼지는 알람",
        picture = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HomeBeaconIcon(detected = true)
                Arrow()
                CircleIcon(R.drawable.ic_tut_nfc, 96.dp)
            }
        },
        text = "알람에 태그를 지정하면\n집에서는 그 태그로만 꺼져요",
    ),
    Slide(
        title = "버튼으로 끄는 알람",
        picture = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HomeBeaconIcon(detected = false)
                Arrow()
                OffButtonPicture()
            }
        },
        text = "집 비콘이 감지되지 않거나\n태그가 없으면 버튼으로 꺼요",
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
 * 옆으로 넘기거나 [다음]을 눌러 넘긴다. [onSkip]은 건너뛰기, [onGoToSettings]는 마지막 장의 "설정하기".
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

        // 이전 · 장 표시 점 · 다음을 한 줄에 둔다. 점은 항상 가운데
        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
            if (pagerState.currentPage > 0) {
                TextButton(
                    onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                    modifier = Modifier.align(Alignment.CenterStart),
                ) { Text("이전") }
            }
            Row(horizontalArrangement = Arrangement.Center) {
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
            Button(
                onClick = {
                    if (last) onGoToSettings()
                    else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                },
                modifier = Modifier.align(Alignment.CenterEnd),
            ) { Text(if (last) "설정하기" else "다음") }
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
                // 본문(16sp)의 1.5배. 모든 장이 같은 크기를 쓴다
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
        Box(Modifier.fillMaxWidth().height(PICTURE_HEIGHT), contentAlignment = Alignment.Center) {
            slide.picture()
        }
        // 본문이 없는 장도 빈 칸을 두어 그림 위치를 모든 장에서 같게(가운데) 맞춘다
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
        // 다른 장 본문과 같은 색
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * 집 아이콘 오른쪽 아래에 블루투스(비콘) 배지를 붙인다.
 * [detected]면 포인트 색 배지, 아니면 회색 배지에 빨간 빗금을 그어 감지 안 됨을 보여 준다.
 */
@Composable
private fun HomeBeaconIcon(detected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(104.dp)) {
        Box(Modifier.align(Alignment.TopStart)) { CircleIcon(R.drawable.ic_tut_home, 96.dp) }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(40.dp)
                .clip(CircleShape)
                .background(if (detected) scheme.primary else scheme.surfaceVariant)
                .border(2.dp, scheme.background, CircleShape)
                .drawWithContent {
                    drawContent()
                    if (!detected) {
                        // 감지 안 됨: 배지를 가로지르는 빨간 빗금
                        val inset = size.width * 0.22f
                        drawLine(
                            color = scheme.error,
                            start = Offset(inset, inset),
                            end = Offset(size.width - inset, size.height - inset),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_tut_bluetooth),
                contentDescription = if (detected) "비콘 감지됨" else "비콘 감지 안 됨",
                tint = if (detected) scheme.onPrimary else scheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** 알람 화면의 "알람 끄기" 버튼을 닮은 그림 */
@Composable
private fun OffButtonPicture() {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "알람 끄기",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
        )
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
