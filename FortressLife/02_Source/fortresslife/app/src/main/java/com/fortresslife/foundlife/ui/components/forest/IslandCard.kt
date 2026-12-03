package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 奶油岛屿「悬浮岛屿卡」（v5.0 P1）。
 *
 * - 圆角 24dp（[DesignTokens.Radius.Scene]），内边距 16dp；
 * - 默认变体：surface 底 + 1px line 边框 + 两层阴影。设计稿
 *   `0 1px 2px rgba(87,70,44,.05), 0 16px 32px -16px rgba(87,70,44,.20)`
 *   用 Compose `shadow(elevation, ambient, spot)` 合并近似，颜色从 ink 派生，不写裸色值；
 * - [flat] 扁平变体：无阴影、tint（sunken）底、无边框；
 * - 卡片间距 12dp 由调用方的 `Arrangement.spacedBy` 承担，不在组件内写死。
 */
@Composable
fun IslandCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    flat: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalFortressColors.current
    val shape = RoundedCornerShape(DesignTokens.Radius.Scene)
    Column(
        modifier = modifier
            .then(
                if (!flat) Modifier.shadow(
                    elevation = 16.dp,
                    shape = shape,
                    ambientColor = c.ink.copy(alpha = 0.05f),
                    spotColor = c.ink.copy(alpha = 0.20f),
                ) else Modifier,
            )
            .clip(shape)
            .background(if (flat) c.sunken else c.surface)
            .then(
                if (!flat) Modifier.border(DesignTokens.Layout.Divider, c.line, shape) else Modifier,
            )
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
            )
            .padding(DesignTokens.Space.Lg),
        content = content,
    )
}
