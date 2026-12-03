package com.fortresslife.foundlife.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.core.time.LocalGameToday
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.LevelStatus
import com.fortresslife.foundlife.ui.components.data.DataSectionLabel
import com.fortresslife.foundlife.ui.components.data.DataTopBar
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * 「堡垒」与「我的」两个 Hub。
 *
 * Phase A 只做入口聚合，不新增业务逻辑：所有行都跳到既有 route，
 * 旧的 stories / skins / levels / training / settings 屏幕原样保留。
 */
@Composable
fun FortressHubScreen(
    save: GameSave,
    onNavigate: (String) -> Unit,
) {
    val c = LocalFortressColors.current
    val today = LocalGameToday.current
    val currentLevel = remember(save.levels, today) {
        save.levels.levels.firstOrNull {
            it.status == LevelStatus.ACTIVE || it.status == LevelStatus.GRACE
        }
    }
    val levelDay = currentLevel?.let { level ->
        runCatching {
            (ChronoUnit.DAYS.between(LocalDate.parse(level.startDate), today).toInt() + 1)
                .coerceIn(1, Balance.LEVEL_DAYS)
        }.getOrDefault(1)
    } ?: 0

    LazyColumn(
        Modifier.fillMaxSize().background(c.canvas),
        contentPadding = PaddingValues(bottom = DesignTokens.Space.Xl),
    ) {
        item { DataTopBar(title = "堡垒", subtitle = "年鉴与收集") }

        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        currentLevel?.let { "第 ${it.levelId} 关" } ?: "主线已完成",
                        style = FortressType.TitleL,
                        color = c.ink,
                    )
                    Text(
                        currentLevel?.let {
                            "第 $levelDay / ${Balance.LEVEL_DAYS} 天 · 达成 ${(it.attainment * 100).roundToInt()}%"
                        } ?: "全部关卡已结算",
                        style = FortressType.Micro,
                        color = c.inkSoft,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("◆ ${save.wallet.stones}", style = FortressType.MetricM, color = c.ink)
                    Text("基石", style = FortressType.Micro, color = c.inkSoft)
                }
            }
        }

        item {
            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen)) {
                DataSectionLabel(text = "主线")
                HubRow(
                    title = "关卡列表",
                    subtitle = "六关 · 每关 14 天 · 80% 通关",
                    onClick = { onNavigate("levels") },
                )

                DataSectionLabel(text = "森林")
                HubRow(
                    title = "我的森林",
                    subtitle = "六棵树 · 由侵蚀与连续天数推导",
                    onClick = { onNavigate("grove") },
                )

                DataSectionLabel(text = "收集")
                HubRow(
                    title = "故事集",
                    subtitle = "由真实记录与检修生成 · ${save.stories.size} 篇",
                    onClick = { onNavigate("stories") },
                )
                HubRow(
                    title = "装饰",
                    subtitle = "皮肤只改强调色，不提供数值加成",
                    onClick = { onNavigate("skins") },
                )

                DataSectionLabel(text = "档案")
                HubRow(
                    title = "训练记录",
                    subtitle = "训练动作、组数与疼痛反馈 · ${save.training.size} 次",
                    onClick = { onNavigate("training") },
                )
            }
        }
    }
}

@Composable
fun MeHubScreen(
    save: GameSave,
    versionName: String,
    onNavigate: (String) -> Unit,
) {
    val c = LocalFortressColors.current

    LazyColumn(
        Modifier.fillMaxSize().background(c.canvas),
        contentPadding = PaddingValues(bottom = DesignTokens.Space.Xl),
    ) {
        item { DataTopBar(title = "我的", subtitle = "数据与设置") }

        item {
            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen)) {
                // v5.0 P1：岛屿坞只留 森林/浇水/我的 三项，原底栏的 记录/堡垒/知识
                // 入口移到这里，route 名与路由表一个不改
                DataSectionLabel(text = "入口")
                HubRow(
                    title = "记录",
                    subtitle = "周记录、热力图与石头账本",
                    onClick = { onNavigate("records") },
                )
                HubRow(
                    title = "堡垒",
                    subtitle = "关卡、森林与收集",
                    onClick = { onNavigate("fortress") },
                )
                HubRow(
                    title = "知识",
                    subtitle = "手册知识库与锚点",
                    onClick = { onNavigate("knowledge") },
                )

                DataSectionLabel(text = "数据")
                HubRow(
                    title = "设置与备份",
                    subtitle = "导出、导入、备份提醒、清除数据",
                    onClick = { onNavigate("settings") },
                )
                HubRow(
                    title = "日历日志",
                    subtitle = "应急周期、历史记录与检修报告",
                    onClick = { onNavigate("calendar") },
                )

                DataSectionLabel(text = "报告")
                HubRow(
                    title = "月度检修",
                    subtitle = "问卷 → 锚定手册的建议",
                    onClick = { onNavigate("review?kind=MONTHLY") },
                )
                HubRow(
                    title = "季度评估",
                    subtitle = "维稳时代的趋势与计划",
                    onClick = { onNavigate("review?kind=QUARTERLY") },
                )

                DataSectionLabel(text = "关于")
                InfoRow("版本", versionName)
                InfoRow("存储", "仅本机 · ${save.dailyRecords.size} 天记录")
                InfoRow("网络", "无网络 · 无账号")
                Spacer(Modifier.height(DesignTokens.Space.Lg))
                Text(
                    "本 App 不提供医疗诊断，不替代医生。",
                    style = FortressType.Micro,
                    color = c.inkSoft,
                )
            }
        }
    }
}

@Composable
private fun HubRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clickable(role = Role.Button, onClickLabel = "打开$title", onClick = onClick)
                .padding(vertical = DesignTokens.Space.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = FortressType.BodyM, color = c.ink)
                Text(subtitle, style = FortressType.Micro, color = c.inkSoft)
            }
            Text("›", style = FortressType.TitleM, color = c.inkSoft)
        }
        Box(Modifier.fillMaxWidth().height(DesignTokens.Layout.Hairline).background(c.line))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = LocalFortressColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.Touch.Min)
            .padding(vertical = DesignTokens.Space.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = FortressType.BodyM, color = c.inkSoft, modifier = Modifier.weight(1f))
        Text(value, style = FortressType.BodyM, color = c.ink)
    }
    Box(Modifier.fillMaxWidth().height(DesignTokens.Layout.Hairline).background(c.line))
}