package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.ui.components.NavItem
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * Web 悬浮胶囊底栏（Q1 A+ 外观）。
 *
 * 五项等分、62dp 高、左右 12dp 边距、底部 12dp 悬浮、999 圆角、1dp 边框，
 * 选中项为 `--green-soft` 底 + `--green-deep` 字/图标。每项 48dp 触控高，
 * `Role.Tab` + `selected` + 中文 `stateDescription`，TalkBack 可线性导航。
 *
 * 只换外观：route 字符串、数量、层级、`mainRoutes` 全部不变；
 * 由 [com.fortresslife.foundlife.ui.components.FortressBottomBar] 转调，签名冻结。
 */
@Composable
fun CapsuleTabBar(
    items: List<NavItem>,
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalFortressColors.current
    val pill = RoundedCornerShape(DesignTokens.Radius.PillPercent)
    Box(
        modifier
            .fillMaxWidth()
            .padding(
                start = DesignTokens.Space.Md,
                end = DesignTokens.Space.Md,
                bottom = DesignTokens.Space.Md,
            ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(DesignTokens.Layout.TabBarHeight)
                .clip(pill)
                .background(c.surface.copy(alpha = 0.92f))
                .border(DesignTokens.Layout.Divider, c.line, pill)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEach { item ->
                val selected = currentRoute == item.route
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = DesignTokens.Touch.Comfortable)
                        .clip(pill)
                        .background(if (selected) c.greenSoft else c.surface.copy(alpha = 0f))
                        .clickable(
                            role = Role.Tab,
                            onClickLabel = item.label,
                        ) { onSelect(item.route) }
                        .semantics(mergeDescendants = true) {
                            this.selected = selected
                            this.role = Role.Tab
                            contentDescription = item.label
                            stateDescription = if (selected) "已选中" else "未选中"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        item.icon,
                        contentDescription = null,
                        tint = if (selected) c.greenDeep else c.muted,
                        modifier = Modifier.size(DesignTokens.Icon.Nav),
                    )
                    Text(
                        item.label,
                        style = FortressType.NavLabel,
                        color = if (selected) c.greenDeep else c.muted,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}
