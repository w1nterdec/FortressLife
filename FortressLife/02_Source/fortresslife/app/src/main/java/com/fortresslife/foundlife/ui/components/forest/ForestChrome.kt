package com.fortresslife.foundlife.ui.components.forest

import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import java.time.LocalDate

/**
 * 森林「外围」组件（§3.4 `ForestChrome` 组）：
 * [QuickActions] / [MoreRecordsSection] / [ForestTopBar] / [ForestToast] /
 * [ForestSpinner] / [ForestSkeleton] / [ForestConfirmDialog]。
 *
 * 顶栏刷新 = 调用方重读本机存档并重组 UI，**不发网络请求**（离线红线）。
 * 所有可点击元素 ≥44dp，主要动作 48dp；Toast 用 `LiveRegionMode.Polite` 等价 Web 的
 * `role=status aria-live=polite`。
 */

/** 三个快捷胶囊：结算今天 / 今日任务（带数量 pill）/ 看看建议。 */
@Composable
fun QuickActions(
    onSettle: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenAdvice: () -> Unit,
    undoneCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        QuickPill("结算今天", null, Modifier.weight(1f), onSettle)
        QuickPill("今日任务", undoneCount, Modifier.weight(1f), onOpenTasks)
        QuickPill("看看建议", null, Modifier.weight(1f), onOpenAdvice)
    }
}

@Composable
private fun QuickPill(
    label: String,
    count: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    Box(
        modifier
            .heightIn(min = DesignTokens.Touch.Comfortable)
            .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
            .background(c.greenSoft)
            .clickable(role = Role.Button, onClickLabel = label) { onClick() }
            .padding(horizontal = DesignTokens.Space.Md, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = FortressType.LabelS,
                color = c.greenDeep,
                fontWeight = FontWeight.SemiBold,
            )
            if (count != null && count > 0) {
                Spacer(Modifier.width(DesignTokens.Space.Xs))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                        .background(c.greenDeep)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(count.toString(), style = FortressType.Micro, color = c.surface)
                }
            }
        }
    }
}

/**
 * 「更多记录」折叠区（Q1 A+）。
 *
 * 标题常驻，默认收起、由 `HomeScreen` 用 `rememberSaveable` 记忆展开态，一次点击即展开；
 * 原有完成环 / 关卡节奏 / 六分区脉条 / 12 周热力图 / 应急开关 / 页脚 / `submitDay` /
 * `FeedbackBar` 通过带默认值的 [content] 槽原样传入，**一项不删、仍可从 home 直达**。
 *
 * 其余业务回调按 §3.4 全部保留透传（本组件只做折叠容器，不新增 ViewModel 方法）；
 * 未使用的参数以 `@Suppress` 标注，避免无谓的编译告警。
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun MoreRecordsSection(
    save: GameSave,
    record: DailyTaskRecord?,
    bundle: ContentBundle?,
    today: LocalDate,
    locked: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onToggleTask: (String, Boolean) -> Unit,
    onOpenRecords: () -> Unit,
    onOpenGrove: () -> Unit,
    onZoneClick: (ZoneId) -> Unit,
    onEmergencyToggle: (Boolean) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onOpenLevels: () -> Unit,
    onOpenSettings: () -> Unit,
    content: @Composable () -> Unit = {},
) {
    val c = LocalFortressColors.current
    val shape = RoundedCornerShape(DesignTokens.Radius.Panel)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm)
            .clip(shape)
            .background(c.surface)
            .border(DesignTokens.Layout.Divider, c.line, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = DesignTokens.Touch.Comfortable)
                .clickable(role = Role.Button, onClickLabel = "更多记录") {
                    onExpandedChange(!expanded)
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = "更多记录"
                    stateDescription = if (expanded) "已展开" else "已收起"
                }
                .padding(horizontal = DesignTokens.Space.Lg, vertical = DesignTokens.Space.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("更多记录", style = FortressType.TitleS, color = c.ink, modifier = Modifier.weight(1f))
            Text(if (expanded) "收起 −" else "展开 +", style = FortressType.LabelS, color = c.greenDeep)
        }
        if (expanded) {
            content()
        }
    }
}

/** 顶栏：品牌 + 平均健康 / 石头两个 chip + 刷新；refresh 只重读本机存档。 */
@Composable
fun ForestTopBar(
    averageHealth: Int,
    stones: Int,
    onRefresh: () -> Unit,
    compact: Boolean,
) {
    val c = LocalFortressColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.surface.copy(alpha = 0.86f))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!compact) {
            Text("筑基人生", style = FortressType.TitleS, color = c.ink)
            Spacer(Modifier.width(DesignTokens.Space.Md))
        }
        StatChip("平均健康 $averageHealth", Modifier)
        Spacer(Modifier.width(DesignTokens.Space.Xs))
        StatChip("◆ $stones", Modifier)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .sizeIn(
                    minWidth = DesignTokens.Touch.Min,
                    minHeight = DesignTokens.Touch.Min,
                )
                .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                .border(DesignTokens.Layout.Divider, c.line, RoundedCornerShape(DesignTokens.Radius.PillPercent))
                .clickable(role = Role.Button, onClickLabel = "刷新") { onRefresh() },
            contentAlignment = Alignment.Center,
        ) {
            Text("刷新", style = FortressType.Micro, color = c.inkSoft)
        }
    }
}

