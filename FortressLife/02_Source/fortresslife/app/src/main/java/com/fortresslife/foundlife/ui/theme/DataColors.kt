package com.fortresslife.foundlife.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 主题感知色板（v4.0 森林）。
 *
 * 原有 25 个字段名与顺序**不删不改名**；末尾追加 `muted` / `greenDeep` / `scene` 三个字段
 * （均带默认值，保证任何历史位置参数调用仍然编译）。由 `FortressTheme` 的
 * `CompositionLocalProvider` 按 `isSystemInDarkTheme()` 注入浅色或深色实例。
 *
 * 旧页面若仍直接引用 [FortressPalette] 会固定在浅色；P0 页面已改为读取
 * `LocalFortressColors.current.*`，深色下无浅色残留。
 */
@Immutable
data class FortressColors(
    val canvas: Color,
    val surface: Color,
    val sunken: Color,
    val ink: Color,
    val inkSoft: Color,
    val line: Color,
    val lineStrong: Color,
    val accent: Color,
    val accentSoft: Color,
    val green: Color,
    val greenSoft: Color,
    val yellow: Color,
    val yellowSoft: Color,
    val red: Color,
    val redSoft: Color,
    val greenInk: Color,
    val yellowInk: Color,
    val redInk: Color,
    val stoneInk: Color,
    val stone: Color,
    val heat0: Color,
    val heat1: Color,
    val heat2: Color,
    val heat3: Color,
    val heat4: Color,
    val muted: Color = inkSoft,
    val greenDeep: Color = accent,
    val scene: ForestSceneColors = LightForestScene,
    val btnGradStart: Color = accent,
    val btnGradEnd: Color = accent,
    val btnText: Color = surface,
    val chipSelectedBg: Color = ink,
    val chipSelectedText: Color = canvas,
)

val LightFortressColors = FortressColors(
    canvas = FortressPalette.Paper,
    surface = FortressPalette.Surface,
    sunken = FortressPalette.SurfaceAlt,
    ink = FortressPalette.Ink,
    inkSoft = FortressPalette.InkSoft,
    line = FortressPalette.Line,
    lineStrong = FortressPalette.LineStrong,
    accent = FortressPalette.Accent,
    accentSoft = FortressPalette.AccentSoft,
    green = FortressPalette.Green,
    greenSoft = FortressPalette.GreenSoft,
    yellow = FortressPalette.Yellow,
    yellowSoft = FortressPalette.YellowSoft,
    red = FortressPalette.Red,
    redSoft = FortressPalette.RedSoft,
    greenInk = FortressPalette.GreenInk,
    yellowInk = FortressPalette.YellowInk,
    redInk = FortressPalette.RedInk,
    stoneInk = FortressPalette.StoneInk,
    stone = FortressPalette.Stone,
    heat0 = FortressPalette.Heat0,
    heat1 = FortressPalette.Heat1,
    heat2 = FortressPalette.Heat2,
    heat3 = FortressPalette.Heat3,
    heat4 = FortressPalette.Heat4,
    muted = FortressPalette.Muted,
    greenDeep = FortressPalette.Accent,
    scene = LightForestScene,
    btnGradStart = FortressPalette.ButtonGradStart,
    btnGradEnd = FortressPalette.ButtonGradEnd,
    btnText = FortressPalette.ButtonText,
    chipSelectedBg = FortressPalette.ChipSelectedBg,
    chipSelectedText = FortressPalette.ChipSelectedText,
)

val DarkFortressColors = FortressColors(
    canvas = FortressDarkPalette.Paper,
    surface = FortressDarkPalette.Surface,
    sunken = FortressDarkPalette.SurfaceAlt,
    ink = FortressDarkPalette.Ink,
    inkSoft = FortressDarkPalette.InkSoft,
    line = FortressDarkPalette.Line,
    lineStrong = FortressDarkPalette.LineStrong,
    accent = FortressDarkPalette.Accent,
    accentSoft = FortressDarkPalette.AccentSoft,
    green = FortressDarkPalette.Green,
    greenSoft = FortressDarkPalette.GreenSoft,
    yellow = FortressDarkPalette.Yellow,
    yellowSoft = FortressDarkPalette.YellowSoft,
    red = FortressDarkPalette.Red,
    redSoft = FortressDarkPalette.RedSoft,
    greenInk = FortressDarkPalette.GreenInk,
    yellowInk = FortressDarkPalette.YellowInk,
    redInk = FortressDarkPalette.RedInk,
    stoneInk = FortressDarkPalette.StoneInk,
    stone = FortressDarkPalette.Stone,
    heat0 = FortressDarkPalette.Heat0,
    heat1 = FortressDarkPalette.Heat1,
    heat2 = FortressDarkPalette.Heat2,
    heat3 = FortressDarkPalette.Heat3,
    heat4 = FortressDarkPalette.Heat4,
    muted = FortressDarkPalette.Muted,
    greenDeep = FortressDarkPalette.Accent,
    scene = DarkForestScene,
    btnGradStart = FortressDarkPalette.ButtonGradStart,
    btnGradEnd = FortressDarkPalette.ButtonGradEnd,
    btnText = FortressDarkPalette.ButtonText,
    chipSelectedBg = FortressDarkPalette.ChipSelectedBg,
    chipSelectedText = FortressDarkPalette.ChipSelectedText,
)

val LocalFortressColors = staticCompositionLocalOf { LightFortressColors }
