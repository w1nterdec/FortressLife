package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.fortresslife.foundlife.domain.grove.GroveStage
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalForestSceneColors

/**
 * 一棵树的原生 Canvas 绘制（Q2 共享实现）。
 *
 * 从 `GroveScreen.kt` 抽取，**前 4 个参数与旧声明逐字一致**，第 5 参 `phaseIndex`
 * 是带默认值的新增参数（U-1），驱动 8s 摇晃的错峰相位 `-1.3s × phaseIndex`；
 * 现有 4 参调用点与 32 张 golden 用例零改动。
 *
 * 颜色全部来自 [LocalForestSceneColors]（由 `ForestTokens.kt` 按深浅色注入），
 * 因此本文件不含任何 `Color(0x...)` 字面量，`UiDesignGuardTest` 的裸色值扫描可通过。
 * `animate = false` 时 `sway` 恒为 0，静态截图下 scale 恒 1f，不触发 golden 漂移。
 *
 * `withered` 只画枯枝与落叶、标签用琥珀色；不画红色枯树，不表达「失败」。
 */
@Composable
fun TreeArt(
    stage: GroveStage,
    health: Int,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    phaseIndex: Int = 0,
) {
    // 错峰：不同 phaseIndex 从摆动弧线的不同位置起步，等效于 Web 的
    // animation-delay: -1.3s × phaseIndex；减少动效时由调用方传 animate=false。
    val startPhase = -1.2f + (phaseIndex.coerceAtLeast(0) * 0.4f).coerceAtMost(2.0f)
    val transition = rememberInfiniteTransition(label = "treeSway")
    val swayValue by transition.animateFloat(
        initialValue = startPhase,
        targetValue = if (animate) 1.2f else startPhase,
        animationSpec = infiniteRepeatable(
            animation = tween(DesignTokens.Motion.SwayMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "swayDegrees",
    )
    val sway = if (animate) swayValue else 0f
    val scene = LocalForestSceneColors.current

    Canvas(
        modifier.graphicsLayer {
            rotationZ = sway
            transformOrigin = TransformOrigin(0.5f, 0.96f)
        },
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val trunkColor = scene.trunkBottom
        val shadow = scene.trunkBottom.copy(alpha = 0.18f)

        drawOval(
            color = shadow,
            topLeft = Offset(w * 0.20f, h * 0.90f),
            size = Size(w * 0.60f, h * 0.07f),
        )

        if (stage == GroveStage.WITHERED) {
            val branch = scene.witheredBranch
            drawRoundRect(
                color = branch,
                topLeft = Offset(cx - w * 0.035f, h * 0.40f),
                size = Size(w * 0.07f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.035f),
            )
            val stroke = w * 0.026f
            drawLine(branch, Offset(cx, h * 0.58f), Offset(cx - w * 0.22f, h * 0.44f), stroke, StrokeCap.Round)
            drawLine(branch, Offset(cx, h * 0.50f), Offset(cx + w * 0.20f, h * 0.38f), stroke, StrokeCap.Round)
            drawLine(branch, Offset(cx, h * 0.70f), Offset(cx + w * 0.16f, h * 0.60f), stroke, StrokeCap.Round)
            drawCircle(scene.fallenLeaf, w * 0.032f, Offset(w * 0.20f, h * 0.86f))
            drawCircle(scene.fallenLeaf, w * 0.026f, Offset(w * 0.80f, h * 0.90f))
            return@Canvas
        }

        val scale = when (stage) {
            GroveStage.SEEDLING -> 0.42f
            GroveStage.SAPLING -> 0.66f
            GroveStage.GROWING -> 0.84f
            else -> 1f
        }
        val alpha = 0.78f + 0.22f * (health.coerceIn(0, 100) / 100f)

        val trunkW = w * 0.075f * scale
        val trunkH = h * 0.52f * scale
        val trunkTop = h * 0.92f - trunkH
        drawRoundRect(
            color = trunkColor,
            topLeft = Offset(cx - trunkW / 2f, trunkTop),
            size = Size(trunkW, trunkH),
            cornerRadius = CornerRadius(trunkW / 2f),
        )

        val canopyCy = trunkTop - h * 0.02f
        val r = w * 0.30f * scale
        val blobs = listOf(
            Triple(0f, -0.55f, 1f),
            Triple(-0.75f, -0.12f, 0.80f),
            Triple(0.75f, -0.12f, 0.80f),
            Triple(-0.42f, 0.30f, 0.74f),
            Triple(0.42f, 0.30f, 0.74f),
            Triple(0f, -1.02f, 0.62f),
        )
        blobs.forEachIndexed { index, (dx, dy, s) ->
            val tint = when (index % 3) {
                0 -> scene.canopy1
                1 -> scene.canopy2
                else -> scene.canopy3
            }
            drawCircle(
                color = tint.copy(alpha = alpha),
                radius = r * s,
                center = Offset(cx + dx * r, canopyCy + dy * r),
            )
        }
        if (stage == GroveStage.FLOURISHING) {
            listOf(
                -0.55f to -0.55f,
                0.55f to -0.35f,
                0.10f to -1.15f,
                -0.20f to 0.25f,
            ).forEach { (dx, dy) ->
                drawCircle(scene.sunEdge, w * 0.022f, Offset(cx + dx * r, canopyCy + dy * r))
            }
        }
    }
}
