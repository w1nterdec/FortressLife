package com.fortresslife.foundlife.ui.theme

import androidx.compose.ui.unit.dp

/**
 * 移动端设计系统：尺寸、圆角、触控目标、动效时长的唯一来源。
 *
 * v2.0 之前 UI 层散落着 168 处裸 dp / sp 字面量，同一个「卡片圆角」在不同屏幕
 * 出现过 14 / 16 / 18 三种值，同一个「屏幕边距」出现过 12 / 16 / 20 三种值。
 * 本文件只定义刻度，不定义颜色（见 Color.kt）与字级（见 Theme.kt）。
 *
 * 约定：
 * 1. 新增 composable 一律引用这里的刻度，不再写裸数字；存量代码按批次迁移。
 * 2. 触控目标不小于 44dp；主要操作建议用 Comfortable（48dp）。
 * 3. 动效时长只从 Motion 取，便于将来按系统「减少动态效果」偏好统一缩放。
 * 4. 所有数值都被 UiDesignGuardTest 断言，改动需同步更新验收用例。
 */
object DesignTokens {

    /** 4dp 基准栅格：所有间距必须是这里的组合，避免出现 13dp 这类零散值。 */
    object Space {
        val Xs = 4.dp
        val Sm = 8.dp
        val Md = 12.dp
        val Lg = 16.dp
        val Xl = 24.dp
        val Xxl = 32.dp
        val Xxxl = 48.dp

        /** 屏幕左右安全边距，所有页面统一 */
        val Screen = 16.dp
    }

    object Radius {
        val Xs = 4.dp
        val Sm = 8.dp
        val Md = 14.dp
        val Lg = 18.dp
        val Xl = 24.dp

        // ---- v4.0 森林：Web .scene / .panel / .sheet / .modal 的圆角 ----
        val Scene = 26.dp
        val Panel = 20.dp
        val Sheet = 26.dp
        val Modal = 22.dp

        /** RoundedCornerShape 的百分比版本，用于胶囊与全圆进度条 */
        const val PillPercent = 50
    }

    object Touch {
        /** WCAG 2.5.8 下限，也是 P2 无障碍改造时统一采用的值 */
        val Min = 44.dp
        val Comfortable = 48.dp
    }

    object Layout {
        /** 平板 / 横屏时的内容最大宽度，超出后居中，避免文字行长过长 */
        val MaxContentWidth = 600.dp
        val MinPaneWidth = 320.dp
        val BarTrackHeight = 7.dp
        val Divider = 1.dp
        val Hairline = 1.dp

        /** 极简数据：紧凑任务行与底栏 */
        val RowMin = 52.dp
        val BottomBarHeight = 64.dp

        /** 完成环 */
        val RingSize = 148.dp
        val RingStroke = 10.dp
        val RingSmallSize = 64.dp
        val RingSmallStroke = 5.dp

        /** 热力图 */
        val HeatCell = 11.dp
        val HeatGap = 3.dp
        val HeatCellLarge = 12.dp
        val HeatGapLarge = 3.dp

        /** 分区竖条 */
        val ZoneBarHeight = 56.dp
        val ZoneBarWidth = 10.dp

        // ---- v4.0 森林：Web --tabbar-h / .scene min-height ----
        val TabBarHeight = 62.dp
        val SceneMinHeight = 260.dp
        val SceneMinHeightCompact = 230.dp
    }

    object Icon {
        val Sm = 18.dp
        val Md = 24.dp
        val Lg = 32.dp
        val Nav = 22.dp
        val Glyph = 20.dp
        val Art = 150.dp
    }

    object Motion {
        const val FastMs = 150
        const val NormalMs = 250
        const val SlowMs = 400
        const val CelebrationMs = 900

        // ---- v4.0 森林：树摇晃 8s / 云漂移 60s，时长只从这里取 ----
        const val SwayMs = 8000
        const val DriftMs = 60000
    }
}
