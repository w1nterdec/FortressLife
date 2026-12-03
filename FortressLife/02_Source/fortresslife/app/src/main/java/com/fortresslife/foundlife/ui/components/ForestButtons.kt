package com.fortresslife.foundlife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 奶油岛屿按钮三级（v5.0 P1）：全 App 只用这三种按钮。
 *
 * - [ForestPrimaryButton]：54dp 高、全圆、15sp/700、字距 0.04em（≈0.6sp）、渐变底
 *   （浅色 #6D8A68→#55704F，深色琥珀 #E8B877→#CF9450，色值在 Color.kt / DarkColor.kt），
 *   三层阴影用 `shadow(ambient, spot)` 合并近似，按下 translateY(1dp)；
 * - [ForestSecondaryButton]：54dp 高、surface 底、1px line 边框、14.5sp/700；
 * - [ForestGhostButton]：44dp 高、无边框无底色、13.5sp/700、sub（inkSoft）色、横内边距 14dp；
 * - [OptionChip]（选项片，不属于按钮三级）：40dp 高、全圆、1px line 边框、surface 底；
 *   选中态浅色为 ink 底 + bg 字，深色反转为燕麦底（chipSelectedBg/Text，主题感知）。
 */

@Composable
fun ForestPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LocalFortressColors.current
    val shape = RoundedCornerShape(DesignTokens.Radius.PillPercent)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .height(54.dp)
            .graphicsLayer { translationY = if (pressed) 1.dp.toPx() else 0f }
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = c.btnGradEnd.copy(alpha = 0.12f),
                spotColor = c.btnGradEnd.copy(alpha = 0.55f),
            )
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(c.btnGradStart, c.btnGradEnd)))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = text,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = FortressType.LabelS.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            ),
            color = c.btnText,
            maxLines = 1,
        )
    }
}

@Composable
fun ForestSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LocalFortressColors.current
    val shape = RoundedCornerShape(DesignTokens.Radius.PillPercent)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .height(54.dp)
            .graphicsLayer {
                val s = if (pressed) 0.98f else 1f
                scaleX = s
                scaleY = s
            }
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = c.ink.copy(alpha = 0.04f),
                spotColor = c.ink.copy(alpha = 0.25f),
            )
            .clip(shape)
            .background(c.surface)
            .border(DesignTokens.Layout.Divider, c.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = text,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = FortressType.LabelS.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
            color = c.ink,
            maxLines = 1,
        )
    }
}

@Composable
fun ForestGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LocalFortressColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .heightIn(min = DesignTokens.Touch.Min)
            .graphicsLayer {
                val s = if (pressed) 0.98f else 1f
                scaleX = s
                scaleY = s
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = text,
            ) { onClick() }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = FortressType.LabelS.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
            color = c.inkSoft,
            maxLines = 1,
        )
    }
}

@Composable
fun OptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalFortressColors.current
    val shape = RoundedCornerShape(DesignTokens.Radius.PillPercent)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .height(40.dp)
            .graphicsLayer {
                val s = if (pressed) 0.98f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(shape)
            .background(if (selected) c.chipSelectedBg else c.surface)
            .border(DesignTokens.Layout.Divider, c.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = text,
            ) { onClick() }
            .padding(horizontal = DesignTokens.Space.Lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = FortressType.LabelS.copy(
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) c.chipSelectedText else c.inkSoft,
            maxLines = 1,
        )
    }
}
