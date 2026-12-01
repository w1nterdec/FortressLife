package com.fortresslife.foundlife.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 深色极简数据色板（v3.0 Phase A）。
 *
 * 深墨底 + 亮中性文字；强调色在深色下提亮，状态色保持可读。
 * 所有文字色在 Paper / Surface / SurfaceAlt 三种底上达到 4.5:1，
 * 由 UiDesignGuardTest 确定性校验；改色请先跑该用例。
 *
 * 单独成文件是为了让守卫测试能按文件分别解析浅色与深色，避免同名常量互相覆盖。
 */
object FortressDarkPalette {
    val Paper = Color(0xFF0A0A0A)
    val Surface = Color(0xFF141414)
    val SurfaceAlt = Color(0xFF1F1F1F)
    val Ink = Color(0xFFFAFAFA)
    val InkSoft = Color(0xFFA1A1AA)
    val Line = Color(0xFF27272A)
    val LineStrong = Color(0xFF71717A)

    val DataCanvas = Paper
    val DataSurface = Surface
    val DataSunken = SurfaceAlt
    val DataInk = Ink
    val DataInkSoft = InkSoft
    val DataLine = Line
    val DataLineStrong = LineStrong

    val Accent = Color(0xFF60A5FA)
    val AccentSoft = Color(0xFF1E3A8A)

    val Green = Color(0xFF4ADE80)
    val GreenSoft = Color(0xFF052E16)
    val Yellow = Color(0xFFFACC15)
    val YellowSoft = Color(0xFF422006)
    val Red = Color(0xFFF87171)
    val RedSoft = Color(0xFF450A0A)

    val GreenInk = Color(0xFF86EFAC)
    val YellowInk = Color(0xFFFDE047)
    val RedInk = Color(0xFFFCA5A5)
    val StoneInk = Color(0xFFD6D3D1)
    val BannerInk = Color(0xFFFDE047)
    val Stone = Color(0xFFA8A29E)

    // 热力图 0~4 级：深色下从暗槽到亮蓝
    val Heat0 = Color(0xFF1F1F1F)
    val Heat1 = Color(0xFF172554)
    val Heat2 = Color(0xFF1E3A8A)
    val Heat3 = Color(0xFF1D4ED8)
    val Heat4 = Color(0xFF60A5FA)
}