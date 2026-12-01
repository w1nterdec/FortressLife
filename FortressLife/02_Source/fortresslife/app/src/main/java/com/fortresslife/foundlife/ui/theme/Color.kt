package com.fortresslife.foundlife.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 极简数据色板（v3.0 Phase A）。
 *
 * 基底只有中性黑/白/灰，强调色只出现在交互细节与数据高亮；
 * 绿/黄/红保留为状态语义色，不再承担品牌色。
 *
 * 约束：
 * - 原色 Green / Yellow / Red / Stone 只用于插画、状态条等图形层。
 * - *Ink 系列是同色相加深版，专供文字与线形图标，保证正文对比度达 AA。
 * - Soft 系列是状态胶囊与提示卡的浅底。
 * - Line 是装饰分隔线；LineStrong 是输入框、可交互控件边界，需达 3:1。
 * - 十六进制只允许出现在本文件、DarkColor.kt 与 Art.kt。
 *
 * 改动前请先跑 UiDesignGuardTest：它按 WCAG 相对亮度公式确定性校验所有组合。
 */
object FortressPalette {
    // ---- 中性底与文字 ----
    val Paper = Color(0xFFFAFAFA)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceAlt = Color(0xFFF4F4F5)
    val Ink = Color(0xFF09090B)
    val InkSoft = Color(0xFF52525B)
    val Line = Color(0xFFE4E4E7)
    val LineStrong = Color(0xFF71717A)

    // ---- 数据层别名：新组件优先使用语义化命名 ----
    val DataCanvas = Paper
    val DataSurface = Surface
    val DataSunken = SurfaceAlt
    val DataInk = Ink
    val DataInkSoft = InkSoft
    val DataLine = Line
    val DataLineStrong = LineStrong

    // ---- 强调色：只用于选中态、完成圈、热力图高等级、链接与焦点 ----
    val Accent = Color(0xFF2563EB)
    val AccentSoft = Color(0xFFDBEAFE)

    // ---- 图形层：插画 / 色块 / 状态填充，不作正文色 ----
    val Green = Color(0xFF16A34A)
    val GreenSoft = Color(0xFFDCFCE7)
    val Yellow = Color(0xFFCA8A04)
    val YellowSoft = Color(0xFFFEF9C3)
    val Red = Color(0xFFDC2626)
    val RedSoft = Color(0xFFFEE2E2)

    // ---- 文字层：同色相加深，正文 / 图标 / 进度条填充都用它 ----
    val GreenInk = Color(0xFF166534)
    val YellowInk = Color(0xFF5C3A0A)
    val RedInk = Color(0xFF8B1A1A)
    val StoneInk = Color(0xFF57534E)

    /** 备份/提示横幅专用：与黄灯文字同色，保证在 YellowSoft 上达 AA */
    val BannerInk = Color(0xFF5C3A0A)

    val Stone = Color(0xFF78716C)

    // ---- 热力图 0~4 级：中性到强调蓝，不表达“失败” ----
    val Heat0 = Color(0xFFF4F4F5)
    val Heat1 = Color(0xFFDBEAFE)
    val Heat2 = Color(0xFFBFDBFE)
    val Heat3 = Color(0xFF93C5FD)
    val Heat4 = Color(0xFF2563EB)
}

object SkinPalettes {
    /** 皮肤只改这两个色，用于分区插图强调色，不参与任何业务计算 */
    fun of(skinId: String): Pair<Color, Color> = when (skinId) {
        "skin_dawn" -> Color(0xFFC2410C) to Color(0xFFFFF7ED)
        "skin_moss" -> Color(0xFF166534) to Color(0xFFECFDF5)
        "skin_ember" -> Color(0xFF9A3412) to Color(0xFFFFF7ED)
        "skin_night" -> Color(0xFF1E3A8A) to Color(0xFF0F172A)
        "skin_paper" -> Color(0xFF52525B) to Color(0xFFFAFAFA)
        else -> Color(0xFF57534E) to Color(0xFFF5F5F4)
    }
}