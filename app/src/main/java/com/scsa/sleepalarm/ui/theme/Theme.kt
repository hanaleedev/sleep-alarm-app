package com.scsa.sleepalarm.ui.theme

import android.app.Activity
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Build
import com.scsa.sleepalarm.R
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 앱 색 2종. 사용자가 설정 탭에서 고른다. 처음에는 [LIME].
 * 라임은 밤에 보기 편한 어두운 테마, 핑크는 밝은 테마다.
 */
enum class AppPalette(val label: String) {
    LIME("다크 라임"),
    PINK("라이트 핑크"),
}

/** Material 색 체계에 없는 색(은은한 포인트 배경, 빛 번짐, 카드 테두리). 화면에서 [BbeonTheme.colors]로 꺼내 쓴다 */
@Immutable
data class BbeonColors(
    /** 밝은 테마인지. 상태 바 아이콘 색을 정할 때 쓴다 */
    val isLight: Boolean,
    val background: Color,
    /** 기본 글자색 */
    val text: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    /** 포인트 색을 옅게 깐 배경(선택된 카드, 배지) */
    val primarySoft: Color,
    val secondarySoft: Color,
    /** 포인트 색 빛 번짐(그림자·배경 원) */
    val glowPrimary: Color,
    val glowSecondary: Color,
    /** 카드 배경과 테두리 */
    val card: Color,
    val cardBorder: Color,
    val textMuted: Color,
    /** 배경 위에 옅게 덧칠하는 색의 바탕. alpha를 바꿔 쓴다(어두운 테마는 흰색, 밝은 테마는 검정) */
    val overlay: Color,
    /** 화면 아래 떠 있는 탭 바 배경 */
    val tabBar: Color,
    /** 경고·오류 표시색. 테마 포인트 색에 맞춘다(라임은 노랑, 핑크는 진한 로즈) */
    val warning: Color,
)

// 밤에 눈이 부시지 않도록 시안 색(라임 #CCFF00, 보라 #8B5CF6)의 채도를 낮춰 쓴다
private val LimeColors = BbeonColors(
    isLight = false,
    background = Color(0xFF0B0B0F),
    text = Color.White,
    primary = Color(0xFFC1DB57),
    onPrimary = Color(0xFF09090D),
    secondary = Color(0xFF8F71D6),
    primarySoft = Color(0x1FC1DB57),
    secondarySoft = Color(0x268F71D6),
    glowPrimary = Color(0x3DC1DB57),
    glowSecondary = Color(0x408F71D6),
    card = Color(0xFF16161D),
    cardBorder = Color(0x14FFFFFF),
    textMuted = Color(0xFF9496A1),
    overlay = Color.White,
    tabBar = Color(0xD916161E),
    warning = Color(0xFFE6D45C),
)

// 밝은 배경에서도 글자가 잘 보이도록 시안 색(핑크 #FF2A85, 하늘 #00F0FF)을 조금 진하게 쓴다
private val PinkColors = BbeonColors(
    isLight = true,
    background = Color(0xFFF8F3F6),
    text = Color(0xFF1E1A24),
    primary = Color(0xFFD94C88),
    onPrimary = Color.White,
    secondary = Color(0xFF2B9FAA),
    primarySoft = Color(0x1FD94C88),
    secondarySoft = Color(0x1F2B9FAA),
    glowPrimary = Color(0x33D94C88),
    glowSecondary = Color(0x332B9FAA),
    card = Color.White,
    cardBorder = Color(0x14000000),
    textMuted = Color(0xFF7A7486),
    overlay = Color.Black,
    tabBar = Color(0xEBFFFFFF),
    warning = Color(0xFFC2306A),
)

fun AppPalette.colors(): BbeonColors = when (this) {
    AppPalette.LIME -> LimeColors
    AppPalette.PINK -> PinkColors
}

