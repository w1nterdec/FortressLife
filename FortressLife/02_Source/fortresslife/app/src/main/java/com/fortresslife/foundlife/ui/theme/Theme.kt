package com.fortresslife.foundlife.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val scheme = lightColorScheme(
    primary = FortressPalette.Accent,
    onPrimary = FortressPalette.Surface,
    primaryContainer = FortressPalette.GreenSoft,
    onPrimaryContainer = FortressPalette.Ink,
    secondary = FortressPalette.Stone,
    onSecondary = FortressPalette.Surface,
    background = FortressPalette.Paper,
    onBackground = FortressPalette.Ink,
    surface = FortressPalette.Surface,
    onSurface = FortressPalette.Ink,
    surfaceVariant = FortressPalette.SurfaceAlt,
    onSurfaceVariant = FortressPalette.InkSoft,
    outline = FortressPalette.Line,
    error = FortressPalette.Red,
    onError = FortressPalette.Surface,
)

/** 深色：暗墨桌面，卡片仍保持纸质感，文字用高亮纸白。 */
private val darkScheme = darkColorScheme(
    primary = FortressDarkPalette.Accent,
    onPrimary = FortressDarkPalette.Paper,
    primaryContainer = FortressDarkPalette.SurfaceAlt,
    onPrimaryContainer = FortressDarkPalette.Ink,
    secondary = FortressDarkPalette.StoneInk,
    onSecondary = FortressDarkPalette.Paper,
    background = FortressDarkPalette.Paper,
    onBackground = FortressDarkPalette.Ink,
    surface = FortressDarkPalette.Surface,
    onSurface = FortressDarkPalette.Ink,
    surfaceVariant = FortressDarkPalette.SurfaceAlt,
    onSurfaceVariant = FortressDarkPalette.InkSoft,
    outline = FortressDarkPalette.Line,
    error = FortressDarkPalette.RedInk,
    onError = FortressDarkPalette.Paper,
)

/** 统一形状刻度：Material3 组件（Button / Dialog / Card）不再各用各的圆角。 */
private val shapes = Shapes(
    small = RoundedCornerShape(DesignTokens.Radius.Sm),
    medium = RoundedCornerShape(DesignTokens.Radius.Md),
    large = RoundedCornerShape(DesignTokens.Radius.Lg),
)

private val typography = Typography(
    displaySmall = FortressType.MetricL,
    headlineMedium = FortressType.TitleL,
    headlineSmall = FortressType.TitleM,
    titleMedium = FortressType.TitleS,
    bodyLarge = FortressType.BodyL,
    bodyMedium = FortressType.BodyM,
    bodySmall = FortressType.Micro,
    labelLarge = FortressType.LabelS,
)

@Composable
fun FortressTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // v4.0：跟随系统深浅色；显式传参便于截图测试分别锁定两种主题。
    // 两套森林色板与两套场景专用色一起注入，P0 页面只读 LocalFortressColors /
    // LocalForestSceneColors，深色下不会出现固定浅色残留。
    CompositionLocalProvider(
        LocalFortressColors provides if (darkTheme) DarkFortressColors else LightFortressColors,
        LocalForestSceneColors provides if (darkTheme) DarkForestScene else LightForestScene,
        LocalZoneTreeColors provides if (darkTheme) DarkZoneTreeColors else LightZoneTreeColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) darkScheme else scheme,
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}
