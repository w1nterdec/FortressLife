package com.fortresslife.foundlife.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.domain.grove.GroveEngine
import com.fortresslife.foundlife.domain.grove.GroveSummary
import com.fortresslife.foundlife.ui.components.forest.IslandCard
import com.fortresslife.foundlife.ui.components.data.DataTopBar
import com.fortresslife.foundlife.ui.components.forest.ForestScene
import com.fortresslife.foundlife.ui.components.forest.TreeArt
import com.fortresslife.foundlife.ui.components.forest.ZoneCard
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 森林（Grove）—— 六个分区各长成一棵树。
 *
 * 全部由本地存档推导（[GroveEngine]，无网络），与后端 grove 使用同一套阈值。
 * **Q2**：场景与分区卡已上移为共享组件，本页与 home 用同一实现（[ForestScene] / [ZoneCard]），
 * 原私有 `GroveSceneCard` / `GroveZoneCard` 两份绘制实现已删除，避免复制粘贴与裸色值。
 * `grove` route 保留为二级回看页；点击树仍走 `onZoneClick` → `zone/{id}` 原有直达能力。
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
    val zoneStates = remember(save.zones) { save.zones.associateBy { it.zoneId } }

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
        item {
            ForestScene(
                trees = trees,
                summary = summary,
                onTreeClick = onZoneClick,
            )
        }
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
            ZoneCard(
                zoneName = tree.zone.cn,
                state = zoneStates[tree.zone]?.state ?: ZoneState.GREEN,
                health = tree.health,
                stage = tree.stage,
                streakDays = tree.streakDays,
                onClick = { onZoneClick(tree.zone) },
                modifier = Modifier
                    .padding(horizontal = DesignTokens.Space.Screen)
                    // 只垫顶部：相邻卡片间隔恰为 12dp（卡片间 gap 12）
                    .padding(top = DesignTokens.Space.Md),
            )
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

/** 首页上的森林入口卡（签名不变）：缩略图复用共享 [TreeArt]，动画关闭。 */
@Composable
fun GroveEntryCard(
    save: GameSave,
    bundle: ContentBundle?,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    val trees = remember(save.zones, save.dailyRecords, bundle) { GroveEngine.derive(save, bundle) }
    val summary = remember(trees) { GroveEngine.summary(trees) }
    IslandCard(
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
                        zone = tree.zone,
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
private fun GroveSummaryRow(summary: GroveSummary) {
    val c = LocalFortressColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Md),
    ) {
        GroveMetric("平均健康", summary.averageHealth.toString(), Modifier.weight(1f))
        GroveMetric("繁茂", summary.flourishing.toString(), Modifier.weight(1f))
        GroveMetric("需照顾", summary.withered.toString(), Modifier.weight(1f))
    }
}

@Composable
private fun GroveMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalFortressColors.current
    IslandCard(modifier = modifier) {
        Column {
            Text(label, style = FortressType.Micro, color = c.inkSoft)
            Spacer(Modifier.height(DesignTokens.Space.Xs))
            Text(value, style = FortressType.MetricM, color = c.ink)
        }
    }
}
