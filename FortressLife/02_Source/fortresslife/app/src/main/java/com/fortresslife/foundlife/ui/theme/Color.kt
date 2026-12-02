package com.fortresslife.foundlife.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 森林色板（v4.0 浅色）。
 *
 * 常量名全部保留 v3.0 的 [FortressPalette] 集合，只替换色值——守卫测试
 * `UiDesignGuardTest` 按常量名解析本文件并做 WCAG 确定性校验，改名或改断言都会破坏红线。
 *
 * 分层约定（与 Web `style.css` 一致）：
 * - [Paper] / [Surface] / [SurfaceAlt] 三种纸底；
 * - [Green] / [Yellow] / [Red] / [Stone] 只用于图形层（健康条、树冠、插画）；
 * - [GreenInk] / [YellowInk] / [RedInk] / [StoneInk] 是同色相加深版，专供文字与线形图标；
 * - [Accent] 取自 Web 的 `--green-deep`，承担主按钮底、焦点环与选中态（`--green` 只留图形层）；
 * - [Muted] / [LineStrong] 是兼容值：Web 原 `--muted #7d8f86` 在白底只有 3.42:1，
 *   按「最接近色加深」取 `#5f7268`，三种纸底分别 4.63 / 5.13 / 4.87，全部达 AA。
 *
 * 十六进制只允许出现在本文件、DarkColor.kt 与 Art.kt（守卫豁免名单）。
 * 场景专用色集中在 [ForestSceneLight]，由 `ForestTokens.kt` 组装成 `ForestSceneColors`。
 */
object FortressPalette {
    // ---- 中性底与文字 ----
    val Paper = Color(0xFFEEF5EF)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceAlt = Color(0xFFF6FAF7)
    val Ink = Color(0xFF1F2D27)
    val InkSoft = Color(0xFF4A5C53)
    val Muted = Color(0xFF5F7268)
    val Line = Color(0xFFDBE6DE)
    val LineStrong = Color(0xFF5F7268)

    // ---- 数据层别名：新组件优先使用语义化命名 ----
    val DataCanvas = Paper
    val DataSurface = Surface
    val DataSunken = SurfaceAlt
    val DataInk = Ink
    val DataInkSoft = InkSoft
    val DataLine = Line
    val DataLineStrong = LineStrong

    // ---- 强调色：主按钮 / 选中 / 焦点（白字 5.10:1） ----
    val Accent = Color(0xFF1F7D54)
    val AccentSoft = Color(0xFFD7EDE1)

    // ---- 图形层：插画 / 色块 / 状态填充，不作正文色 ----
    val Green = Color(0xFF2F9E6E)
    val GreenSoft = Color(0xFFD7EDE1)
    val Yellow = Color(0xFFC98A2E)
    val YellowSoft = Color(0xFFF8ECD6)
    val Red = Color(0xFFB4553F)
    val RedSoft = Color(0xFFF6E2DC)

    // ---- 文字层：同色相加深，正文 / 图标 / 进度条填充都用它 ----
    val GreenInk = Color(0xFF196B47)
    val YellowInk = Color(0xFF6B4A10)
    val RedInk = Color(0xFF8A3A28)
    val StoneInk = Color(0xFF5B4630)

    /** 备份 / 提示横幅专用：与黄灯文字同色，在 YellowSoft 上达 AA */
    val BannerInk = Color(0xFF6B4A10)

    val Stone = Color(0xFF8A6F4D)

    // ---- 热力图 0~4 级：森林绿梯度，替代 v3.0 的蓝色梯度 ----
    val Heat0 = Color(0xFFF6FAF7)
    val Heat1 = Color(0xFFDCEFE2)
    val Heat2 = Color(0xFFB6DFC5)
    val Heat3 = Color(0xFF6EC79A)
    val Heat4 = Color(0xFF2F9E6E)
}

/**
 * 森林场景专用色（浅色）。
 *
 * 这些颜色在 Web 里是 CSS 硬编码（非变量），按设计基准逐项移植。
 * 只在本文件、DarkColor.kt、Art.kt 允许出现十六进制；Composable 一律通过
 * `ForestSceneColors` 取值，不得直接引用本 object。
 */
object ForestSceneLight {
    val skyTop = Color(0xFFD9EDDF)
    val skyMid = Color(0xFFCFE8DA)
    val skyBottom = Color(0xFFBFE0CD)
    val hillFar = Color(0xFFB7DCC5)
    val hillMid = Color(0xFF9FD0B3)
    val hillNear = Color(0xFF86C49F)
    val sunCore = Color(0xFFFFF6D8)
    val sunEdge = Color(0xFFFFE9A8)
    val cloud = Color(0xFFFFFFFF)
    val canopy1 = Color(0xFF2F9E6E)
    val canopy2 = Color(0xFF38AB79)
    val canopy3 = Color(0xFF4CBB8A)
    val trunkTop = Color(0xFF9B7653)
    val trunkBottom = Color(0xFF7A5A3A)
    val witheredBranch = Color(0xFF8A6F52)
    val fallenLeaf = Color(0xFFC9A86A)
    val cloudAlpha = 0.60f
}

object SkinPalettes {
    /** 皮肤只改这两个色，用于分区插图强调色，不参与任何业务计算 */
    fun of(skinId: String): Pair<Color, Color> = when (skinId) {
        "skin_dawn" -> Color(0xFFB4553F) to Color(0xFFFFF7ED)
        "skin_moss" -> Color(0xFF1F7D54) to Color(0xFFECFDF5)
        "skin_ember" -> Color(0xFF9A3412) to Color(0xFFFFF7ED)
        "skin_night" -> Color(0xFF1B332A) to Color(0xFF0F172A)
        "skin_paper" -> Color(0xFF5F7268) to Color(0xFFFAFAFA)
        else -> Color(0xFF5B4630) to Color(0xFFF5F5F4)
    }
}
