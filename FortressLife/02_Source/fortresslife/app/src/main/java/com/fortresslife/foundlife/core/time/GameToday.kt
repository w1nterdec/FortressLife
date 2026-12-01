package com.fortresslife.foundlife.core.time

import androidx.compose.runtime.staticCompositionLocalOf
import java.time.LocalDate

/**
 * UI 层唯一的「今天」来源（v2.0 P2）。
 *
 * 生产路径：[MainActivity] 在 setContent 里用 ViewModel 的 `ui.today`
 * （由 [GameClock] 的可信游戏时间派生）provide 本值，整棵 Compose 树都读它。
 * 这样时间被篡改/冻结时，首页日期、日历高亮、导出文件名、纸质模板周期
 * 与关卡/结算用的是同一套口径，不再出现「游戏冻结日期 / 界面真实日期」分裂。
 *
 * **默认值只服务于独立预览与截图测试**：它们不经过 MainActivity，
 * 直接渲染单个 Screen，此时退回系统当天以保持截图内容稳定。
 * 生产构建里这个默认值永远不会被读到——唯一的读取点已被 provider 覆盖。
 * 这也是时间包里唯一一处直接取系统当天的地方；`ui/` 目录由
 * RedLineStaticTest 强制禁止直接读系统时钟。
 */
val LocalGameToday = staticCompositionLocalOf { LocalDate.now() }
