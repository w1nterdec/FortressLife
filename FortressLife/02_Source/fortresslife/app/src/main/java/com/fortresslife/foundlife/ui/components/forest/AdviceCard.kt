package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 共享建议卡（Q3）：检修报告 `ReviewReportScreen` 与知识页 `KnowledgeScreen` 复用同一实现，
 * 不新建一级页、不接服务端建议引擎。
 *
 * radius 20dp / padding 18dp；标题 + 分区 + 可信度三色胶囊 + 理由 + 行动建议块 +
 * 来源 + 采纳 / 先不用。所有可点区域 ≥44dp。
 */
@Composable
fun AdviceCard(
    headline: String,
    zoneName: String,
    reason: String,
    action: String,
    confidence: Confidence,
    source: String,
    adopted: Boolean,
    onAdopt: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalFortressColors.current
    val shape = RoundedCornerShape(DesignTokens.Radius.Panel)
    val (badgeBg, badgeFg, badgeText) = when (confidence) {
        Confidence.HIGH -> Triple(c.greenSoft, c.greenInk, "可信度 高")
        Confidence.MEDIUM -> Triple(c.yellowSoft, c.yellowInk, "可信度 中")
        Confidence.LOW -> Triple(c.sunken, c.inkSoft, "可信度 低")
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(DesignTokens.Layout.Divider, c.line, shape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(headline, style = FortressType.TitleS, color = c.ink)
                Spacer(Modifier.height(2.dp))
                Text(zoneName, style = FortressType.Micro, color = c.inkSoft)
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                    .background(badgeBg)
                    .padding(horizontal = DesignTokens.Space.Sm, vertical = 2.dp),
            ) {
                Text(badgeText, style = FortressType.Micro, color = badgeFg, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(DesignTokens.Space.Md))
        Text(reason, style = FortressType.BodyM, color = c.inkSoft)

        Spacer(Modifier.height(DesignTokens.Space.Md))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                .background(c.sunken)
                .padding(DesignTokens.Space.Md),
        ) {
            Text(action, style = FortressType.BodyM, color = c.ink)
        }

        Spacer(Modifier.height(DesignTokens.Space.Md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(source, style = FortressType.Micro, color = c.muted, modifier = Modifier.weight(1f))
            AdviceAction(if (adopted) "已采纳" else "采纳", emphasized = adopted, onClick = onAdopt)
            AdviceAction("先不用", emphasized = false, onClick = onDismiss)
        }
    }
}

@Composable
private fun AdviceAction(text: String, emphasized: Boolean, onClick: () -> Unit) {
    val c = LocalFortressColors.current
    Box(
        Modifier
            .sizeIn(
                minWidth = DesignTokens.Touch.Min,
                minHeight = DesignTokens.Touch.Min,
            )
            .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
            .background(if (emphasized) c.greenDeep else c.sunken)
            .clickable(role = Role.Button, onClickLabel = text) { onClick() }
            .padding(horizontal = DesignTokens.Space.Md, vertical = DesignTokens.Space.Sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = FortressType.LabelS,
            color = if (emphasized) c.surface else c.inkSoft,
        )
    }
}
