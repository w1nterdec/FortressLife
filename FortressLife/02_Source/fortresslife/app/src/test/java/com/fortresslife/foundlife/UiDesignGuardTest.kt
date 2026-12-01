package com.fortresslife.foundlife

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File
import kotlin.math.pow

/**
 * 移动端 UI 设计规范的确定性守卫。
 *
 * 与「看着差不多」的人工审美不同，这里只断言可计算、可回归的事实：
 * 文字对比度、非文本图形对比度、触控目标下限、设计刻度唯一来源。
 * 全部是纯 JVM 计算，不依赖 Android 框架、真机、截图、模型或网络，
 * 因此能像 RedLineStaticTest 一样直接挂进单元测试与 CI。
 *
 * 计算口径：WCAG 2.1 相对亮度与对比度公式，正文 4.5:1、非文本图形 3:1。
 */
class UiDesignGuardTest {

    private val mainDir: File = run {
        val direct = File("src/main")
        val fallback = File("app/src/main")
        require(direct.exists() || fallback.exists()) {
            "找不到 src/main（工作目录=${File(".").absolutePath}）"
        }
        if (direct.exists()) direct else fallback
    }
    private val javaDir = File(mainDir, "java/com/fortresslife/foundlife")
    private val themeDir = File(javaDir, "ui/theme")
    private val uiDir = File(javaDir, "ui")

    /** 直接解析 Color.kt 的十六进制常量，避免在 JVM 单测里构造 Compose 对象。 */
    private fun palette(): Map<String, String> {
        val text = File(themeDir, "Color.kt").readText()
        val re = Regex("""val\s+(\w+)\s*=\s*Color\(0xFF([0-9A-Fa-f]{6})\)""")
        return re.findAll(text).associate { it.groupValues[1] to it.groupValues[2].uppercase() }
    }

    private fun channel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(hex: String): Double {
        val r = hex.substring(0, 2).toInt(16)
        val g = hex.substring(2, 4).toInt(16)
        val b = hex.substring(4, 6).toInt(16)
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    private fun contrast(a: String, b: String): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    private fun short(v: Double): String = (kotlin.math.round(v * 100) / 100.0).toString()

    private val backgrounds = listOf("Paper", "Surface", "SurfaceAlt")

    @Test
    fun `正文与状态文字在三种纸底上都达到 AA`() {
        val c = palette()
        val foregrounds = listOf("Ink", "InkSoft", "Accent", "GreenInk", "YellowInk", "RedInk", "StoneInk")
        foregrounds.forEach { assertThat(c).containsKey(it) }
        val bad = mutableListOf<String>()
        foregrounds.forEach { fg ->
            backgrounds.forEach { bg ->
                val v = contrast(c.getValue(fg), c.getValue(bg))
                if (v < 4.5) bad += "$fg on $bg = ${short(v)}"
            }
        }
        assertThat(bad).isEmpty()
    }

    @Test
    fun `状态胶囊文字在自家浅底上达到 AA`() {
        val c = palette()
        val pairs = listOf(
            "GreenInk" to "GreenSoft",
            "YellowInk" to "YellowSoft",
            "RedInk" to "RedSoft",
            "BannerInk" to "YellowSoft",
        )
        val bad = pairs.mapNotNull { (fg, bg) ->
            val v = contrast(c.getValue(fg), c.getValue(bg))
            if (v < 4.5) "$fg on $bg = ${short(v)}" else null
        }
        assertThat(bad).isEmpty()
    }

    @Test
    fun `进度条填充与轨道底达到非文本 3 比 1`() {
        val c = palette()
        val bad = listOf("GreenInk", "YellowInk", "RedInk").mapNotNull { fg ->
            val v = contrast(c.getValue(fg), c.getValue("SurfaceAlt"))
            if (v < 3.0) "$fg on track = ${short(v)}" else null
        }
        assertThat(bad).isEmpty()
    }

    @Test
    fun `反白文字在按钮主色上达到 AA`() {
        val c = palette()
        val bad = listOf("Accent", "Red", "RedInk").mapNotNull { bg ->
            val v = contrast(c.getValue("Surface"), c.getValue(bg))
            if (v < 4.5) "Surface on $bg = ${short(v)}" else null
        }
        assertThat(bad).isEmpty()
    }

    @Test
    fun `可交互边界线在纸底上达到 3 比 1`() {
        val c = palette()
        val bad = listOf("Paper", "Surface").mapNotNull { bg ->
            val v = contrast(c.getValue("LineStrong"), c.getValue(bg))
            if (v < 3.0) "LineStrong on $bg = ${short(v)}" else null
        }
        assertThat(bad).isEmpty()
    }

    @Test
    fun `插画图形色仍能与纸底区分`() {
        val c = palette()
        // 装饰图形下限比文字宽松：产品已用 ●▲■ 与文字做冗余编码，颜色不是唯一通道。
        val bad = listOf("Green", "Yellow", "Red", "Stone").mapNotNull { fg ->
            val v = contrast(c.getValue(fg), c.getValue("Paper"))
            if (v < 2.5) "$fg on Paper = ${short(v)}" else null
        }
        assertThat(bad).isEmpty()
    }

    @Test
    fun `设计刻度唯一来源且触控目标不小于 44dp`() {
        val tokens = File(themeDir, "DesignTokens.kt").readText()
        assertThat(tokens).contains("val Min = 44.dp")
        assertThat(tokens).contains("val Comfortable = 48.dp")
        assertThat(tokens).contains("val MaxContentWidth = 600.dp")
        assertThat(tokens).contains("const val PillPercent = 50")
        assertThat(tokens).contains("const val FastMs = 150")
        // 形状刻度必须真的挂到 Theme，否则 Shapes 定义了也不生效
        assertThat(File(themeDir, "Theme.kt").readText()).contains("shapes = shapes")
    }

    @Test
    fun `UI 层禁止裸颜色字面量和不达标的图形色作文字`() {
        val problems = mutableListOf<String>()
        val bannedTextColor = Regex("""color\s*=\s*FortressPalette\.(Green|Yellow|Stone)\b""")
        uiDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            // 调色板定义与 Canvas 插画允许直接写十六进制
            if (file.name in setOf("Color.kt", "DarkColor.kt", "Art.kt")) return@forEach
            val text = file.readText()
            if (Regex("""Color\(0x[0-9A-Fa-f]{6,8}\)""").containsMatchIn(text)) {
                problems += "${file.name} 出现裸颜色字面量，请改用 FortressPalette"
            }
            bannedTextColor.findAll(text).forEach { m ->
                problems += "${file.name} 用图形色作文字：${m.value}，请改用同色 Ink 系列"
            }
        }
        assertThat(problems).isEmpty()
    }

