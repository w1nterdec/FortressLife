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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.domain.grove.GroveStage
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 六分区卡（2 列网格）：名称 + 状态徽章 + 健康条 + 阶段/健康值元信息。
 *
 * 状态不只靠颜色：徽章带中文「绿灯/黄灯/红灯」+ ●▲■ 形状 + 健康数值，
 * 灰度模式下仍可辨。`withered` 阶段标签用琥珀色，不出现红叉或「失败」。
 * 点击打开 [ForestTreeSheet]（Web 的树详情交互模式）。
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
    val shape = RoundedCornerShape(DesignTokens.Radius.Md)
    val badgeBg = when (state) {
        ZoneState.GREEN -> c.greenSoft
        ZoneState.YELLOW -> c.yellowSoft
        ZoneState.RED -> c.redSoft
    }
    val badgeFg = when (state) {
        ZoneState.GREEN -> c.greenInk
        ZoneState.YELLOW -> c.yellowInk
        ZoneState.RED -> c.redInk
    }
    val barColor = when (state) {
        ZoneState.GREEN -> c.green
        ZoneState.YELLOW -> c.yellow
        ZoneState.RED -> c.red
    }
    val stateLabel = when (state) {
        ZoneState.GREEN -> "绿灯"
        ZoneState.YELLOW -> "黄灯"
        ZoneState.RED -> "红灯"
    }
    val stateSymbol = when (state) {
        ZoneState.GREEN -> "●"
        ZoneState.YELLOW -> "▲"
        ZoneState.RED -> "■"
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                zoneName,
                style = FortressType.TitleS,
                color = c.ink,
                modifier = Modifier.weight(1f),
            )
            Row(
                Modifier
                    .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                    .background(badgeBg)
                    .padding(horizontal = DesignTokens.Space.Sm, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stateSymbol, style = FortressType.Micro, color = badgeFg)
                Spacer(Modifier.width(DesignTokens.Space.Xs))
                Text(
                    stateLabel,
                    style = FortressType.Micro,
                    color = badgeFg,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(DesignTokens.Space.Sm))
        Box(
            Modifier
                .fillMaxWidth()
                .height(DesignTokens.Layout.BarTrackHeight)
                .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                .background(c.sunken),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((health.coerceIn(0, 100) / 100f))
                    .height(DesignTokens.Layout.BarTrackHeight)
                    .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                    .background(barColor),
            )
        }
        Spacer(Modifier.height(DesignTokens.Space.Sm))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stage.cn,
                style = FortressType.Micro,
                // withered 是「需照顾」，用琥珀色而不是红色
                color = if (stage == GroveStage.WITHERED) c.yellowInk else c.inkSoft,
            )
            Text(
                "健康 $health",
                style = FortressType.Micro,
                color = c.inkSoft,
            )
        }
    }
}