@Composable
private fun StatChip(text: String, modifier: Modifier = Modifier) {
    val c = LocalFortressColors.current
    Box(
        modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
            .background(c.sunken)
            .padding(horizontal = DesignTokens.Space.Md, vertical = 5.dp),
    ) {
        Text(text, style = FortressType.Micro, color = c.ink)
    }
}

/** 胶囊 Toast；`LiveRegionMode.Polite` 等价 Web 的 `role=status aria-live=polite`。 */
@Composable
fun ForestToast(
    message: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    val c = LocalFortressColors.current
    Box(
        modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
            .background(if (isError) c.red else c.ink)
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = message
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(message, style = FortressType.BodyM, color = c.surface)
    }
}

/** 34dp 转轮，颜色取主题强调色，不新增动效库。 */
@Composable
fun ForestSpinner(modifier: Modifier = Modifier) {
    val c = LocalFortressColors.current
    CircularProgressIndicator(
        modifier = modifier.size(34.dp),
        color = c.accent,
        strokeWidth = 3.dp,
    )
}

/** 三段骨架屏；[animate] 为 false（减少动效）时 alpha 恒定、循环动画停止。 */
@Composable
fun ForestSkeleton(modifier: Modifier = Modifier, animate: Boolean = true) {
    val c = LocalFortressColors.current
    val transition = rememberInfiniteTransition(label = "forestSkeleton")
    val phase by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = if (animate) 0.75f else 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    Column(
        modifier.fillMaxWidth().padding(DesignTokens.Space.Lg),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.Md),
    ) {
        listOf(1f, 0.8f, 0.6f).forEach { fraction ->
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(14.dp)
                    .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                    .background(c.sunken.copy(alpha = phase)),
            )
        }
    }
}

/** 22dp 圆角二次确认；清空数据 / 覆盖导入等危险操作保留此确认。 */
@Composable
fun ForestConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    danger: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalFortressColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(DesignTokens.Radius.Modal),
            color = c.surface,
        ) {
            Column(Modifier.padding(DesignTokens.Space.Xl)) {
                Text(title, style = FortressType.TitleM, color = c.ink)
                Spacer(Modifier.height(DesignTokens.Space.Md))
                Text(body, style = FortressType.BodyM, color = c.inkSoft)
                Spacer(Modifier.height(DesignTokens.Space.Lg))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("取消", c.sunken, c.ink, Modifier.weight(1f), onDismiss)
                    DialogButton(
                        confirmText,
                        if (danger) c.red else c.greenDeep,
                        c.surface,
                        Modifier.weight(1f),
                        onConfirm,
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogButton(
    text: String,
    background: androidx.compose.ui.graphics.Color,
    foreground: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = DesignTokens.Touch.Comfortable)
            .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
            .background(background)
            .clickable(role = Role.Button, onClickLabel = text) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = FortressType.LabelS, color = foreground)
    }
}