private fun colorSchemeOf(c: BbeonColors) =
    if (c.isLight) {
        lightColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.primarySoft,
            onPrimaryContainer = c.primary,
            secondary = c.secondary,
            onSecondary = Color.White,
            secondaryContainer = c.secondarySoft,
            onSecondaryContainer = c.text,
            tertiary = c.secondary,
            background = c.background,
            onBackground = c.text,
            surface = c.background,
            onSurface = c.text,
            surfaceVariant = c.card,
            onSurfaceVariant = c.textMuted,
            surfaceContainerLowest = c.background,
            surfaceContainerLow = c.card,
            surfaceContainer = c.card,
            surfaceContainerHigh = c.card,
            surfaceContainerHighest = c.card,
            outline = Color(0x33000000),
            outlineVariant = c.cardBorder,
            error = c.warning,
            onError = Color.White,
            errorContainer = c.card,
            onErrorContainer = c.warning,
        )
    } else {
        darkColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.primarySoft,
            onPrimaryContainer = c.primary,
            secondary = c.secondary,
            onSecondary = Color.White,
            secondaryContainer = c.secondarySoft,
            onSecondaryContainer = c.text,
            tertiary = c.secondary,
            background = c.background,
            onBackground = c.text,
            surface = c.background,
            onSurface = c.text,
            surfaceVariant = c.card,
            onSurfaceVariant = c.textMuted,
            surfaceContainerLowest = c.background,
            surfaceContainerLow = c.card,
            surfaceContainer = c.card,
            surfaceContainerHigh = c.card,
            surfaceContainerHighest = c.card,
            outline = Color(0x33FFFFFF),
            outlineVariant = c.cardBorder,
            // 경고·오류는 빨강 대신 테마에 맞춘 노랑
            error = c.warning,
            onError = Color(0xFF1A1206),
            errorContainer = c.card,
            onErrorContainer = c.warning,
        )
    }

/** 숫자와 제목은 굵게(시안처럼 Black·ExtraBold) */
private val BbeonTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontWeight = FontWeight.Black),
        displayMedium = displayMedium.copy(fontWeight = FontWeight.Black),
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Black),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Black),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Black),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.ExtraBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Bold),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.Bold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.ExtraBold),
    )
}

/** 시안의 둥근 카드(22~26dp) */
private val BbeonShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
)

private val LocalBbeonColors = staticCompositionLocalOf { LimeColors }

object BbeonTheme {
    val colors: BbeonColors
        @Composable get() = LocalBbeonColors.current
}

/**
 * 고른 색을 SharedPreferences에 저장하고, 바뀌면 열려 있는 화면(메인, 알람 화면)에 바로 반영한다.
 */
object ThemeStore {
    private const val PREFS = "theme"
    private const val KEY_PALETTE = "palette"
    private var flow: MutableStateFlow<AppPalette>? = null

    fun palette(context: Context): StateFlow<AppPalette> = flowOf(context).asStateFlow()

    fun set(context: Context, palette: AppPalette) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putString(KEY_PALETTE, palette.name) }
        flowOf(context).value = palette
    }

    @Synchronized
    private fun flowOf(context: Context): MutableStateFlow<AppPalette> = flow ?: run {
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PALETTE, null)
        MutableStateFlow(AppPalette.entries.firstOrNull { it.name == saved } ?: AppPalette.LIME)
            .also { flow = it }
    }
}

/**
 * 사용자가 고른 [AppPalette]로 테마를 입힌다. 라임은 어두운 테마, 핑크는 밝은 테마다.
 * 밝은 테마에서는 상태 바·내비게이션 바 아이콘을 어둡게 바꾼다.
 */
@Composable
fun SleepAlarmTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val palette by remember { ThemeStore.palette(context) }.collectAsState()
    val colors = palette.colors()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = colors.isLight
                isAppearanceLightNavigationBars = colors.isLight
            }
            window.setBackgroundDrawable(ColorDrawable(colors.background.toArgb()))
            // 다음에 앱을 열 때 시작 화면(아이콘 화면) 배경도 고른 테마 색으로 띄운다. Android 13부터 된다
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.splashScreen.setSplashScreenTheme(
                    if (colors.isLight) R.style.Theme_Sleepalarm_Light else R.style.Theme_Sleepalarm
                )
            }
        }
    }

    CompositionLocalProvider(LocalBbeonColors provides colors) {
        MaterialTheme(
            colorScheme = colorSchemeOf(colors),
            typography = BbeonTypography,
            shapes = BbeonShapes,
            content = content,
        )
    }
}
