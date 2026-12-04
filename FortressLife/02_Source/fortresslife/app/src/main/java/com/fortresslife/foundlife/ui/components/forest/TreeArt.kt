package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.domain.grove.GroveStage
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalForestSceneColors
import com.fortresslife.foundlife.ui.theme.LocalZoneTreeColors
import com.fortresslife.foundlife.ui.theme.ZoneTreeColors

/**
 * 一棵树的原生 Canvas 绘制（v5.0 P2：六分区六种水彩形态）。
 *
 * 前 5 个参数与旧声明逐字一致，第 6 参 [zone] 是带默认值 `null` 的新增参数：
 * 传入分区时按分区画形态（柳 / 塔松 / 果树 / 花树 / 造型树 / 椭圆冠），
 * `null` 回落到旧云朵树（防御性兜底，老调用点不炸）。
 *
 * 摇曳幅度 ±1.5°，时长按分区不同（SLEEP 6.5s / STRENGTH 7.6s / NUTRITION 5.8s /
 * SURFACE 7.1s / MIND 6.2s / POSTURE 7.9s），[phaseIndex] 错峰起步；
 * 跟随系统「减少动态效果」由调用方传 `animate = false` 收敛到起点。
 *
 * 颜色全部来自 [LocalZoneTreeColors] / [LocalForestSceneColors]（由 Theme 按深浅色注入），
 * 本文件不含任何 `Color(0x...)` 字面量；白高光用 `Color.White`（不在守卫 hex 扫描范围）。
 * 三套主题同形异色：形态结构不随主题分支变化，只换填充色。
 *
 * `withered` 规则不变：只画枯枝与落叶、标签用琥珀色；不画红色枯树，不表达「失败」。
 */
