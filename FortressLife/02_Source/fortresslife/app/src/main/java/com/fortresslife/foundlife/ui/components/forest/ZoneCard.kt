package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.domain.grove.GroveStage
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 六分区卡（2 列网格，v5.0 P3 极简版）。
 *
 * 只留树名与 5 格阶段刻度（stage/5）：「在长个儿」「睡得香」这类状态小字、
 * 健康条与百分比一律删除。状态信息仍保留在 TalkBack 语义里（色彩不是唯一通道），
 * 公开签名与调用方零改动；withered 阶段刻度用琥珀色，不出现红叉或「失败」。
 */
@Composable
fun ZoneCard(
    zoneName: String,
    state: ZoneState,
    health: Int,
    stage: GroveStage,
    streakDays: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalFortressColors.current
    val shape = RoundedCornerShape(DesignTokens.Radius.Panel)
    val stateLabel = when (state) {
        ZoneState.GREEN -> "绿灯"
        ZoneState.YELLOW -> "黄灯"
        ZoneState.RED -> "红灯"
    }

    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.Touch.Comfortable)
            .clip(shape)
            .background(c.surface)
            .border(DesignTokens.Layout.Divider, c.line, shape)
            .clickable(role = Role.Button, onClickLabel = "查看$zoneName") { onClick() }
            .semantics(mergeDescendants = true) {
                contentDescription = "$zoneName，$stateLabel，阶段 ${stage.cn}，健康 $health，连续 $streakDays 天"
                stateDescription = stateLabel
            }
            .padding(DesignTokens.Space.Lg),
    ) {
        Text(zoneName, style = FortressType.TitleS, color = c.ink)
        Spacer(Modifier.height(DesignTokens.Space.Sm))
        StageTicks(stage = stage)
    }
}

/**
 * 5 格阶段刻度（stage/5）：只显示刻度，不显示百分比数字与细进度条。
 * SEEDLING 1 格 / SAPLING 2 / GROWING 3 / FLOURISHING 4 / WITHERED 0（琥珀色，「需照顾」不是失败）。
 * 首页森林树下与分区卡共用同一实现。
 */
@Composable
fun StageTicks(stage: GroveStage) {
    val c = LocalFortressColors.current
    val filled = when (stage) {
        GroveStage.SEEDLING -> 1
        GroveStage.SAPLING -> 2
        GroveStage.GROWING -> 3
        GroveStage.FLOURISHING -> 4
        GroveStage.WITHERED -> 0
    }
    val tint = if (stage == GroveStage.WITHERED) c.yellow else c.greenDeep
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(5) { i ->
            Box(
                Modifier
                    .size(width = 8.dp, height = 3.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (i < filled) tint else c.line),
            )
        }
    }
}
