package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.provider.Settings
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/** 「我的」页及其三个子入口（记录/堡垒/知识）的选中归属路由组。 */
private val meGroupRoutes = setOf("me", "records", "fortress", "knowledge")

/**
 * 奶油岛屿「岛屿坞」导航（v5.0 P1）。
 *
 * - 悬浮：宽收束至 ≤272dp 居中、距底 12dp、内边距 6dp、全圆角、1px line 边框；
 * - 液态玻璃近似：0.72 半透明底（用户拍板提高透明度）+ 顶部内折射高光渐变；
 *   真 backdrop blur 需 API 31+ 且第三方 haze 撞依赖白名单红线，维持近似；
 * - 阴影 `0 18px 36px -12px rgba(60,45,25,.35) + inset 0 1px 0 rgba(255,255,255,.6)`
 *   用 Compose `shadow(ambient, spot)` 合并近似，颜色从 ink 派生，不写裸色值；
 * - 三项：森林（叶形）· 浇水（水滴，中央）· 我的（人形）；
 *   标签 10sp/700、图标 18dp、未选中 faint（muted）色；
 *   选中指示是 ink 玻璃拇指，切换时 350ms 平滑滑动（减动效时直接落位）；
 *   每项触控高 ≥ 44dp（`Touch.Comfortable`），`Role.Tab` + 中文 stateDescription；
 * - 中央浇水钮 48×48dp、上抬 18dp（Token JSON 为准，非 Gallery 样张的 50dp/16dp）、
 *   图标 21dp、底色与阴影同主按钮渐变；**浇水是动作不是路由**——经 `onSelect("tasks")`
 *   打开既有打卡页，不新增路由。
 *
 * 由 [com.fortresslife.foundlife.ui.components.FortressBottomBar] 转调，签名冻结；
 * 路由表与 21 条 composable route 一个不改，只换底栏 chrome。
 */
@Composable
fun IslandDock(
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalFortressColors.current
    val pill = RoundedCornerShape(DesignTokens.Radius.PillPercent)
    val reducedMotion = Settings.Global.getFloat(
        LocalContext.current.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
    Box(
        modifier
            .fillMaxWidth()
            .padding(bottom = DesignTokens.Space.Md)
            .height(DesignTokens.Layout.TabBarHeight + 18.dp),
    ) {
        BoxWithConstraints(
            Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 272.dp)
                .fillMaxWidth()
                .height(DesignTokens.Layout.TabBarHeight)
                .shadow(
                    elevation = 18.dp,
                    shape = pill,
                    ambientColor = c.ink.copy(alpha = 0.06f),
                    spotColor = c.ink.copy(alpha = 0.35f),
                )
                .clip(pill)
                .background(c.surface.copy(alpha = 0.72f))
                .background(
                    Brush.verticalGradient(
                        listOf(c.canvas.copy(alpha = 0.55f), c.canvas.copy(alpha = 0f), c.canvas.copy(alpha = 0f)),
                    ),
                )
                .border(DesignTokens.Layout.Divider, c.line, pill)
                .padding(6.dp),
        ) {
            val itemW = maxWidth / 3f
            val meSelected = currentRoute in meGroupRoutes
            val thumbX by animateDpAsState(
                targetValue = if (meSelected) itemW * 2f else 0.dp,
                animationSpec = if (reducedMotion) snap() else tween(350, easing = FastOutSlowInEasing),
                label = "dockThumb",
            )
            if (meSelected || currentRoute == "home") {
                Box(
                    Modifier
                        .offset(x = thumbX)
                        .width(itemW)
                        .fillMaxHeight()
                        .clip(pill)
                        .background(c.ink.copy(alpha = 0.78f))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    c.canvas.copy(alpha = 0.28f),
                                    c.canvas.copy(alpha = 0f),
                                    c.canvas.copy(alpha = 0f),
                                ),
                            ),
                        ),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DockItem(Icons.Outlined.Eco, "森林", currentRoute == "home", Modifier.weight(1f)) {
                    onSelect("home")
                }
                Spacer(Modifier.weight(1f))
                // 记录/堡垒/知识从「我的」进入，这三页让「我的」保持选中，导航感知连贯
                DockItem(
                    Icons.Outlined.Person,
                    "我的",
                    meSelected,
                    Modifier.weight(1f),
                ) {
                    onSelect("me")
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(48.dp)
                .shadow(
                    elevation = 14.dp,
                    shape = CircleShape,
                    ambientColor = c.btnGradEnd.copy(alpha = 0.12f),
                    spotColor = c.btnGradEnd.copy(alpha = 0.55f),
                )
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(c.btnGradStart, c.btnGradEnd)))
                .background(
                    Brush.verticalGradient(
                        listOf(c.canvas.copy(alpha = 0.5f), c.canvas.copy(alpha = 0f), c.canvas.copy(alpha = 0f)),
                    ),
                )
                .border(DesignTokens.Layout.Divider, c.canvas.copy(alpha = 0.55f), CircleShape)
                .clickable(role = Role.Button, onClickLabel = "浇水 · 打开今日任务") { onSelect("tasks") }
                .semantics(mergeDescendants = true) { contentDescription = "浇水 · 打开今日任务" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.WaterDrop,
                contentDescription = null,
                tint = c.btnText,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun DockItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    val pill = RoundedCornerShape(DesignTokens.Radius.PillPercent)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(
        modifier
            .heightIn(min = DesignTokens.Touch.Comfortable)
            .graphicsLayer {
                val s = if (pressed) 0.97f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(pill)

            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClickLabel = label,
            ) { onClick() }
            .semantics(mergeDescendants = true) {
                this.selected = selected
                this.role = Role.Tab
                contentDescription = label
                stateDescription = if (selected) "已选中" else "未选中"
            }
            .padding(horizontal = DesignTokens.Space.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) c.canvas else c.muted,
            modifier = Modifier.size(18.dp),
        )
        Text(
            label,
            style = FortressType.NavLabel.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            // 未选中标签是文字而非装饰，faint（muted）在坞底上仅 ~3.7:1，用 inkSoft 达标
            color = if (selected) c.canvas else c.inkSoft,
        )
    }
}
