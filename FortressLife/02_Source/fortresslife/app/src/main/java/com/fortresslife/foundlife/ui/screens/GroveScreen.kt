package com.fortresslife.foundlife.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.domain.grove.GroveEngine
import com.fortresslife.foundlife.domain.grove.GroveStage
import com.fortresslife.foundlife.domain.grove.GroveSummary
import com.fortresslife.foundlife.domain.grove.GroveTree
import com.fortresslife.foundlife.ui.components.FortressCard
import com.fortresslife.foundlife.ui.components.data.DataTopBar
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 森林（Grove）—— 六个分区各长成一棵树。
 *
 * 全部由本地存档推导（[GroveEngine]，无网络），与后端 `/game/state` 的 grove
 * 使用同一套阈值。点击任意一棵树进入对应分区详情。
 *
 * 设计取向（Finch / Forest）：树不会「死」，枯萎只是需要照顾；没有红叉、
 * 没有排行榜、没有完美主义指标。
 */
@Composable
fun GroveScreen(
    save: GameSave,
    bundle: ContentBundle?,
    onBack: (() -> Unit)?,
    onZoneClick: (ZoneId) -> Unit,
) {
    val c = LocalFortressColors.current
    val trees = remember(save.zones, save.dailyRecords, bundle) { GroveEngine.derive(save, bundle) }
    val summary = remember(trees) { GroveEngine.summary(trees) }

    LazyColumn(
        Modifier.fillMaxSize().background(c.canvas),
        contentPadding = PaddingValues(bottom = DesignTokens.Space.Xl),
    ) {
        item {
            DataTopBar(
                title = "森林",
                subtitle = "六棵树 · 由你的记录长出来",
                onBack = onBack,
            )
        }
        item { GroveSceneCard(trees, summary, onZoneClick) }
        item { GroveSummaryRow(summary) }
        item {
            Text(
                "六个分区",
                style = FortressType.TitleS,
                color = c.ink,
                modifier = Modifier.padding(
                    start = DesignTokens.Space.Screen,
                    end = DesignTokens.Space.Screen,
                    top = DesignTokens.Space.Lg,
                    bottom = DesignTokens.Space.Sm,
                ),
            )
        }
        items(trees) { tree ->
            GroveZoneCard(tree) { onZoneClick(tree.zone) }
        }
        item {
            Text(
                "树不会死。枯萎只是需要照顾，浇一天水就会开始回绿。",
                style = FortressType.Micro,
                color = c.inkSoft,
                modifier = Modifier.padding(
                    horizontal = DesignTokens.Space.Screen,
                    vertical = DesignTokens.Space.Lg,
                ),
            )
        }
    }
}

/** 首页上的森林入口卡。 */
@Composable
fun GroveEntryCard(
    save: GameSave,
    bundle: ContentBundle?,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    val trees = remember(save.zones, save.dailyRecords, bundle) { GroveEngine.derive(save, bundle) }
    val summary = remember(trees) { GroveEngine.summary(trees) }
    FortressCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Xs),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.width(120.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                trees.forEach { tree ->
                    TreeArt(
                        stage = tree.stage,
                        health = tree.health,
                        modifier = Modifier.weight(1f).height(42.dp),
                        animate = false,
                    )
                }
            }
            Spacer(Modifier.width(DesignTokens.Space.Md))
            Column(Modifier.weight(1f)) {
                Text("我的森林", style = FortressType.TitleS, color = c.ink)
                Text(
                    "六棵树 · 平均健康 ${summary.averageHealth} · ${summary.flourishing} 棵繁茂",
                    style = FortressType.Micro,
                    color = c.inkSoft,
                )
            }
            Text("›", style = FortressType.TitleM, color = c.inkSoft)
        }
    }
}

