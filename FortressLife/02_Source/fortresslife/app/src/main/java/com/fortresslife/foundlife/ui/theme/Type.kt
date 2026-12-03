package com.fortresslife.foundlife.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.fortresslife.foundlife.R

/**
 * 奶油岛屿字级（v5.0）。
 *
 * 原则：
 * - 标题用衬线（Noto Serif SC Black 900），正文用无衬线（Noto Sans SC），数字用 Manrope ExtraBold 800。
 * - 设计稿字阶五级 [21 / 15.5 / 13.5 / 12 / 10.5] 落到本文件的档位：
 *   [TitleL] 21sp（display，Serif Black）、[TitleM] 15.5sp（Serif Black）、
 *   [BodyM] 13.5sp 行高 1.8 倍（24.3sp）、[LabelS] 12sp、[Micro] 10.5sp。
 * - 数字三档（[MetricL] / [MetricM] / [MetricS]）只换 Manrope 字族，字号与 tnum 保持不变。
 * - 不使用装饰性字重堆叠；层级靠字号、字重与留白建立。
 */
object FortressType {

    /**
     * 中文正文与标题：Noto Sans SC 子集（OFL）。
     *
     * 子集只包含 App 内出现过的字符，缺失字形由系统 CJK 字体回退，
     * 因此不会因为内容扩充而出现豆腐块。字体文件见 res/font 与 04_Docs/licenses。
     */
    private val Sans = FontFamily(
        Font(R.font.noto_sans_sc_regular, FontWeight.Normal),
        Font(R.font.noto_sans_sc_medium, FontWeight.Medium),
        Font(R.font.noto_sans_sc_bold, FontWeight.Bold),
    )

    /** 数字与数据标签：Manrope ExtraBold 子集（OFL），等宽数字便于纵向对齐。 */
    private val Manrope = FontFamily(
        Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
    )

    /** 标题衬线：Noto Serif SC Black 子集（OFL），仅 display 与次级标题使用。 */
    private val Serif = FontFamily(
        Font(R.font.noto_serif_sc_black, FontWeight.Black),
    )

    val MetricL = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontFeatureSettings = "tnum",
    )

    val MetricM = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        fontFeatureSettings = "tnum",
    )

    val MetricS = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    )

    val TitleL = TextStyle(
        fontFamily = Serif,
        fontWeight = FontWeight.Black,
        fontSize = 21.sp,
        lineHeight = 28.sp,
    )

    val TitleM = TextStyle(
        fontFamily = Serif,
        fontWeight = FontWeight.Black,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
    )

    // 子集只有 Normal/Medium/Bold 三个字重文件，SemiBold 会静默回落，用 Bold
    val TitleS = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )

    val BodyL = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
    )

    val BodyM = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 24.3.sp,
    )

    val LabelS = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    )

    val Micro = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp,
        lineHeight = 14.3.sp,
    )

    val NavLabel = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
}
