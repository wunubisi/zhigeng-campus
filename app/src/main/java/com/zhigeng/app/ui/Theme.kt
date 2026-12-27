package com.zhigeng.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 知更的视觉语言：晨雾茶绿、暖米纸、森林墨绿、更正章的赭色。
// 0.1.1 起把大面积底色加深一档并调入一点绿，减少屏上刺眼的亮白；主色 Forest 保持不变。
val Paper = Color(0xFFDCE7D6)
val PaperDeep = Color(0xFFC5D6C4)
val SurfaceCream = Color(0xFFF9F6ED)
val Ink = Color(0xFF1C2B26)
val InkMuted = Color(0xFF4C5E54)
val InkFaint = Color(0xFF62736A)
val Forest = Color(0xFF215A46)
val ForestDeep = Color(0xFF153E31)
val ForestSoft = Color(0xFFD7E8DA)
val Ochre = Color(0xFF954B1A)
val OchreSoft = Color(0xFFFBEAD8)
val Tidal = Color(0xFF386675)
val TidalSoft = Color(0xFFE4EFF2)
val Brick = Color(0xFFA14237)
val BrickSoft = Color(0xFFFBE8E2)
val Hairline = Color(0xFFC2D2BF)
val PureWhite = Color(0xFFFFFFFF)

private val ZhiGengColors = lightColorScheme(
    primary = Forest,
    onPrimary = PureWhite,
    primaryContainer = ForestSoft,
    onPrimaryContainer = ForestDeep,
    secondary = Ochre,
    onSecondary = PureWhite,
    secondaryContainer = OchreSoft,
    onSecondaryContainer = Ink,
    tertiary = Tidal,
    onTertiary = PureWhite,
    tertiaryContainer = TidalSoft,
    onTertiaryContainer = Ink,
    background = Paper,
    onBackground = Ink,
    surface = SurfaceCream,
    onSurface = Ink,
    surfaceVariant = PaperDeep,
    onSurfaceVariant = InkMuted,
    outline = Hairline,
    outlineVariant = Hairline,
    error = Brick,
    onError = PureWhite,
    errorContainer = BrickSoft,
    onErrorContainer = Brick,
    scrim = Color(0x9911271F),
    inverseSurface = ForestDeep,
    inverseOnSurface = Paper,
    inversePrimary = Color(0xFFA9D4BC),
    surfaceContainer = SurfaceCream,
    surfaceContainerHigh = SurfaceCream,
    surfaceContainerHighest = SurfaceCream,
    surfaceContainerLow = Paper,
    surfaceContainerLowest = PureWhite,
    surfaceTint = Color.Transparent,
)

private val Serif = FontFamily.Serif
private val Sans = FontFamily.SansSerif

private val ZhiGengType = Typography(
    displayLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 58.sp),
    displayMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 48.sp),
    displaySmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 42.sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 28.sp, letterSpacing = 0.1.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.2.sp),
)

private val ZhiGengShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ZhiGengTheme(content: @Composable () -> Unit) {
    // 始终使用晨雾绿浅色主题：演示场景在教室/校园户外都有足够对比度。
    @Suppress("UNUSED_VARIABLE")
    val ignoredDark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = ZhiGengColors,
        typography = ZhiGengType,
        shapes = ZhiGengShapes,
        content = content,
    )
}
