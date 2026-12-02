package com.fortresslife.foundlife.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.fortresslife.foundlife.data.content.ContentBundle

/**
 * v4.0 森林视觉令牌。
 *
 * 本文件**只引用** [FortressPalette] / [FortressDarkPalette] / [ForestSceneLight] /
 * [ForestSceneDark] 的常量，不写任何 `Color(0x...)` 字面量（`UiDesignGuardTest` 会扫描整个 ui/）。
 * 17 个语义令牌与 Web `style.css` 的 CSS 变量一一对应，见 02-Design.md §3.1。
 */
@Immutable
data class ForestTokens(
    val bg: Color,
    val bg2: Color,
    val surface: Color,
    val surface2: Color,
    val ink: Color,
    val ink2: Color,
    val muted: Color,
    val line: Color,
    val green: Color,
    val greenDeep: Color,
    val greenSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val red: Color,
    val redSoft: Color,
    val stone: Color,
    /** 大浮层阴影的色调；Compose 用 shadow(elevation) + spotColor 近似 Web 的 --shadow */
    val shadowTint: Color,
)

/** 浅色令牌实例：全部引用 [FortressPalette]。 */
val LightForestTokens = ForestTokens(
    bg = FortressPalette.Paper,
    bg2 = FortressPalette.SurfaceAlt,
    surface = FortressPalette.Surface,
    surface2 = FortressPalette.SurfaceAlt,
    ink = FortressPalette.Ink,
    ink2 = FortressPalette.InkSoft,
    muted = FortressPalette.Muted,
    line = FortressPalette.Line,
    green = FortressPalette.Green,
    greenDeep = FortressPalette.Accent,
    greenSoft = FortressPalette.GreenSoft,
    amber = FortressPalette.Yellow,
    amberSoft = FortressPalette.YellowSoft,
    red = FortressPalette.Red,
    redSoft = FortressPalette.RedSoft,
    stone = FortressPalette.Stone,
    shadowTint = FortressPalette.Ink,
)

/** 深色令牌实例：全部引用 [FortressDarkPalette]。 */
val DarkForestTokens = ForestTokens(
    bg = FortressDarkPalette.Paper,
    bg2 = FortressDarkPalette.SurfaceAlt,
    surface = FortressDarkPalette.Surface,
    surface2 = FortressDarkPalette.SurfaceAlt,
    ink = FortressDarkPalette.Ink,
    ink2 = FortressDarkPalette.InkSoft,
    muted = FortressDarkPalette.Muted,
    line = FortressDarkPalette.Line,
    green = FortressDarkPalette.Green,
    greenDeep = FortressDarkPalette.Accent,
    greenSoft = FortressDarkPalette.GreenSoft,
    amber = FortressDarkPalette.Yellow,
    amberSoft = FortressDarkPalette.YellowSoft,
    red = FortressDarkPalette.Red,
    redSoft = FortressDarkPalette.RedSoft,
    stone = FortressDarkPalette.Stone,
    shadowTint = FortressDarkPalette.Paper,
)

/**
 * 场景专用色（Web CSS 中硬编码的那一组）。
 *
 * `cloudAlpha` 是 Web `rgba(255,255,255,.6)` / `rgba(255,255,255,.12)` 的 alpha，
 * 与 [cloud] 配合使用；深浅色各一套，树冠与树干不随深色变化。
 */
@Immutable
data class ForestSceneColors(
    val skyGradient: List<Color>,
    val hillFar: Color,
    val hillMid: Color,
    val hillNear: Color,
    val sunCore: Color,
    val sunEdge: Color,
    val cloud: Color,
    val cloudAlpha: Float,
    val canopy1: Color,
    val canopy2: Color,
    val canopy3: Color,
    val trunkTop: Color,
    val trunkBottom: Color,
    val witheredBranch: Color,
    val fallenLeaf: Color,
)

val LightForestScene = ForestSceneColors(
    skyGradient = listOf(
        ForestSceneLight.skyTop,
        ForestSceneLight.skyMid,
        ForestSceneLight.skyBottom,
    ),
    hillFar = ForestSceneLight.hillFar,
    hillMid = ForestSceneLight.hillMid,
    hillNear = ForestSceneLight.hillNear,
    sunCore = ForestSceneLight.sunCore,
    sunEdge = ForestSceneLight.sunEdge,
    cloud = ForestSceneLight.cloud,
    cloudAlpha = ForestSceneLight.cloudAlpha,
    canopy1 = ForestSceneLight.canopy1,
    canopy2 = ForestSceneLight.canopy2,
    canopy3 = ForestSceneLight.canopy3,
    trunkTop = ForestSceneLight.trunkTop,
    trunkBottom = ForestSceneLight.trunkBottom,
    witheredBranch = ForestSceneLight.witheredBranch,
    fallenLeaf = ForestSceneLight.fallenLeaf,
)

val DarkForestScene = ForestSceneColors(
    skyGradient = listOf(
        ForestSceneDark.skyTop,
        ForestSceneDark.skyMid,
        ForestSceneDark.skyBottom,
    ),
    hillFar = ForestSceneDark.hillFar,
    hillMid = ForestSceneDark.hillMid,
    hillNear = ForestSceneDark.hillNear,
    sunCore = ForestSceneDark.sunCore,
    sunEdge = ForestSceneDark.sunEdge,
    cloud = ForestSceneDark.cloud,
    cloudAlpha = ForestSceneDark.cloudAlpha,
    canopy1 = ForestSceneDark.canopy1,
    canopy2 = ForestSceneDark.canopy2,
    canopy3 = ForestSceneDark.canopy3,
    trunkTop = ForestSceneDark.trunkTop,
    trunkBottom = ForestSceneDark.trunkBottom,
    witheredBranch = ForestSceneDark.witheredBranch,
    fallenLeaf = ForestSceneDark.fallenLeaf,
)

/** 由 [FortressTheme] 按深浅色注入；独立预览/截图测试回落到浅色场景。 */
val LocalForestSceneColors = staticCompositionLocalOf { LightForestScene }

/**
 * U-3：让 `RecordsScreen(save, onOpenReview, onOpenZone)` 在不改签名的前提下
 * 拿到只读内容包，用于石头账本里显示任务中文名。由 `FortressNavHost` 顶层 provide `vm.content`。
 * 只在本机内存传递，不涉及任何外部读取。
 */
val LocalContentBundle = staticCompositionLocalOf<ContentBundle?> { null }
