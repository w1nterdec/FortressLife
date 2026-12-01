package com.fortresslife.foundlife.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 新界面使用的主题感知色板。
 *
 * 旧页面仍直接引用 [FortressPalette]；新页面通过 [LocalFortressColors]
 * 同时拿到浅色/深色值，避免深色模式只剩背景变色。后续逐屏迁移时再统一替换。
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
)

val LocalFortressColors = staticCompositionLocalOf { LightFortressColors }