package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fortresslife.foundlife.domain.grove.GroveTree
import com.fortresslife.foundlife.ui.components.ForestGhostButton
import com.fortresslife.foundlife.ui.components.ForestPrimaryButton
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import com.fortresslife.foundlife.ui.theme.LocalForestSceneColors
import kotlinx.coroutines.delay

/**
 * 浇水时刻（C 浇水时刻 + D 手势浇灌融合的仪式层，v5.0）。
 *
 * 白天在打卡页用长按浇灌「收集水滴」（[com.fortresslife.foundlife.ui.components.data.TaskCheckRow]），
 * 晚上点「浇水时刻」打开本覆盖层：雨落 → 六棵树喝水生长 → 今日小结，
 * 「完成结算」按钮才调用 `onSettle`（= 原「结束今天」的 GameViewModel 写入路径）。
 * 全屏 Dialog，零新依赖，纯 Canvas 雨效，不写裸色值。
 *
 * 规则不变：结算只走现有提交入口；树不会死，雨只是仪式不是奖惩。
 */
@Composable
fun WateringMoment(
    trees: List<GroveTree>,
    doneCount: Int,
    requiredCount: Int,
    stonesEarned: Int,
    onSettle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalFortressColors.current
    val scene = LocalForestSceneColors.current
    var raining by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1400)
        raining = false
    }
    val growScale by animateFloatAsState(
        targetValue = if (raining) 1f else 1.06f,
        animationSpec = tween(500),
        label = "growScale",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(scene.skyGradient))) {
            if (raining) {
                val transition = rememberInfiniteTransition(label = "rain")
                val rainPhase by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "rainPhase",
                )
                Canvas(Modifier.fillMaxSize()) {
                    val drops = 28
                    for (i in 0 until drops) {
                        val x = size.width * (0.04f + 0.92f * i / drops)
                        val offset = (rainPhase + i * 0.037f) % 1f
                        val y = offset * (size.height + 40f) - 20f
                        drawLine(
                            color = scene.hillFar,
                            start = Offset(x, y - 14f),
                            end = Offset(x, y),
                            strokeWidth = 3f,
                        )
                    }
                }
            }
            Column(Modifier.fillMaxSize().padding(DesignTokens.Space.Screen)) {
                Spacer(Modifier.height(DesignTokens.Space.Xl))
                Text("浇水时刻", style = FortressType.TitleL, color = c.ink)
                Text(
                    if (raining) "六棵树正在喝水…" else "它们今天喝饱了。",
                    style = FortressType.BodyM,
                    color = c.inkSoft,
                )
                Spacer(Modifier.weight(1f))
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.Sm)) {
                    trees.chunked(3).forEach { rowTrees ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Sm),
                        ) {
                            rowTrees.forEach { tree ->
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .graphicsLayer {
                                            scaleX = growScale
                                            scaleY = growScale
                                            transformOrigin = TransformOrigin(0.5f, 0.96f)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TreeArt(
                                        stage = tree.stage,
                                        health = tree.health,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(84.dp),
                                        animate = false,
                                        zone = tree.zone,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!raining) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DesignTokens.Radius.Scene))
                            .background(c.surface)
                            .padding(DesignTokens.Space.Lg),
                    ) {
                        Text("今日小结", style = FortressType.TitleS, color = c.ink)
                        Spacer(Modifier.height(DesignTokens.Space.Xs))
                        Text(
                            "完成 $doneCount / $requiredCount · ◆+$stonesEarned",
                            style = FortressType.BodyM,
                            color = c.inkSoft,
                        )
                    }
                    Spacer(Modifier.height(DesignTokens.Space.Md))
                    ForestPrimaryButton(text = "完成结算", onClick = onSettle, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(DesignTokens.Space.Xs))
                    ForestGhostButton(text = "再看看", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
