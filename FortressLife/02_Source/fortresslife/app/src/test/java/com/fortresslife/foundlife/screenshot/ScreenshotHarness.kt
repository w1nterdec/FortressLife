package com.fortresslife.foundlife.screenshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.compose.ui.test.junit4.ComposeTestRule
import java.io.File
import java.io.FileOutputStream

/**
 * 把当前页面真实光栅化成 PNG，并与 golden 基线比对（v2.0 B6）。
 *
 * Robolectric 4.13 + `@GraphicsMode(NATIVE)` 会在 JVM 内加载 Robolectric 自带的 Skia，
 * `decorView.draw(Canvas)` 走的是与真机相同的绘制路径，因此产出的像素就是 App 的实际渲染结果。
 *
 * 不用 `captureToImage()`：它内部依赖 `ViewRootImpl` 的强制重绘回调，
 * 而 Robolectric 没有真实的 performTraversals，会一直等到超时。
 *
 * 基线不是 PNG，而是**指纹文本**：
 * - 尺寸（防止布局尺寸悄悄变化）
 * - 64 位 dHash（抓布局错位、元素增删、大面积遮挡）
 * - 48 位 4x4 颜色签名（抓配色变了但结构没变的回归）
 *
 * 指纹可版本控制、无需二进制 diff、跨机器比像素比对更鲁棒。
 * 生成基线：`./gradlew :app:testDebugUnitTest -PupdateGolden=true`
 */
private const val MAX_HASH_DISTANCE = 12      // 64 位中最多 12 位翻转
private const val MAX_COLOR_DISTANCE = 1.6    // 每个 hex 位的平均绝对差

fun ComposeTestRule.shoot(name: String) {
    waitForIdle()

    val activity = (this as androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>).activity
    val decor = activity.window.decorView
    val dm = activity.resources.displayMetrics
    val w = dm.widthPixels
    val h = dm.heightPixels

    if (decor.width == 0 || decor.height == 0) {
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, w, h)
    }

    val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    decor.draw(canvas)

    finishShot(name, bitmap)
}

/**
 * 公共收尾：写 PNG + 指纹比对。Dialog 截图走独立 Window，也调用这里，
 * 保证 21 张基础图与自适应图用同一套回归标准。
 */
fun finishShot(name: String, bmp: Bitmap) {
    require(bmp.width > 0 && bmp.height > 0) { "截图 $name 为空，渲染可能失败了" }

    val dir = shotDir()
    FileOutputStream(File(dir, "$name.png")).use { out ->
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    }

    val fingerprint = fingerprint(bmp)
    val goldenDir = File(
        System.getProperty("fortresslife.goldenDir") ?: "src/test/resources/golden"
    )
    val golden = File(goldenDir, "$name.fp")

    if (System.getProperty("fortresslife.updateGolden") == "true") {
        goldenDir.mkdirs()
        golden.writeText(fingerprint)
        println("[GOLDEN] 已生成 $name -> ${golden.absolutePath}")
        return
    }

    if (!golden.exists()) {
        throw AssertionError(
            "缺少截图基线 $name。请先运行 " +
                "./gradlew :app:testDebugUnitTest -PupdateGolden=true 生成基线并提交 .fp 文件"
        )
    }

    val expected = golden.readText().trim()
    val a = fingerprint.split('|')
    val e = expected.split('|')
    require(a.size == 3 && e.size == 3) { "基线 $name 格式损坏：${golden.absolutePath}" }

    val sizeOk = a[0] == e[0]
    val hashDistance = if (a[1].length == e[1].length) {
        a[1].indices.count { a[1][it] != e[1][it] }
    } else 64
    val colorDistance = if (a[2].length == e[2].length && a[2].isNotEmpty()) {
        a[2].indices.sumOf { i ->
            kotlin.math.abs(hex(a[2][i]) - hex(e[2][i]))
        }.toDouble() / a[2].length
    } else 16.0

    if (!sizeOk || hashDistance > MAX_HASH_DISTANCE || colorDistance > MAX_COLOR_DISTANCE) {
        File(dir, "$name.fp.actual").writeText(fingerprint)
        throw AssertionError(
            "截图回归失败 $name：尺寸一致=$sizeOk（${e[0]} → ${a[0]}），" +
                "dHash 距离=$hashDistance/$MAX_HASH_DISTANCE，" +
                "颜色距离=${"%.2f".format(colorDistance)}/$MAX_COLOR_DISTANCE。" +
                "实际指纹已写入 $name.fp.actual，确认是有意改动后重跑 -PupdateGolden=true"
        )
    }
    println("[SHOT] $name ${a[0]} OK dHash=$hashDistance color=${"%.2f".format(colorDistance)}")
}

private fun hex(c: Char): Int = Character.digit(c, 16).coerceAtLeast(0)

private fun fingerprint(bmp: Bitmap): String {
    // 64 位差值哈希：缩到 9x8，比较水平相邻像素亮度
    val small = Bitmap.createScaledBitmap(bmp, 9, 8, true)
    val lum = IntArray(72)
    for (y in 0..7) {
        for (x in 0..8) {
            val c = small.getPixel(x, y)
            lum[y * 9 + x] =
                (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)).toInt()
        }
    }
    val hash = StringBuilder(64)
    for (y in 0..7) {
        for (x in 0..7) hash.append(if (lum[y * 9 + x] > lum[y * 9 + x + 1]) '1' else '0')
    }

    // 4x4 颜色签名：RGB 各量化到 0..15，共 48 个 hex 字符
    val tiny = Bitmap.createScaledBitmap(bmp, 4, 4, true)
    val colors = StringBuilder(48)
    for (y in 0..3) {
        for (x in 0..3) {
            val c = tiny.getPixel(x, y)
            colors.append((Color.red(c) shr 4).toString(16))
            colors.append((Color.green(c) shr 4).toString(16))
            colors.append((Color.blue(c) shr 4).toString(16))
        }
    }
    return "${bmp.width}x${bmp.height}|$hash|$colors"
}

/** 截图输出目录：默认 build/screenshots，可用 -PshotDir=... 覆盖 */
fun shotDir(): File =
    File(System.getProperty("fortresslife.shotDir") ?: "build/screenshots").apply { mkdirs() }
