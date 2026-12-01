package com.example.smartfridge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.example.smartfridge.R
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 設計語彙參考 Jitter 動態樣板：粗黑緊排的大字、膠囊按鈕、平面粉彩色塊、彈簧動畫。
 * 主色依計劃書用深綠＋淺灰綠背景，文字一律深色高對比。
 */
object FC {
    val Ink = Color(0xFF0F1F18)
    val Forest = Color(0xFF1D4A37)
    val ForestDeep = Color(0xFF12301F)
    val Lime = Color(0xFFC8F169)
    val LimeDeep = Color(0xFF9BCB2E)
    val Bg = Color(0xFFEDF1EA)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceAlt = Color(0xFFE2E8DE)
    val Line = Color(0xFFD3DBCF)
    val Muted = Color(0xFF4E5B53)      // 在 Bg 上對比約 6:1

    val Mint = Color(0xFFCDEFD8); val MintInk = Color(0xFF125A31)
    val Butter = Color(0xFFFFE6A0); val ButterInk = Color(0xFF6A4700)
    val Coral = Color(0xFFFFCABE); val CoralInk = Color(0xFF9C2614)
    val Lavender = Color(0xFFDCD3FF); val LavenderInk = Color(0xFF3B2A88)
    val Sky = Color(0xFFCFE4FF); val SkyInk = Color(0xFF173F6E)
    val Peach = Color(0xFFFFDCC4); val PeachInk = Color(0xFF7A3A10)
    val Stone = Color(0xFFE0E3DE); val StoneInk = Color(0xFF2E3532)

    // 標題區漸層與毛玻璃
    val HeaderTop = Color(0xFF1F5C47)
    val HeaderBottom = Color(0xFF153F31)
    val Glass = Color(0x1FFFFFFF)
    val GlassLine = Color(0x40FFFFFF)
    val Frost = Color(0xF0DCE6DF)

    // 食材卡片整張底色（依燈號）與狀態膠囊
    val CardExpired = Color(0xFFB4B6BB); val PillExpired = Color(0xFF14231C)
    val CardRed = Color(0xFFF9D3D7); val PillRed = Color(0xFFF4B3B9); val InkRed = Color(0xFFB21F2C)
    val CardYellow = Color(0xFFFCEBC1); val PillYellow = Color(0xFFF5D68A); val InkYellow = Color(0xFF8A5800)
    val CardGreen = Color(0xFFD5EFDC); val PillGreen = Color(0xFFB3E2C0); val InkGreen = Color(0xFF1F7A43)
    val CardUnknown = Color(0xFFE5E8E3)
    val StatGray = Color(0xFF7F848A)
}

/** 中英文一律 Noto Sans TC（可變字型，一個檔涵蓋所有字重）。 */
@OptIn(ExperimentalTextApi::class)
val NotoSansTC = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(R.font.noto_sans_tc, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    }
)

/** 高齡模式：字放大約 1.35 倍、按鈕更高；sp 單位會再配合系統字級設定。 */
val LocalSenior = staticCompositionLocalOf { false }

object Dims {
    val buttonHeight: Dp @Composable get() = if (LocalSenior.current) 64.dp else 52.dp
    val touch: Dp @Composable get() = if (LocalSenior.current) 56.dp else 48.dp
    val gutter = 20.dp
}

@Composable
fun FreshTheme(senior: Boolean, content: @Composable () -> Unit) {
    val s = if (senior) 1.35f else 1f
    fun st(size: Float, weight: FontWeight, track: Float = 0f, line: Float = size * 1.25f) =
        TextStyle(fontFamily = NotoSansTC, fontSize = (size * s).sp, fontWeight = weight, letterSpacing = track.sp, lineHeight = (line * s).sp)

    val base = Typography()
    val typography = Typography(
        displaySmall = base.displaySmall.copy(fontFamily = NotoSansTC),
        headlineSmall = base.headlineSmall.copy(fontFamily = NotoSansTC),
        titleSmall = base.titleSmall.copy(fontFamily = NotoSansTC),
        displayLarge = st(46f, FontWeight.Bold, -1.8f, 48f),
        displayMedium = st(36f, FontWeight.Bold, -1.2f, 40f),
        headlineLarge = st(30f, FontWeight.Bold, -0.8f, 34f),
        headlineMedium = st(25f, FontWeight.SemiBold, -0.5f, 30f),
        titleLarge = st(21f, FontWeight.SemiBold, -0.3f, 27f),
        titleMedium = st(18f, FontWeight.Medium, 0f, 24f),
        bodyLarge = st(17f, FontWeight.Normal, 0f, 25f),
        bodyMedium = st(15f, FontWeight.Normal, 0f, 22f),
        bodySmall = st(13.5f, FontWeight.Normal, 0f, 19f),
        labelLarge = st(16f, FontWeight.Medium),
        labelMedium = st(14f, FontWeight.Medium),
        labelSmall = st(12.5f, FontWeight.Medium),
    )
    val colors = lightColorScheme(
        primary = FC.Forest, onPrimary = Color.White,
        primaryContainer = FC.Mint, onPrimaryContainer = FC.MintInk,
        secondary = FC.Lime, onSecondary = FC.Ink,
        secondaryContainer = FC.Lime, onSecondaryContainer = FC.Ink,
        tertiary = FC.LavenderInk, tertiaryContainer = FC.Lavender,
        background = FC.Bg, onBackground = FC.Ink,
        surface = FC.Surface, onSurface = FC.Ink,
        surfaceVariant = FC.SurfaceAlt, onSurfaceVariant = FC.Muted,
        surfaceContainer = FC.Surface, surfaceContainerHigh = FC.Surface, surfaceContainerLow = FC.Surface,
        surfaceContainerHighest = FC.SurfaceAlt,
        outline = FC.Muted, outlineVariant = FC.Line,
        error = FC.CoralInk, errorContainer = FC.Coral, onErrorContainer = FC.CoralInk,
    )
    CompositionLocalProvider(LocalSenior provides senior) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
