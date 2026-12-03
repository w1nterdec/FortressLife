package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.domain.grove.GroveTree
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 树详情 BottomSheet（Web `dialog.sheet` 的原生等价物）。
 *
 * 顶部 26dp 圆角：90dp 插画 + 3 项 KV（健康 / 侵蚀 / 连续）+ 该分区任务 + 红灯说明。
 * 点击「查看分区详情」仍走原有 `zone/{zoneId}` 直达能力，不新增路由。
 * 全部数据来自本地 `GroveTree` / `ZoneState` / 任务记录，零网络。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForestTreeSheet(
    tree: GroveTree,
    zoneState: ZoneState,
    tasks: List<TaskItemView>,
    redHint: String?,
    onDismiss: () -> Unit,
    onZoneDetail: () -> Unit,
) {
    val c = LocalFortressColors.current
    val topShape = RoundedCornerShape(
        topStart = DesignTokens.Radius.Sheet,
        topEnd = DesignTokens.Radius.Sheet,
    )
    val stateLabel = when (zoneState) {
        ZoneState.GREEN -> "绿灯"
        ZoneState.YELLOW -> "黄灯"
        ZoneState.RED -> "红灯"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(topShape)
                .background(c.surface),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(bottom = DesignTokens.Space.Xl),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(90.dp)) {
                        TreeArt(
                            stage = tree.stage,
                            health = tree.health,
                            modifier = Modifier.fillMaxSize(),
                            animate = false,
                            zone = tree.zone,
                        )
                    }
                    Spacer(Modifier.width(DesignTokens.Space.Md))
                    Column(Modifier.weight(1f)) {
                        Text(tree.zone.cn, style = FortressType.TitleM, color = c.ink)
                        Text(
                            "${tree.stage.cn} · $stateLabel",
                            style = FortressType.Micro,
                            color = c.inkSoft,
                        )
                        Text(
                            "上次照顾：${tree.lastTended ?: "还没有记录"}",
                            style = FortressType.Micro,
                            color = c.muted,
                        )
                    }
                }

                Spacer(Modifier.height(DesignTokens.Space.Lg))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Sm)) {
                    SheetMetric("健康度", tree.health.toString(), Modifier.weight(1f))
                    SheetMetric("侵蚀", tree.erosion.toString(), Modifier.weight(1f))
                    SheetMetric("连续", "${tree.streakDays} 天", Modifier.weight(1f))
                }

                Spacer(Modifier.height(DesignTokens.Space.Lg))
                Text("这个分区的任务", style = FortressType.TitleS, color = c.ink)
                Spacer(Modifier.height(DesignTokens.Space.Sm))
                if (tasks.isEmpty()) {
                    Text(
                        "今天没有这个分区的任务。",
                        style = FortressType.BodyM,
                        color = c.inkSoft,
                    )
                } else {
                    tasks.forEach { task ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = DesignTokens.Space.Xs)
                                .clip(RoundedCornerShape(DesignTokens.Radius.Md))
                                .background(c.sunken)
                                .padding(DesignTokens.Space.Md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(task.title, style = FortressType.BodyM, color = c.ink)
                                Text(task.tierLabel, style = FortressType.Micro, color = c.inkSoft)
                            }
                            Text(
                                if (task.done) "已完成" else "待完成",
                                style = FortressType.Micro,
                                color = if (task.done) c.greenInk else c.inkSoft,
                            )
                        }
                    }
                }

                if (redHint != null) {
                    Spacer(Modifier.height(DesignTokens.Space.Md))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                            .background(c.yellowSoft)
                            .border(DesignTokens.Layout.Divider, c.line, RoundedCornerShape(DesignTokens.Radius.Sm))
                            .padding(DesignTokens.Space.Md),
                    ) {
                        Text(redHint, style = FortressType.BodyM, color = c.yellowInk)
                    }
                }

                Spacer(Modifier.height(DesignTokens.Space.Lg))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = DesignTokens.Touch.Comfortable)
                        .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                        .background(c.greenDeep)
                        .clickable(role = Role.Button, onClickLabel = "查看分区详情") { onZoneDetail() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("查看分区详情", style = FortressType.LabelS, color = c.surface)
                }
            }
        }
    }
}

@Composable
private fun SheetMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalFortressColors.current
    Column(
        modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
            .background(c.sunken)
            .padding(DesignTokens.Space.Md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = FortressType.Micro, color = c.inkSoft)
        Text(value, style = FortressType.MetricS, color = c.ink)
    }
}
