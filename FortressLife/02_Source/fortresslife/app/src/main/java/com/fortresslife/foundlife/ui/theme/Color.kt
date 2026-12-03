package com.fortresslife.foundlife.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 奶油岛屿色板（v5.0 浅色主方案）。
 *
 * 常量名全部保留既有 [FortressPalette] 集合，只替换色值——守卫测试
 * `UiDesignGuardTest` 按常量名解析本文件并做 WCAG 确定性校验，改名或改断言都会破坏红线。
 *
 * 分层约定：
 * - [Paper] / [Surface] / [SurfaceAlt] 三种纸底（奶油底 #FFFAF0 / 岛屿 #FFFDF8 / 燕麦 tint #F7EFDD）；
 * - [Green] / [Yellow] / [Red] / [Stone] 只用于图形层（健康条、树冠、插画）；
 * - [GreenInk] / [YellowInk] / [RedInk] / [StoneInk] 是同色相加深版，专供文字与线形图标；
 * - [Accent] 是品牌绿，承担主按钮底、焦点环与选中态；警告琥珀走 [Yellow] 系，两者严格分开；
 * - 设计稿原值按 WCAG 加深的三处（保持色相，只压亮度，在三种纸底全部 ≥ 4.5:1）：
 *   sub #8A7D6B → [InkSoft] #756A5B（5.09 / 5.20 / 4.62）；
 *   accent #5F7D5E → [Accent] #567055（5.25 / 5.37 / 4.77）；
 *   品牌金 #B98A2F → [StoneInk] #856322（5.30 / 5.43 / 4.82）；
 * - faint #B3A68F → [Muted] / [LineStrong] #988D7A，交互边界线在 Paper / Surface 上 ≥ 3:1。
 *
 * 十六进制只允许出现在本文件、DarkColor.kt 与 Art.kt（守卫豁免名单）。
 * 场景专用色集中在 [ForestSceneLight]，由 `ForestTokens.kt` 组装成 `ForestSceneColors`。
 */
object FortressPalette {
    // ---- 中性底与文字 ----
    val Paper = Color(0xFFFFFAF0)
    val Surface = Color(0xFFFFFDF8)
    val SurfaceAlt = Color(0xFFF7EFDD)
    val Ink = Color(0xFF2F2A24)
    val InkSoft = Color(0xFF756A5B)
    val Muted = Color(0xFF988D7A)
    val Line = Color(0xFFE7DCC8)
    val LineStrong = Color(0xFF988D7A)

    // ---- 数据层别名：新组件优先使用语义化命名 ----
    val DataCanvas = Paper
    val DataSurface = Surface
    val DataSunken = SurfaceAlt
    val DataInk = Ink
    val DataInkSoft = InkSoft
    val DataLine = Line
    val DataLineStrong = LineStrong

    // ---- 强调色：品牌绿，主按钮 / 选中 / 焦点（Surface 反白 5.53:1） ----
    val Accent = Color(0xFF567055)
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
    val StoneInk = Color(0xFF856322)

    /** 备份 / 提示横幅专用：与黄灯文字同色，在 YellowSoft 上达 AA */
    val BannerInk = Color(0xFF6B4A10)

    /** 石头（基石）图形色：品牌金，禁止用作警告琥珀 */
    val Stone = Color(0xFFB98A2F)

    // ---- 设计稿补充色：进度轨道 / 勾选 / 陶土，供后续组件阶段消费 ----
    val Track = Color(0xFFEEE3CD)
    val Check = Color(0xFFD8C9A8)
    val Terracotta = Color(0xFFC08552)

    // ---- P1 主按钮渐变与 Chip 选中态（ButtonText 在渐变两端均 ≥ 4.5:1） ----
    // 设计稿原值 #6D8A68 上 ButtonText 仅 3.68:1，按「只加深、保色相」修到 #5F785A（4.67:1）
    val ButtonGradStart = Color(0xFF5F785A)
    val ButtonGradEnd = Color(0xFF55704F)
    val ButtonText = Color(0xFFFFFAF0)
    val ChipSelectedBg = Color(0xFF2F2A24)
    val ChipSelectedText = Color(0xFFFFFAF0)

    // ---- 热力图 0~4 级：森林绿梯度（设计稿未给出奶油岛屿版，沿用） ----
    val Heat0 = Color(0xFFF6FAF7)
    val Heat1 = Color(0xFFDCEFE2)
    val Heat2 = Color(0xFFB6DFC5)
    val Heat3 = Color(0xFF6EC79A)
    val Heat4 = Color(0xFF2F9E6E)
}

/**
 * 森林场景专用色（浅色）。
 *
 * 奶油岛屿设计稿未给出天空 / 山丘 / 树冠的新值，P0 保持森林场景原色不动。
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

/**
 * 六分区树色（奶油岛屿，P2）。
 *
 * 形态在三套主题间完全一致，只换填充色；雾岭青瓷（第三套浅色备选）接入时
 * 树干用 #7D6248，其余同本表。这些常量由 `ZoneTreeColors.kt` 组装，TreeArt 不直接引用本 object。
 */
object ZoneTreeLight {
    val trunk = Color(0xFF8A6A52)
    val sleepPrimary = Color(0xFF8FB0C9)
    val sleepSecondary = Color(0xFFA9C2D4)
    val strengthPrimary = Color(0xFFE5A98D)
    val strengthSecondary = Color(0xFFEEC0AB)
    val nutritionPrimary = Color(0xFFB3CDB0)
    val nutritionSecondary = Color(0xFF97B995)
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