@Composable
private fun GroveSceneCard(
    trees: List<GroveTree>,
    summary: GroveSummary,
    onZoneClick: (ZoneId) -> Unit,
) {
    val c = LocalFortressColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm)
            .height(270.dp)
            .clip(RoundedCornerShape(DesignTokens.Radius.Md))
            .background(Brush.verticalGradient(listOf(c.greenSoft, c.surface))),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // 远山与近山：只是氛围，不承载数据
            val far = Path().apply {
                moveTo(0f, size.height * 0.78f)
                cubicTo(
                    size.width * 0.28f, size.height * 0.62f,
                    size.width * 0.58f, size.height * 0.86f,
                    size.width, size.height * 0.70f,
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(far, c.green.copy(alpha = 0.14f))
            val near = Path().apply {
                moveTo(0f, size.height * 0.88f)
                cubicTo(
                    size.width * 0.35f, size.height * 0.78f,
                    size.width * 0.68f, size.height * 0.96f,
                    size.width, size.height * 0.84f,
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(near, c.green.copy(alpha = 0.10f))
            drawCircle(
                color = c.yellow.copy(alpha = 0.30f),
                radius = size.minDimension * 0.10f,
                center = Offset(size.width * 0.84f, size.height * 0.18f),
            )
        }

        Text(
            "平均健康 ${summary.averageHealth} · ${summary.flourishing} 棵繁茂 · ${summary.withered} 棵需照顾",
            style = FortressType.Micro,
            color = c.inkSoft,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(DesignTokens.Space.Md),
        )

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, bottom = DesignTokens.Space.Sm),
            verticalAlignment = Alignment.Bottom,
        ) {
            trees.forEach { tree ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                        .clickable(role = Role.Button, onClickLabel = "查看${tree.zone.cn}") { onZoneClick(tree.zone) }
                        .semantics(mergeDescendants = true) {
                            contentDescription =
                                "${tree.zone.cn}，${tree.stage.cn}，健康 ${tree.health}，连续 ${tree.streakDays} 天"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TreeArt(
                        stage = tree.stage,
                        health = tree.health,
                        modifier = Modifier.fillMaxWidth().height(170.dp),
                    )
                    Text(
                        shortZoneName(tree.zone),
                        style = FortressType.Micro,
                        color = c.inkSoft,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroveSummaryRow(summary: GroveSummary) {
    val c = LocalFortressColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Sm),
    ) {
        GroveMetric("平均健康", summary.averageHealth.toString(), Modifier.weight(1f))
        GroveMetric("繁茂", summary.flourishing.toString(), Modifier.weight(1f))
        GroveMetric("需照顾", summary.withered.toString(), Modifier.weight(1f))
    }
}

@Composable
private fun GroveMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalFortressColors.current
    FortressCard(modifier = modifier) {
        Column {
            Text(label, style = FortressType.Micro, color = c.inkSoft)
            Spacer(Modifier.height(DesignTokens.Space.Xs))
            Text(value, style = FortressType.MetricM, color = c.ink)
        }
    }
}

@Composable
private fun GroveZoneCard(tree: GroveTree, onClick: () -> Unit) {
    val c = LocalFortressColors.current
    val stageColor = when (tree.stage) {
        GroveStage.FLOURISHING -> c.green
        GroveStage.WITHERED -> c.yellow
        else -> c.green.copy(alpha = 0.6f)
    }
    FortressCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Xs),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TreeArt(
                stage = tree.stage,
                health = tree.health,
                modifier = Modifier.size(56.dp),
                animate = false,
            )
            Spacer(Modifier.width(DesignTokens.Space.Md))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tree.zone.cn, style = FortressType.TitleS, color = c.ink)
                    Spacer(Modifier.weight(1f))
                    Text(tree.stage.cn, style = FortressType.Micro, color = stageColor)
                }
                Spacer(Modifier.height(DesignTokens.Space.Xs))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(c.line),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((tree.health / 100f).coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(stageColor),
                    )
                }
                Spacer(Modifier.height(DesignTokens.Space.Xs))
                Text(
                    "健康 ${tree.health} · 连续 ${tree.streakDays} 天 · " +
                        "上次照顾 ${tree.lastTended ?: "还没有"}",
                    style = FortressType.Micro,
                    color = c.inkSoft,
                )
            }
        }
    }
}

/** 六棵树的简化画法：无位图资源，纯 Canvas。 */
@Composable
fun TreeArt(
    stage: GroveStage,
    health: Int,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val sway = if (animate) {
        val transition = rememberInfiniteTransition(label = "treeSway")
        val value by transition.animateFloat(
            initialValue = -1.2f,
            targetValue = 1.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(4200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "swayDegrees",
        )
        value
    } else {
        0f
    }

    Canvas(
        modifier.graphicsLayer {
            rotationZ = sway
            transformOrigin = TransformOrigin(0.5f, 0.95f)
        },
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val trunkColor = Color(0xFF7A5A3A)
        val shadow = Color(0x22000000)

        drawOval(
            color = shadow,
            topLeft = Offset(w * 0.20f, h * 0.90f),
            size = Size(w * 0.60f, h * 0.07f),
        )

        if (stage == GroveStage.WITHERED) {
            drawRoundRect(
                color = trunkColor,
                topLeft = Offset(cx - w * 0.035f, h * 0.40f),
                size = Size(w * 0.07f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.035f),
            )
            val stroke = w * 0.026f
            drawLine(trunkColor, Offset(cx, h * 0.58f), Offset(cx - w * 0.22f, h * 0.44f), stroke, StrokeCap.Round)
            drawLine(trunkColor, Offset(cx, h * 0.50f), Offset(cx + w * 0.20f, h * 0.38f), stroke, StrokeCap.Round)
            drawLine(trunkColor, Offset(cx, h * 0.70f), Offset(cx + w * 0.16f, h * 0.60f), stroke, StrokeCap.Round)
            drawCircle(Color(0xFFC9A86A), w * 0.032f, Offset(w * 0.20f, h * 0.86f))
            drawCircle(Color(0xFFC9A86A), w * 0.026f, Offset(w * 0.80f, h * 0.90f))
            return@Canvas
        }

        val scale = when (stage) {
            GroveStage.SEEDLING -> 0.42f
            GroveStage.SAPLING -> 0.66f
            GroveStage.GROWING -> 0.84f
            else -> 1f
        }
        val leaf = when (stage) {
            GroveStage.FLOURISHING -> Color(0xFF2F9E6E)
            GroveStage.GROWING -> Color(0xFF4FAE7F)
            GroveStage.SAPLING -> Color(0xFF7CC39A)
            else -> Color(0xFFA8D5BA)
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
        blobs.forEach { (dx, dy, s) ->
            drawCircle(
                color = leaf.copy(alpha = alpha),
                radius = r * s,
                center = Offset(cx + dx * r, canopyCy + dy * r),
            )
        }
        if (stage == GroveStage.FLOURISHING) {
            listOf(
                Offset(-0.55f, -0.55f),
                Offset(0.55f, -0.35f),
                Offset(0.10f, -1.15f),
                Offset(-0.20f, 0.25f),
            ).forEach { (dx, dy) ->
                drawCircle(Color(0xFFFFE9A8), w * 0.022f, Offset(cx + dx * r, canopyCy + dy * r))
            }
        }
    }
}

private fun shortZoneName(zone: ZoneId): String = when (zone) {
    ZoneId.SLEEP -> "睡眠"
    ZoneId.STRENGTH -> "力量"
    ZoneId.NUTRITION -> "营养"
    ZoneId.SURFACE -> "皮肤"
    ZoneId.MIND -> "心理"
    ZoneId.POSTURE -> "体态"
}
