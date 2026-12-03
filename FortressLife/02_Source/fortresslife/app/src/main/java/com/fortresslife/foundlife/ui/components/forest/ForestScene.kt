package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.domain.grove.GroveStage
import com.fortresslife.foundlife.domain.grove.GroveSummary
import com.fortresslife.foundlife.domain.grove.GroveTree
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalForestSceneColors
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 森林主场景（Q2 共享）：home 与 grove 用同一个实现，杜绝复制粘贴。
 *
 * 全部原生 Canvas 自绘，零 WebView、零位图、零新依赖：
 * 天空三段渐变 → 三层山丘（远/中/近，营造纵深）→ 太阳径向光晕 → 两朵错速漂移的云
 * → 六棵两行三列的树（[TreeArt]，每棵分区形态 + 分区摇曳时长错峰 ±1.5°）→ 左上说明胶囊。
 * v5.0 P2：标签固定 ≥12sp；树下为 5 格阶段刻度（stage/5），不显示百分比与细进度条；
 * 系统「减少动态效果」（ANIMATOR_DURATION_SCALE = 0）与 [reducedMotion] 都会关闭摇曳与云漂移。
 *
 * [animate] / [reducedMotion] 任一为 false 时，云漂移与树摇晃的动画目标值回到起点，
 * 循环动画实际停止、scale 恒 1f，静态截图不漂移；[caption] 允许调用方覆盖说明文案。
 */
@Composable
fun ForestScene(
    trees: List<GroveTree>,
    summary: GroveSummary,
    onTreeClick: (ZoneId) -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    reducedMotion: Boolean = false,
    caption: String? = null,
) {
    val c = LocalFortressColors.current
    val scene = LocalForestSceneColors.current
    val context = LocalContext.current
    // 每次组合都读取系统设置：remember{} 缓存会让进程内开关「减少动态效果」不生效
    val systemReducedMotion =
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    val motionEnabled = animate && !(reducedMotion || systemReducedMotion)

    // 总在组合中调用，靠 targetValue 收敛到起点来「停止」循环动画，
    // 避免条件式 composable 调用破坏组合结构。
    val transition = rememberInfiniteTransition(label = "forestClouds")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (motionEnabled) 1f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(DesignTokens.Motion.DriftMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cloudDrift",
    )
    val cloudShift = if (motionEnabled) drift else 0f

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm),
    ) {
        val compact = maxWidth < 340.dp
        val shape = RoundedCornerShape(DesignTokens.Radius.Scene)
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (compact) 240.dp else 280.dp)
                .heightIn(
                    min = if (compact) {
                        DesignTokens.Layout.SceneMinHeightCompact
                    } else {
                        DesignTokens.Layout.SceneMinHeight
                    },
                    max = 380.dp,
                )
                .clip(shape)
                .background(c.surface)
                .border(DesignTokens.Layout.Divider, c.line, shape),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // 天空：三段渐变，深浅色各有独立取值
                drawRect(
                    brush = Brush.verticalGradient(scene.skyGradient),
                    size = size,
                )

                // 三层山丘：far / mid / near，只是氛围，不承载数据
                val far = Path().apply {
                    moveTo(0f, h * 0.78f)
                    cubicTo(w * 0.28f, h * 0.62f, w * 0.58f, h * 0.86f, w, h * 0.70f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(far, scene.hillFar)
                val mid = Path().apply {
                    moveTo(0f, h * 0.84f)
                    cubicTo(w * 0.32f, h * 0.72f, w * 0.66f, h * 0.92f, w, h * 0.78f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(mid, scene.hillMid)
                val near = Path().apply {
                    moveTo(0f, h * 0.90f)
                    cubicTo(w * 0.35f, h * 0.80f, w * 0.68f, h * 0.97f, w, h * 0.86f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(near, scene.hillNear)

                // 太阳：径向光晕
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(scene.sunCore, scene.sunEdge, Color.Transparent),
                    ),
                    radius = h * 0.16f,
                    center = Offset(w * 0.84f, h * 0.18f),
                )

                // 两朵云：反向、错速漂移；减少动效时 cloudShift 恒 0
                val cloud = scene.cloud.copy(alpha = scene.cloudAlpha)
                val cloud1X = w * (0.16f + cloudShift * 0.55f)
                val cloud2X = w * (0.58f - cloudShift * 0.42f)
                drawCloud(cloud, Offset(cloud1X % w, h * 0.24f), h * 0.040f)
                drawCloud(cloud, Offset(cloud2X % w, h * 0.32f), h * 0.028f)
            }

            Text(
                caption ?: "平均健康 ${summary.averageHealth} · " +
                    "${summary.flourishing} 棵繁茂 · ${summary.withered} 棵需照顾",
                style = FortressType.Micro,
                color = c.ink,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(DesignTokens.Space.Md)
                    .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                    .background(c.surface.copy(alpha = 0.82f))
                    .padding(
                        horizontal = DesignTokens.Space.Md,
                        vertical = DesignTokens.Space.Xs,
                    ),
            )

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = if (compact) 4.dp else 6.dp,
                        end = if (compact) 4.dp else 6.dp,
                        bottom = DesignTokens.Space.Sm,
                    ),
            ) {
                trees.chunked(3).forEachIndexed { rowIndex, rowTrees ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = if (compact) {
                            Arrangement.spacedBy(0.dp)
                        } else {
                            Arrangement.spacedBy(2.dp)
                        },
                    ) {
                        rowTrees.forEachIndexed { colIndex, tree ->
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "查看${tree.zone.cn}",
                                    ) { onTreeClick(tree.zone) }
                                    .semantics(mergeDescendants = true) {
                                        contentDescription =
                                            "${tree.zone.cn}，${tree.stage.cn}，健康 ${tree.health}，连续 ${tree.streakDays} 天"
                                        stateDescription = tree.stage.cn
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                TreeArt(
                                    stage = tree.stage,
                                    health = tree.health,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(if (compact) 64.dp else 84.dp),
                                    animate = motionEnabled,
                                    phaseIndex = rowIndex * 3 + colIndex,
                                    zone = tree.zone,
                                )
                                Text(
                                    shortZoneName(tree.zone),
                                    style = FortressType.Micro,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    // withered 标签用琥珀色，只有状态徽章才用红
                                    color = if (tree.stage == GroveStage.WITHERED) c.yellow else c.inkSoft,
                                )
                                StageTicks(stage = tree.stage)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 三圆叠出一朵柔云，纯 Canvas 绘制，不使用任何位图资源。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCloud(
    color: Color,
    center: Offset,
    radius: Float,
) {
    drawCircle(color, radius, center)
    drawCircle(color, radius * 0.78f, Offset(center.x - radius * 0.9f, center.y + radius * 0.18f))
    drawCircle(color, radius * 0.70f, Offset(center.x + radius * 0.95f, center.y + radius * 0.22f))
}

private fun shortZoneName(zone: ZoneId): String = when (zone) {
    ZoneId.SLEEP -> "睡眠"
    ZoneId.STRENGTH -> "力量"
    ZoneId.NUTRITION -> "营养"
    ZoneId.SURFACE -> "皮肤"
    ZoneId.MIND -> "心理"
    ZoneId.POSTURE -> "体态"
}
