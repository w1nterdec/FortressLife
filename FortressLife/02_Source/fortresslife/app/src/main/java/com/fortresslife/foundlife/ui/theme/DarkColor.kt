package com.fortresslife.foundlife.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 暮色书房色板（v5.0 深色，与奶油岛屿同键名全量）。
 *
 * 深墨紫底 + 燕麦纸白文字；品牌色在深色下转为琥珀 #D9A05F（无辉光、无霓虹）。
 * 所有文字色在 Paper / Surface / SurfaceAlt 三种底上达到 4.5:1，
 * 由 `UiDesignGuardTest` 确定性校验；改色请先跑该用例。
 *
 * 设计稿原值调整一处：RedInk #D9826C 在新 tint 底 #3A3547 上仅 4.13:1，
 * 提亮 8% 为 #DC8C78（4.53 / 5.36 / 6.14），图形层 Red 保持原值不动。
 *
 * 单独成文件是为了让守卫测试能按文件分别解析浅色与深色，避免同名常量互相覆盖。
 */
object FortressDarkPalette {
    val Paper = Color(0xFF23202B)
    val Surface = Color(0xFF2E2A38)
    val SurfaceAlt = Color(0xFF3A3547)
    val Ink = Color(0xFFF3ECDD)
    val InkSoft = Color(0xFFA79FB4)
    val Muted = Color(0xFF7D7690)
    val Line = Color(0xFF453F55)
    val LineStrong = Color(0xFF7D7690)

    val DataCanvas = Paper
    val DataSurface = Surface
    val DataSunken = SurfaceAlt
    val DataInk = Ink
    val DataInkSoft = InkSoft
    val DataLine = Line
    val DataLineStrong = LineStrong

    val Accent = Color(0xFFD9A05F)
    val AccentSoft = Color(0xFF1E3A2E)

    val Green = Color(0xFF4FBF8A)
    val GreenSoft = Color(0xFF1E3A2E)
    val Yellow = Color(0xFFE0AA5B)
    val YellowSoft = Color(0xFF3A2F1C)
    val Red = Color(0xFFD9826C)
    val RedSoft = Color(0xFF3A2420)

    val GreenInk = Color(0xFF79D3A7)
    val YellowInk = Color(0xFFE0AA5B)
    val RedInk = Color(0xFFDC8C78)
    val StoneInk = Color(0xFFC2A780)
    val BannerInk = Color(0xFFE0AA5B)
    val Stone = Color(0xFFC2A780)

    // ---- 设计稿补充色：进度轨道 / 勾选，供后续组件阶段消费 ----
    val Track = Color(0xFF453F55)
    val Check = Color(0xFF5B5470)

    // ---- P1 主按钮渐变（深色转琥珀）与 Chip 选中态（深色反转为燕麦底） ----
    val ButtonGradStart = Color(0xFFE8B877)
    val ButtonGradEnd = Color(0xFFCF9450)
    val ButtonText = Color(0xFF33241A)
    val ChipSelectedBg = Color(0xFFF7EFDD)
    val ChipSelectedText = Color(0xFF2F2A24)

    // 热力图 0~4 级：深色下从暗槽到亮森林绿（设计稿未给出暮色书房版，沿用）
    val Heat0 = Color(0xFF1D2B26)
    val Heat1 = Color(0xFF244739)
    val Heat2 = Color(0xFF2F6A4D)
    val Heat3 = Color(0xFF42986D)
    val Heat4 = Color(0xFF4FBF8A)
}

/**
 * 森林场景专用色（深色）。
 *
 * 暮色书房设计稿未给出天空 / 山丘的新值，P0 保持森林场景原色不动。
 * 树冠与树干不随深色变化（与 Web 一致）。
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

/**
 * 六分区树色（暮色书房，P2）。
 *
 * 与奶油岛屿形态完全相同，只换填充色：树干提亮为 #A98A68；
 * 力量底层与营养下缘用 P0 深色分区值 #D69A7C / #82BD94，其余沿用浅色树色。
 */
object ZoneTreeDark {
    val trunk = Color(0xFFA98A68)
    val sleepPrimary = Color(0xFF8FB0C9)
    val sleepSecondary = Color(0xFFA9C2D4)
    val strengthPrimary = Color(0xFFD69A7C)
    val strengthSecondary = Color(0xFFEEC0AB)
    val nutritionPrimary = Color(0xFFB3CDB0)
    val nutritionSecondary = Color(0xFF82BD94)
    val surfacePrimary = Color(0xFFDFBD6D)
    val surfaceSecondary = Color(0xFFECD28E)
    val mindPrimary = Color(0xFFB7A6D6)
    val mindSecondary = Color(0xFFCFC3E4)
    val posturePrimary = Color(0xFFBCC9A6)
    val postureSecondary = Color(0xFFA3B489)
    val moon = Color(0xFFF2D492)
    val fruit = Color(0xFFDD7A52)
    val flowerDot = Color(0xFFFFF7E2)
    val star = Color(0xFFE9B949)
}