@Composable
fun TreeArt(
    stage: GroveStage,
    health: Int,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    phaseIndex: Int = 0,
    zone: ZoneId? = null,
) {
    // 分区摇曳时长（ms）；zone 为 null 时回落旧全局 8s
    val swayMs = when (zone) {
        ZoneId.SLEEP -> 6500
        ZoneId.STRENGTH -> 7600
        ZoneId.NUTRITION -> 5800
        ZoneId.SURFACE -> 7100
        ZoneId.MIND -> 6200
        ZoneId.POSTURE -> 7900
        null -> DesignTokens.Motion.SwayMs
    }
    // 错峰：不同 phaseIndex 从摆动弧线不同位置起步，等效 Web 的 animation-delay
    val startPhase = -1.5f + (phaseIndex.coerceAtLeast(0) * 0.5f).coerceAtMost(3.0f)
    val transition = rememberInfiniteTransition(label = "treeSway")
    val swayValue by transition.animateFloat(
        initialValue = startPhase,
        targetValue = if (animate) 1.5f else startPhase,
        animationSpec = infiniteRepeatable(
            animation = tween(swayMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "swayDegrees",
    )
    val sway = if (animate) swayValue else 0f
    val scene = LocalForestSceneColors.current
    val zoneColors = LocalZoneTreeColors.current

    // stage 只影响缩放（生长阶段）与枯荣，不影响形态结构
    val targetScale = when (stage) {
        GroveStage.SEEDLING -> 0.42f
        GroveStage.SAPLING -> 0.66f
        GroveStage.GROWING -> 0.84f
        else -> 1f
    }
    // 阶段晋升时播放一次性生长补间（旧档缩放到新档）；降级/枯荣切换/减动效直接落位。
    // 首次组合 Animatable 初值即目标值，静态截图不漂移。
    val growthScale = remember { Animatable(targetScale) }
    var lastStage by remember { mutableStateOf(stage) }
    LaunchedEffect(stage, animate) {
        val promoted = stage != GroveStage.WITHERED && lastStage != GroveStage.WITHERED &&
            stage.ordinal > lastStage.ordinal
        if (animate && promoted) {
            growthScale.animateTo(
                targetScale,
                tween(DesignTokens.Motion.CelebrationMs, easing = FastOutSlowInEasing),
            )
        } else {
            growthScale.snapTo(targetScale)
        }
        lastStage = stage
    }
    val alpha = 0.78f + 0.22f * (health.coerceIn(0, 100) / 100f)

    Canvas(
        modifier.graphicsLayer {
            rotationZ = sway
            scaleX = growthScale.value
            scaleY = growthScale.value
            transformOrigin = TransformOrigin(0.5f, 0.96f)
        },
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        drawOval(
            color = scene.trunkBottom.copy(alpha = 0.18f),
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

        when (zone) {
            ZoneId.SLEEP -> drawWillow(w, h, cx, zoneColors, alpha)
            ZoneId.STRENGTH -> drawPine(w, h, cx, zoneColors, alpha)
            ZoneId.NUTRITION -> drawFruitTree(w, h, cx, zoneColors, alpha)
            ZoneId.SURFACE -> drawFlowerTree(w, h, cx, zoneColors, alpha)
            ZoneId.MIND -> drawTopiary(w, h, cx, zoneColors, alpha)
            ZoneId.POSTURE -> drawEllipseTree(w, h, cx, zoneColors, alpha)
            null -> drawLegacyTree(w, h, cx, scene.canopy1, scene.canopy2, scene.canopy3, scene.trunkBottom, scene.sunEdge, alpha, stage)
        }

        // 繁茂奖励感：按分区加三点点缀色（zone=null 的旧云树自带 sunEdge 点，不重复加）
        if (zone != null && stage == GroveStage.FLOURISHING) {
            drawFlourish(zone, w, h, cx, zoneColors)
        }
    }
}

/** 繁茂态三点点缀：各分区用自己的点缀色（月/白/果/花点/星/白）。 */
private fun DrawScope.drawFlourish(zone: ZoneId, w: Float, h: Float, cx: Float, z: ZoneTreeColors) {
    val tint = when (zone) {
        ZoneId.SLEEP -> z.moon
        ZoneId.STRENGTH -> Color.White
        ZoneId.NUTRITION -> z.fruit
        ZoneId.SURFACE -> z.flowerDot
        ZoneId.MIND -> z.star
        ZoneId.POSTURE -> Color.White
    }
    listOf(
        Offset(cx - w * 0.12f, h * 0.30f),
        Offset(cx + w * 0.13f, h * 0.36f),
        Offset(cx + w * 0.02f, h * 0.24f),
    ).forEach { pos -> drawCircle(tint, w * 0.014f, pos) }
}

/** 睡眠 · 垂枝柳：弯曲树干 + 两条侧枝 + 双色云冠 + 三条下垂枝条 + 右上一弯月。 */
private fun DrawScope.drawWillow(w: Float, h: Float, cx: Float, z: ZoneTreeColors, alpha: Float) {
    val trunkW = w * 0.06f
    val trunk = Path().apply {
        moveTo(cx, h * 0.92f)
        cubicTo(cx - w * 0.02f, h * 0.76f, cx + w * 0.04f, h * 0.62f, cx + w * 0.05f, h * 0.47f)
    }
    drawPath(trunk, z.trunk, style = Stroke(width = trunkW, cap = StrokeCap.Round))
    drawLine(z.trunk, Offset(cx + w * 0.04f, h * 0.58f), Offset(cx - w * 0.13f, h * 0.52f), trunkW * 0.6f, StrokeCap.Round)
    drawLine(z.trunk, Offset(cx + w * 0.05f, h * 0.55f), Offset(cx + w * 0.17f, h * 0.50f), trunkW * 0.6f, StrokeCap.Round)

    val canopy = z.sleepPrimary.copy(alpha = alpha)
    val canopyTop = z.sleepSecondary.copy(alpha = alpha)
    drawCircle(canopy, w * 0.13f, Offset(cx - w * 0.14f, h * 0.46f))
    drawCircle(canopy, w * 0.16f, Offset(cx + w * 0.02f, h * 0.44f))
    drawCircle(canopy, w * 0.11f, Offset(cx + w * 0.15f, h * 0.47f))
    drawCircle(canopyTop, w * 0.11f, Offset(cx - w * 0.06f, h * 0.36f))
    drawCircle(canopyTop, w * 0.10f, Offset(cx + w * 0.08f, h * 0.34f))

    val strand = Stroke(width = trunkW * 0.45f, cap = StrokeCap.Round)
    listOf(
        Triple(cx - w * 0.14f, cx - w * 0.16f, cx - w * 0.14f),
        Triple(cx + w * 0.02f, cx + w * 0.01f, cx + w * 0.03f),
        Triple(cx + w * 0.15f, cx + w * 0.17f, cx + w * 0.15f),
    ).forEachIndexed { i, (sx, mx, ex) ->
        val path = Path().apply {
            moveTo(sx, h * (0.52f - i * 0.01f))
            quadraticTo(mx, h * 0.63f, ex, h * (0.72f - i * 0.02f))
        }
        drawPath(path, canopy, style = strand)
    }

    drawArc(
        color = z.moon,
        startAngle = 60f,
        sweepAngle = 260f,
        useCenter = true,
        topLeft = Offset(cx + w * 0.16f, h * 0.16f),
        size = Size(w * 0.10f, w * 0.10f),
    )
}

/** 力量 · 三层塔松：直干 + 三层三角（底层主色、中/顶层辅色）+ 右上白高光。 */
private fun DrawScope.drawPine(w: Float, h: Float, cx: Float, z: ZoneTreeColors, alpha: Float) {
    val trunkW = w * 0.07f
    drawRoundRect(
        color = z.trunk,
        topLeft = Offset(cx - trunkW / 2f, h * 0.62f),
        size = Size(trunkW, h * 0.30f),
        cornerRadius = CornerRadius(trunkW / 2f),
    )
    val bottom = z.strengthPrimary.copy(alpha = alpha)
    val upper = z.strengthSecondary.copy(alpha = alpha)
    drawPath(
        Path().apply {
            moveTo(cx, h * 0.44f); lineTo(cx - w * 0.24f, h * 0.66f); lineTo(cx + w * 0.24f, h * 0.66f); close()
        },
        bottom,
    )
    drawPath(
        Path().apply {
            moveTo(cx, h * 0.32f); lineTo(cx - w * 0.19f, h * 0.52f); lineTo(cx + w * 0.19f, h * 0.52f); close()
        },
        upper,
    )
    drawPath(
        Path().apply {
            moveTo(cx, h * 0.20f); lineTo(cx - w * 0.13f, h * 0.40f); lineTo(cx + w * 0.13f, h * 0.40f); close()
        },
        upper,
    )
    drawCircle(Color.White, w * 0.018f, Offset(cx + w * 0.10f, h * 0.24f))
}

/** 营养 · 果树：直干 + 两条侧枝 + 三圆重叠树冠 + 白高光 + 4 颗带白点果实。 */
private fun DrawScope.drawFruitTree(w: Float, h: Float, cx: Float, z: ZoneTreeColors, alpha: Float) {
    val trunkW = w * 0.07f
    drawRoundRect(
        color = z.trunk,
        topLeft = Offset(cx - trunkW / 2f, h * 0.58f),
        size = Size(trunkW, h * 0.34f),
        cornerRadius = CornerRadius(trunkW / 2f),
    )
    drawLine(z.trunk, Offset(cx, h * 0.66f), Offset(cx - w * 0.12f, h * 0.56f), trunkW * 0.6f, StrokeCap.Round)
    drawLine(z.trunk, Offset(cx, h * 0.64f), Offset(cx + w * 0.11f, h * 0.55f), trunkW * 0.6f, StrokeCap.Round)

    val canopy = z.nutritionPrimary.copy(alpha = alpha)
    val edge = z.nutritionSecondary.copy(alpha = alpha)
    drawCircle(canopy, w * 0.11f, Offset(cx - w * 0.10f, h * 0.40f))
    drawCircle(canopy, w * 0.11f, Offset(cx + w * 0.10f, h * 0.40f))
    drawCircle(canopy, w * 0.12f, Offset(cx, h * 0.32f))
    drawCircle(edge, w * 0.10f, Offset(cx, h * 0.46f))
    drawCircle(Color.White, w * 0.020f, Offset(cx - w * 0.05f, h * 0.34f))

    listOf(
        Offset(cx - w * 0.10f, h * 0.42f),
        Offset(cx + w * 0.08f, h * 0.40f),
        Offset(cx - w * 0.02f, h * 0.36f),
        Offset(cx + w * 0.02f, h * 0.47f),
    ).forEach { pos ->
        drawCircle(z.fruit, w * 0.022f, pos)
        drawCircle(Color.White, w * 0.007f, Offset(pos.x + w * 0.006f, pos.y - h * 0.008f))
    }
}

/** 仪表 · 花树：微弯树干 + 侧枝 + 五圆花簇 + 4 个白点 + 三片旋转落瓣。 */
private fun DrawScope.drawFlowerTree(w: Float, h: Float, cx: Float, z: ZoneTreeColors, alpha: Float) {
    val trunkW = w * 0.06f
    val trunk = Path().apply {
        moveTo(cx, h * 0.92f)
        cubicTo(cx - w * 0.02f, h * 0.78f, cx + w * 0.02f, h * 0.64f, cx, h * 0.50f)
    }
    drawPath(trunk, z.trunk, style = Stroke(width = trunkW, cap = StrokeCap.Round))
    drawLine(z.trunk, Offset(cx - w * 0.005f, h * 0.62f), Offset(cx + w * 0.10f, h * 0.56f), trunkW * 0.6f, StrokeCap.Round)

    val core = z.surfacePrimary.copy(alpha = alpha)
    val petal = z.surfaceSecondary.copy(alpha = alpha)
    val center = Offset(cx, h * 0.38f)
    val petalR = w * 0.09f
    listOf(0f, 90f, 180f, 270f).forEach { deg ->
        val rad = Math.toRadians(deg.toDouble())
        drawCircle(
            petal,
            w * 0.06f,
            Offset(center.x + (Math.cos(rad) * petalR).toFloat(), center.y + (Math.sin(rad) * petalR).toFloat()),
        )
    }
    drawCircle(core, w * 0.07f, center)
    listOf(45f, 135f, 225f, 315f).forEach { deg ->
        val rad = Math.toRadians(deg.toDouble())
        drawCircle(
            z.flowerDot,
            w * 0.014f,
            Offset(center.x + (Math.cos(rad) * petalR).toFloat(), center.y + (Math.sin(rad) * petalR).toFloat()),
        )
    }

    listOf(
        Triple(30f, Offset(cx - w * 0.16f, h * 0.62f), Size(w * 0.05f, h * 0.030f)),
        Triple(-25f, Offset(cx + w * 0.16f, h * 0.68f), Size(w * 0.05f, h * 0.030f)),
        Triple(15f, Offset(cx + w * 0.05f, h * 0.78f), Size(w * 0.045f, h * 0.026f)),
    ).forEach { (rot, pos, sz) ->
        withTransform({
            rotate(rot, pivot = pos)
        }) {
            drawOval(petal, topLeft = Offset(pos.x - sz.width / 2f, pos.y - sz.height / 2f), size = sz)
        }
    }
}

/** 心智 · 造型树：直干 + 两条侧枝 + 三圆自下而上叠长 + 白高光 + 四角星与小圆点。 */
private fun DrawScope.drawTopiary(w: Float, h: Float, cx: Float, z: ZoneTreeColors, alpha: Float) {
    val trunkW = w * 0.07f
    drawRoundRect(
        color = z.trunk,
        topLeft = Offset(cx - trunkW / 2f, h * 0.62f),
        size = Size(trunkW, h * 0.30f),
        cornerRadius = CornerRadius(trunkW / 2f),
    )
    drawLine(z.trunk, Offset(cx, h * 0.70f), Offset(cx - w * 0.11f, h * 0.62f), trunkW * 0.6f, StrokeCap.Round)
    drawLine(z.trunk, Offset(cx, h * 0.68f), Offset(cx + w * 0.10f, h * 0.61f), trunkW * 0.6f, StrokeCap.Round)

    drawCircle(z.mindSecondary.copy(alpha = alpha), w * 0.11f, Offset(cx, h * 0.56f))
    drawCircle(z.mindPrimary.copy(alpha = alpha), w * 0.092f, Offset(cx, h * 0.42f))
    drawCircle(z.mindSecondary.copy(alpha = alpha), w * 0.073f, Offset(cx, h * 0.31f))
    drawCircle(Color.White, w * 0.018f, Offset(cx - w * 0.03f, h * 0.28f))

    val sx = cx + w * 0.16f
    val sy = h * 0.18f
    val starPath = Path().apply {
        moveTo(sx, sy - w * 0.045f)
        lineTo(sx + w * 0.012f, sy)
        lineTo(sx, sy + w * 0.045f)
        lineTo(sx - w * 0.012f, sy)
        close()
    }
    drawPath(starPath, z.star)
    val starPathH = Path().apply {
        moveTo(sx - w * 0.045f, sy)
        lineTo(sx, sy + h * 0.012f)
        lineTo(sx + w * 0.045f, sy)
        lineTo(sx, sy - h * 0.012f)
        close()
    }
    drawPath(starPathH, z.star)
    drawCircle(z.star, w * 0.012f, Offset(cx + w * 0.21f, h * 0.12f))
}

/** 体态 · 椭圆冠：直干 + 两条侧枝 + 竖直椭圆冠 + 白高光 + 底部两侧小草弧线。 */
private fun DrawScope.drawEllipseTree(w: Float, h: Float, cx: Float, z: ZoneTreeColors, alpha: Float) {
    val trunkW = w * 0.07f
    drawRoundRect(
        color = z.trunk,
        topLeft = Offset(cx - trunkW / 2f, h * 0.60f),
        size = Size(trunkW, h * 0.32f),
        cornerRadius = CornerRadius(trunkW / 2f),
    )
    drawLine(z.trunk, Offset(cx, h * 0.70f), Offset(cx - w * 0.10f, h * 0.62f), trunkW * 0.6f, StrokeCap.Round)
    drawLine(z.trunk, Offset(cx, h * 0.68f), Offset(cx + w * 0.09f, h * 0.61f), trunkW * 0.6f, StrokeCap.Round)

    val crownRectTopLeft = Offset(cx - w * 0.14f, h * 0.28f)
    val crownSize = Size(w * 0.28f, h * 0.34f)
    drawOval(z.posturePrimary.copy(alpha = alpha), topLeft = crownRectTopLeft, size = crownSize)
    drawArc(
        color = z.postureSecondary.copy(alpha = alpha),
        startAngle = 15f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = crownRectTopLeft,
        size = crownSize,
        style = Stroke(width = w * 0.020f, cap = StrokeCap.Round),
    )
    drawCircle(Color.White, w * 0.020f, Offset(cx - w * 0.05f, h * 0.33f))

    listOf(cx - w * 0.20f, cx + w * 0.14f).forEach { gx ->
        drawArc(
            color = z.postureSecondary,
            startAngle = 180f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(gx, h * 0.84f),
            size = Size(w * 0.06f, h * 0.08f),
            style = Stroke(width = w * 0.016f, cap = StrokeCap.Round),
        )
    }
}

/** zone 为 null 时的防御兜底：旧云朵树（与 P2 之前完全一致）。 */
private fun DrawScope.drawLegacyTree(
    w: Float,
    h: Float,
    cx: Float,
    canopy1: Color,
    canopy2: Color,
    canopy3: Color,
    trunkColor: Color,
    sparkle: Color,
    alpha: Float,
    stage: GroveStage,
) {
    val trunkW = w * 0.075f
    val trunkH = h * 0.52f
    val trunkTop = h * 0.92f - trunkH
    drawRoundRect(
        color = trunkColor,
        topLeft = Offset(cx - trunkW / 2f, trunkTop),
        size = Size(trunkW, trunkH),
        cornerRadius = CornerRadius(trunkW / 2f),
    )
    val canopyCy = trunkTop - h * 0.02f
    val r = w * 0.30f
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
            0 -> canopy1
            1 -> canopy2
            else -> canopy3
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
            drawCircle(sparkle, w * 0.022f, Offset(cx + dx * r, canopyCy + dy * r))
        }
    }
}
