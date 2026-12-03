package com.fortresslife.foundlife.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 六分区树色令牌（v5.0 P2）。
 *
 * 本文件**只引用** [ZoneTreeLight] / [ZoneTreeDark] 的常量，不写任何 `Color(0x...)`
 * 字面量（`UiDesignGuardTest` 会扫描整个 ui/）。每分区两个色（primary 主填充 /
 * secondary 上缘或下缘辅助），外加树干与四个点缀色（月 / 果 / 花点 / 星）。
 * 三套主题同形异色：雾岭青瓷接入时只需新增一套 `ZoneTreeLight` 变体。
 */
@Immutable
data class ZoneTreeColors(
    val trunk: Color,
    val sleepPrimary: Color,
    val sleepSecondary: Color,
    val strengthPrimary: Color,
    val strengthSecondary: Color,
    val nutritionPrimary: Color,
    val nutritionSecondary: Color,
    val surfacePrimary: Color,
    val surfaceSecondary: Color,
    val mindPrimary: Color,
    val mindSecondary: Color,
    val posturePrimary: Color,
    val postureSecondary: Color,
    val moon: Color,
    val fruit: Color,
    val flowerDot: Color,
    val star: Color,
)

/** 浅色树色实例：全部引用 [ZoneTreeLight]。 */
val LightZoneTreeColors = ZoneTreeColors(
    trunk = ZoneTreeLight.trunk,
    sleepPrimary = ZoneTreeLight.sleepPrimary,
    sleepSecondary = ZoneTreeLight.sleepSecondary,
    strengthPrimary = ZoneTreeLight.strengthPrimary,
    strengthSecondary = ZoneTreeLight.strengthSecondary,
    nutritionPrimary = ZoneTreeLight.nutritionPrimary,
    nutritionSecondary = ZoneTreeLight.nutritionSecondary,
    surfacePrimary = ZoneTreeLight.surfacePrimary,
    surfaceSecondary = ZoneTreeLight.surfaceSecondary,
    mindPrimary = ZoneTreeLight.mindPrimary,
    mindSecondary = ZoneTreeLight.mindSecondary,
    posturePrimary = ZoneTreeLight.posturePrimary,
    postureSecondary = ZoneTreeLight.postureSecondary,
    moon = ZoneTreeLight.moon,
    fruit = ZoneTreeLight.fruit,
    flowerDot = ZoneTreeLight.flowerDot,
    star = ZoneTreeLight.star,
)

/** 深色树色实例：全部引用 [ZoneTreeDark]。 */
val DarkZoneTreeColors = ZoneTreeColors(
    trunk = ZoneTreeDark.trunk,
    sleepPrimary = ZoneTreeDark.sleepPrimary,
    sleepSecondary = ZoneTreeDark.sleepSecondary,
    strengthPrimary = ZoneTreeDark.strengthPrimary,
    strengthSecondary = ZoneTreeDark.strengthSecondary,
    nutritionPrimary = ZoneTreeDark.nutritionPrimary,
    nutritionSecondary = ZoneTreeDark.nutritionSecondary,
    surfacePrimary = ZoneTreeDark.surfacePrimary,
    surfaceSecondary = ZoneTreeDark.surfaceSecondary,
    mindPrimary = ZoneTreeDark.mindPrimary,
    mindSecondary = ZoneTreeDark.mindSecondary,
    posturePrimary = ZoneTreeDark.posturePrimary,
    postureSecondary = ZoneTreeDark.postureSecondary,
    moon = ZoneTreeDark.moon,
    fruit = ZoneTreeDark.fruit,
    flowerDot = ZoneTreeDark.flowerDot,
    star = ZoneTreeDark.star,
)

/** 由 [FortressTheme] 按深浅色注入；独立预览/截图测试回落到浅色树色。 */
val LocalZoneTreeColors = staticCompositionLocalOf { LightZoneTreeColors }
