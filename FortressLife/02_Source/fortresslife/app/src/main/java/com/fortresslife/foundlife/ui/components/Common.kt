package com.fortresslife.foundlife.ui.components

import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.ui.components.forest.CapsuleTabBar
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressPalette
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

fun ZoneState.color(): Color = when (this) {
    ZoneState.GREEN -> FortressPalette.Green
    ZoneState.YELLOW -> FortressPalette.Yellow
    ZoneState.RED -> FortressPalette.Red
}

fun ZoneState.softColor(): Color = when (this) {
    ZoneState.GREEN -> FortressPalette.GreenSoft
    ZoneState.YELLOW -> FortressPalette.YellowSoft
    ZoneState.RED -> FortressPalette.RedSoft
}

fun ZoneState.label(): String = when (this) {
    ZoneState.GREEN -> "绿灯"
    ZoneState.YELLOW -> "黄灯"
    ZoneState.RED -> "红灯"
}

fun ZoneState.symbol(): String = when (this) {
    ZoneState.GREEN -> "●"
    ZoneState.YELLOW -> "▲"
    ZoneState.RED -> "■"
}

/**
 * 文字 / 图标 / 细线图形专用色。
 * 原 [ZoneState.color] 保留给插画与大面积色块；两者分离后正文对比度才达 WCAG AA。
 */
fun ZoneState.textColor(): Color = when (this) {
    ZoneState.GREEN -> FortressPalette.GreenInk
    ZoneState.YELLOW -> FortressPalette.YellowInk
    ZoneState.RED -> FortressPalette.RedInk
}

@Composable
fun StatePill(state: ZoneState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
            .background(state.softColor())
            .padding(horizontal = DesignTokens.Space.Sm, vertical = DesignTokens.Space.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = state.symbol(),
            color = state.textColor(),
            style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.width(DesignTokens.Space.Xs))
        Text(
            text = state.label(),
            color = state.textColor(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun ErosionBar(
    erosion: Int,
    state: ZoneState,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    // v2.0 P2：showLabel=false 时首页只画一条纯色进度条，TalkBack 完全读不到状态。
    // 这里把「侵蚀数值 + 灯色」合并成一条语义，保证色彩不是唯一信息通道。
    // P3-UI：填充改用 textColor()，让进度条与轨道底也满足 3:1 非文本对比。
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "侵蚀 $erosion / 100，${state.label()}"
                stateDescription = state.label()
            }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(DesignTokens.Layout.BarTrackHeight)
                .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                .background(LocalFortressColors.current.sunken)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(erosion.coerceIn(0, 100) / 100f)
                    .height(DesignTokens.Layout.BarTrackHeight)
                    .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
                    .background(state.textColor())
            )
        }
        if (showLabel) {
            Spacer(Modifier.height(DesignTokens.Space.Xs))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("侵蚀", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
                Text(
                    "$erosion / 100",
                    style = MaterialTheme.typography.bodySmall,
                    color = state.textColor(),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun StoneChip(stones: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
            .background(LocalFortressColors.current.sunken)
            .padding(horizontal = DesignTokens.Space.Md, vertical = DesignTokens.Space.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("◆", color = LocalFortressColors.current.stoneInk, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(DesignTokens.Space.Xs))
        Text(
            "$stones",
            style = MaterialTheme.typography.labelLarge,
            color = LocalFortressColors.current.ink,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun FortressCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    // B2：形状与间距统一走刻度；按压时轻微缩放作为即时反馈。
    // 静态截图下 scale 恒为 1f，不触发动画，因此不影响 golden 基线。
    val shape = RoundedCornerShape(DesignTokens.Radius.Md)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = tween(DesignTokens.Motion.FastMs),
        label = "cardPress",
    )
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(LocalFortressColors.current.surface)
            .border(DesignTokens.Layout.Divider, LocalFortressColors.current.line, shape)
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ) else Modifier
            )
            .padding(DesignTokens.Space.Lg),
        content = content,
    )
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = LocalFortressColors.current.ink,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun TopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(LocalFortressColors.current.canvas)
            .padding(horizontal = DesignTokens.Space.Sm, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = LocalFortressColors.current.ink)
            }
        } else {
            Spacer(Modifier.width(DesignTokens.Space.Sm))
        }
        Column(Modifier.weight(1f)) {
            // v2.0 P2：去掉 maxLines=1 + Ellipsis，200% 字体下标题允许自然换行而不是被截断
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = LocalFortressColors.current.ink,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
            }
        }
        actions?.invoke()
        Spacer(Modifier.width(6.dp))
    }
}

data class NavItem(val route: String, val label: String, val icon: ImageVector)

val bottomNavItems = listOf(
    NavItem("home", "森林", Icons.Outlined.Today),
    NavItem("records", "记录", Icons.Outlined.BarChart),
    NavItem("fortress", "堡垒", Icons.Outlined.Shield),
    NavItem("knowledge", "知识", Icons.AutoMirrored.Outlined.MenuBook),
    NavItem("me", "我的", Icons.Outlined.Person),
)

/**
 * 底栏外观换成 Web 悬浮胶囊（Q1 A+）。公开签名 `(currentRoute, onSelect)` 一字未改，
 * 只把函数体改为转调共享的 [CapsuleTabBar]；route 字符串、数量、层级、`mainRoutes`
 * 与 32 张 golden 用例的按名调用均不受影响。
 */
@Composable
fun FortressBottomBar(currentRoute: String?, onSelect: (String) -> Unit) {
    CapsuleTabBar(
        items = bottomNavItems,
        currentRoute = currentRoute,
        onSelect = onSelect,
    )
}

@Composable
fun KeyValueRow(key: String, value: String, valueColor: Color = Color.Unspecified) {
    val resolvedValueColor = if (valueColor == Color.Unspecified) LocalFortressColors.current.ink else valueColor
    Row(
        Modifier.fillMaxWidth().heightIn(min = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(key, style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.inkSoft)
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = resolvedValueColor, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun HDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(LocalFortressColors.current.line.copy(alpha = 0.6f))
    )
}

@Composable
fun QuoteBlock(text: String, accent: Color = Color.Unspecified) {
    val resolvedAccent = if (accent == Color.Unspecified) LocalFortressColors.current.accent else accent
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
            .background(resolvedAccent.copy(alpha = 0.07f))
            .padding(DesignTokens.Space.Md),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .heightIn(min = 34.dp)
                .background(resolvedAccent.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalFortressColors.current.inkSoft,
        )
    }
}

@Composable
fun Chip(text: String, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.PillPercent),
        color = if (selected) LocalFortressColors.current.accent else LocalFortressColors.current.sunken,
        modifier = Modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.PillPercent))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = DesignTokens.Space.Md, vertical = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) LocalFortressColors.current.surface else LocalFortressColors.current.inkSoft,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
