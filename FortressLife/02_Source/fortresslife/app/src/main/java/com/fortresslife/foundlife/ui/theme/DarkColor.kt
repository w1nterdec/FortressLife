package com.fortresslife.foundlife.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 森林色板（v4.0 深色）。
 *
 * 深墨底 + 亮纸白文字；强调色在深色下提亮到 `--green-deep` 的深色值 `#79d3a7`。
 * 所有文字色在 Paper / Surface / SurfaceAlt 三种底上达到 4.5:1，
 * 由 `UiDesignGuardTest` 确定性校验；改色请先跑该用例。
 *
 * 单独成文件是为了让守卫测试能按文件分别解析浅色与深色，避免同名常量互相覆盖。
 */
object FortressDarkPalette {
    val Paper = Color(0xFF101916)
    val Surface = Color(0xFF182420)
    val SurfaceAlt = Color(0xFF1D2B26)
    val Ink = Color(0xFFE8F1EC)
    val InkSoft = Color(0xFFB9C9C0)
    val Muted = Color(0xFF8BA096)
    val Line = Color(0xFF2A3A33)
    val LineStrong = Color(0xFF8BA096)

    val DataCanvas = Paper
    val DataSurface = Surface
    val DataSunken = SurfaceAlt
    val DataInk = Ink
    val DataInkSoft = InkSoft
    val DataLine = Line
    val DataLineStrong = LineStrong

    val Accent = Color(0xFF79D3A7)
    val AccentSoft = Color(0xFF1E3A2E)

    val Green = Color(0xFF4FBF8A)
    val GreenSoft = Color(0xFF1E3A2E)
    val Yellow = Color(0xFFE0AA5B)
    val YellowSoft = Color(0xFF3A2F1C)
    val Red = Color(0xFFD9826C)
    val RedSoft = Color(0xFF3A2420)

    val GreenInk = Color(0xFF79D3A7)
    val YellowInk = Color(0xFFE0AA5B)
    val RedInk = Color(0xFFD9826C)
    val StoneInk = Color(0xFFC2A780)
    val BannerInk = Color(0xFFE0AA5B)
    val Stone = Color(0xFFC2A780)

    // 热力图 0~4 级：深色下从暗槽到亮森林绿（不再使用蓝色梯度）
    val Heat0 = Color(0xFF1D2B26)
    val Heat1 = Color(0xFF244739)
    val Heat2 = Color(0xFF2F6A4D)
    val Heat3 = Color(0xFF42986D)
    val Heat4 = Color(0xFF4FBF8A)
}

/**
 * 森林场景专用色（深色）。
 *
 * 天空、山丘、太阳、云都有独立深色值；树冠与树干不随深色变化（与 Web 一致）。
 * 只在本文件、Color.kt、Art.kt 允许出现十六进制。
 */
object ForestSceneDark {
    val skyTop = Color(0xFF0D1A15)
    val skyMid = Color(0xFF12231B)
    val skyBottom = Color(0xFF16291F)
    val hillFar = Color(0xFF1B332A)
    val hillMid = Color(0xFF1F3B2F)
    val hillNear = Color(0xFF244637)
    val sunCore = Color(0xFFF6F0D0)
    val sunEdge = Color(0xFFF6F0D0)
    val cloud = Color(0xFFFFFFFF)
    val canopy1 = Color(0xFF2F9E6E)
    val canopy2 = Color(0xFF38AB79)
    val canopy3 = Color(0xFF4CBB8A)
    val trunkTop = Color(0xFF9B7653)
    val trunkBottom = Color(0xFF7A5A3A)
    val witheredBranch = Color(0xFF8A6F52)
    val fallenLeaf = Color(0xFFC9A86A)
    val cloudAlpha = 0.12f
}