    // ---------------- B4 / B5 / B6 防线 ----------------

    private fun darkPalette(): Map<String, String> {
        val text = File(themeDir, "DarkColor.kt").readText()
        val re = Regex("""val\s+(\w+)\s*=\s*Color\(0xFF([0-9A-Fa-f]{6})\)""")
        return re.findAll(text).associate { it.groupValues[1] to it.groupValues[2].uppercase() }
    }

    @Test
    fun `六个分区矢量插画齐全且轻量`() {
        val artDir = File(mainDir, "res/drawable-nodpi")
        val names = listOf("sleep", "strength", "nutrition", "surface", "mental", "posture")
        names.forEach { key ->
            val f = File(artDir, "zone_$key.xml")
            assertThat(f.exists()).isTrue()
            assertThat(f.length()).isLessThan(8 * 1024L)
            val body = f.readText()
            assertThat(body).contains("android:viewportWidth")
            assertThat(body).contains("<vector")
            // 纯本地矢量，不引用任何外部资源或网络地址
            assertThat(body).doesNotContain("@drawable/")
            assertThat(body).doesNotContain("android:src")
        }
    }

    @Test
    fun `深色色板同样满足 WCAG AA`() {
        val d = darkPalette()
        val fgs = listOf("Ink", "InkSoft", "GreenInk", "YellowInk", "RedInk", "StoneInk", "Accent")
        val bad = mutableListOf<String>()
        fgs.forEach { fg ->
            backgrounds.forEach { bg ->
                val v = contrast(d.getValue(fg), d.getValue(bg))
                if (v < 4.5) bad += "$fg on $bg = ${short(v)}"
            }
        }
        val edge = contrast(d.getValue("LineStrong"), d.getValue("Paper"))
        if (edge < 3.0) bad += "LineStrong on Paper = ${short(edge)}"
        val onAccent = contrast(d.getValue("Paper"), d.getValue("Accent"))
        if (onAccent < 4.5) bad += "Paper on Accent = ${short(onAccent)}"
        assertThat(bad).isEmpty()
    }

    @Test
    fun `深色主题与平板内容宽度已接入`() {
        val theme = File(themeDir, "Theme.kt").readText()
        assertThat(theme).contains("darkColorScheme(")
        assertThat(theme).contains("darkTheme: Boolean")
        val activity = File(javaDir, "MainActivity.kt").readText()
        assertThat(activity).contains("MaterialTheme.colorScheme.background")
        assertThat(activity).contains("DesignTokens.Layout.MaxContentWidth")
        assertThat(File(uiDir, "art/Art.kt").readText()).contains("zoneBase(zone)")
    }

    @Test
    fun `截图 golden 基线机制已接入且时间固定`() {
        val testDir = File(mainDir.parentFile, "test/java/com/fortresslife/foundlife/screenshot")
        val harness = File(testDir, "ScreenshotHarness.kt").readText()
        assertThat(harness).contains("fun finishShot(")
        assertThat(harness).contains("MAX_HASH_DISTANCE")
        assertThat(harness).contains("fortresslife.updateGolden")
        // 时间不固定则 golden 永远不稳定
        val clock = mutableListOf<String>()
        testDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            val t = f.readText()
            if ("LocalDate.now()" in t || "System.currentTimeMillis()" in t) clock += f.name
        }
        assertThat(clock).isEmpty()
        assertThat(File(testDir, "AdaptiveShotsTest.kt").exists()).isTrue()
    }
}
