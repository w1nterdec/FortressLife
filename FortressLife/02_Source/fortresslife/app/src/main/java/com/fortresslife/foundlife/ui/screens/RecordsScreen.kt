package com.fortresslife.foundlife.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.core.time.LocalGameToday
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.domain.engine.InsightEngine
import com.fortresslife.foundlife.ui.components.data.DataSectionLabel
import com.fortresslife.foundlife.ui.components.data.DataTopBar
import com.fortresslife.foundlife.ui.components.data.Heatmap
import com.fortresslife.foundlife.ui.components.data.WeekBar
import com.fortresslife.foundlife.ui.components.data.WeeklyBars
import com.fortresslife.foundlife.ui.components.forest.StoneLedgerSection
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalContentBundle
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 记录 / 年鉴入口。
 *
 * 只呈现已有数据：12 / 52 周热力图、本周有记录天数与记录日平均完成率、
 * 六分区当前侵蚀与近 4 周任务记录带来的实际侵蚀变化。
 * 不生成「连续天数」或完美主义指标。
 */
@Composable
fun RecordsScreen(
    save: GameSave,
    onOpenReview: () -> Unit,
    onOpenZone: (ZoneId) -> Unit,
) {
    val c = LocalFortressColors.current
    val today = LocalGameToday.current
    var weeks by rememberSaveable { mutableIntStateOf(12) }

    val weekStart = today.minusDays(6).toString()
    val weekEnd = today.toString()
    val digest = remember(save.dailyRecords, save.events, save.training, save.zones, today) {
        InsightEngine().weekly(save, today)
    }
    val recordedDays = digest.recordedDays
    val avgRate = digest.averageRate
    val highest = save.zones.maxByOrNull { it.erosion }

    val impactFrom = today.minusDays(27).toString()
    val impactByZone = save.dailyRecords
        .filter { it.logicalDate in impactFrom..weekEnd }
        .flatMap { it.items }
        .groupBy { it.zone }
        .mapValues { (_, items) -> items.sumOf { it.erosionDelta } }

    LazyColumn(
        Modifier.fillMaxSize().background(c.canvas),
        contentPadding = PaddingValues(bottom = DesignTokens.Space.Xl),
    ) {
        item {
            DataTopBar(
                title = "记录",
                subtitle = today.format(DateTimeFormatter.ofPattern("yyyy.MM.dd · EEE", Locale.SIMPLIFIED_CHINESE)),
                trailing = {
                    Text(
                        "${save.dailyRecords.size} 天",
                        style = FortressType.MetricS,
                        color = c.inkSoft,
                        modifier = Modifier.padding(end = DesignTokens.Space.Sm),
                    )
                },
            )
        }

        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SummaryMetric(
                    label = "本周有记录",
                    value = "$recordedDays / ${digest.elapsedDays}",
                    unit = "天",
                    modifier = Modifier.weight(1f),
                )
                MetricDivider()
                SummaryMetric(
                    label = "记录日平均",
                    value = avgRate?.let { "${(it * 100).roundToInt()}" } ?: "—",
                    unit = if (avgRate == null) "" else "%",
                    modifier = Modifier.weight(1f),
                )
                MetricDivider()
                SummaryMetric(
                    label = "最高侵蚀",
                    value = "${highest?.erosion ?: 0}",
                    unit = highest?.zoneId?.shortCn ?: "—",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen)) {
                DataSectionLabel(text = "本周")
                WeeklyBars(
                    bars = digest.days.map { point ->
                        WeekBar(
                            label = weekdayShort(point.date),
                            rate = point.rate,
                            recorded = point.recorded,
                            backfilled = point.backfilled,
                            done = point.done,
                            required = point.required,
                            future = point.future,
                        )
                    },
                    modifier = Modifier.padding(vertical = DesignTokens.Space.Md),
                )
                Row(Modifier.fillMaxWidth()) {
                    SmallStat("任务", "${digest.baselineDone} / ${digest.baselineRequired}", Modifier.weight(1f))
                    SmallStat("训练", "${digest.trainingCount} 次", Modifier.weight(1f))
                    SmallStat("自建", "${digest.customDone} 项", Modifier.weight(1f))
                }
                if (digest.backfilledItems > 0) {
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    Text(
                        "其中补记 ${digest.backfilledItems} 项",
                        style = FortressType.Micro,
                        color = c.inkSoft,
                    )
                }
                digest.focusZone?.let { focus ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(role = Role.Button, onClickLabel = "查看${focus.cn}详情") {
                                onOpenZone(focus)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "本周关注",
                            style = FortressType.Micro,
                            color = c.inkSoft,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${focus.cn} · 侵蚀 ${digest.focusErosion}",
                            style = FortressType.BodyM,
                            color = c.ink,
                        )
                        Text("  ›", style = FortressType.BodyM, color = c.accent)
                    }
                }
            }
        }

        item {
            DataSectionLabel(
                text = "热力图",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Xs)) {
                        RangeTab("12 周", weeks == 12) { weeks = 12 }
                        RangeTab("52 周", weeks == 52) { weeks = 52 }
                    }
                },
            )
        }

        item {
            Heatmap(
                records = save.dailyRecords,
                today = today,
                weeks = weeks,
                cell = if (weeks == 52) 10.dp else DesignTokens.Layout.HeatCellLarge,
                gap = DesignTokens.Layout.HeatGapLarge,
                showWeekdayLabels = true,
                fillWidth = weeks == 12,
                modifier = Modifier.padding(horizontal = DesignTokens.Space.Screen),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("少", style = FortressType.Micro, color = c.inkSoft)
                listOf(c.heat0, c.heat1, c.heat2, c.heat3, c.heat4).forEach { color ->
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(color)
                            .border(1.dp, c.line.copy(alpha = 0.75f), RoundedCornerShape(2.dp)),
                    )
                }
                Text("多", style = FortressType.Micro, color = c.inkSoft)
                Spacer(Modifier.weight(1f))
                val rangeStart = today.minusDays((weeks * 7L - 1)).toString()
                Text(
                    "共 ${save.dailyRecords.count { it.baselineDone > 0 && it.logicalDate >= rangeStart }} 天有记录",
                    style = FortressType.Micro,
                    color = c.inkSoft,
                )
            }
        }

        item {
            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen)) {
                DataSectionLabel(
                    text = "六分区",
                    trailing = {
                        Text(
                            "近 4 周任务影响",
                            style = FortressType.Micro,
                            color = c.inkSoft,
                            modifier = Modifier.padding(end = DesignTokens.Space.Xs),
                        )
                    },
                )
                save.zones.sortedBy { it.zoneId.ordinal }.forEach { zone ->
                    ZoneImpactRow(
                        zoneId = zone.zoneId,
                        erosion = zone.erosion,
                        state = zone.state,
                        impact = impactByZone[zone.zoneId] ?: 0,
                        onClick = { onOpenZone(zone.zoneId) },
                    )
                }
            }
        }

        item {
            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen)) {
                DataSectionLabel(text = "检修")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClickLabel = "开始月度检修", onClick = onOpenReview)
                        .padding(vertical = DesignTokens.Space.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("月度检修", style = FortressType.BodyM, color = c.ink)
                        Text(
                            "问卷 · 建议不超过 2 条",
                            style = FortressType.Micro,
                            color = c.inkSoft,
                        )
                    }
                    Text("开始 ›", style = FortressType.LabelS, color = c.accent)
                }
            }
        }

        // Q4 / U-3：石头账本放在「检修」之后。bundle 由 FortressNavHost 通过
        // LocalContentBundle 提供；签名不变、不新增参数、不伪造逐条石头金额。
        item {
            val bundle = LocalContentBundle.current
            StoneLedgerSection(save = save, bundle = bundle)
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalFortressColors.current
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label $value $unit"
        },
    ) {
        Text(label, style = FortressType.Micro, color = c.inkSoft)
        Spacer(Modifier.height(DesignTokens.Space.Xs))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = FortressType.MetricM, color = c.ink)
            Text(
                unit,
                style = FortressType.Micro,
                color = c.inkSoft,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun SmallStat(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalFortressColors.current
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label $value"
        },
    ) {
        Text(label, style = FortressType.Micro, color = c.inkSoft)
        Text(value, style = FortressType.BodyM, color = c.ink)
    }
}

private fun weekdayShort(isoDate: String): String = runCatching {
    val day = java.time.LocalDate.parse(isoDate).dayOfWeek.value
    listOf("一", "二", "三", "四", "五", "六", "日")[day - 1]
}.getOrDefault("·")

@Composable
private fun MetricDivider() {
    val c = LocalFortressColors.current
    Box(
        Modifier
            .padding(horizontal = DesignTokens.Space.Sm)
            .height(32.dp)
            .sizeIn(minWidth = 1.dp)
            .background(c.line),
    )
}

@Composable
private fun RangeTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalFortressColors.current
    Box(
        Modifier
            .sizeIn(minWidth = DesignTokens.Touch.Min, minHeight = DesignTokens.Touch.Min)
            .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
            .background(if (selected) c.accentSoft else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = FortressType.LabelS,
            color = if (selected) c.accent else c.inkSoft,
        )
    }
}

@Composable
private fun ZoneImpactRow(
    zoneId: ZoneId,
    erosion: Int,
    state: ZoneState,
    impact: Int,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    val barColor = when (state) {
        ZoneState.GREEN -> c.inkSoft
        ZoneState.YELLOW -> c.yellowInk
        ZoneState.RED -> c.redInk
    }
    val impactText = when {
        impact < 0 -> "−${-impact}"
        impact > 0 -> "+$impact"
        else -> "0"
    }
    val impactColor = when {
        impact < 0 -> c.greenInk
        impact > 0 -> c.redInk
        else -> c.inkSoft
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "查看${zoneId.cn}详情", onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription =
                    "${zoneId.cn}，侵蚀 $erosion / 100，近 4 周任务影响 $impactText"
            }
            .padding(top = DesignTokens.Space.Md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(zoneId.cn, style = FortressType.BodyM, color = c.ink)
                    if (state != ZoneState.GREEN) {
                        Text(
                            "  ${state.symbol}",
                            style = FortressType.Micro,
                            color = barColor,
                        )
                    }
                }
                Text("侵蚀 $erosion / 100", style = FortressType.Micro, color = c.inkSoft)
            }
            Text(impactText, style = FortressType.MetricS, color = impactColor)
        }
        Spacer(Modifier.height(DesignTokens.Space.Sm))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(c.sunken),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((erosion.coerceIn(0, 100) / 100f))
                    .fillMaxHeight()
                    .background(barColor),
            )
        }
        Spacer(Modifier.height(DesignTokens.Space.Md))
        Box(Modifier.fillMaxWidth().height(DesignTokens.Layout.Hairline).background(c.line))
    }
}

private val ZoneState.symbol: String
    get() = when (this) {
        ZoneState.GREEN -> "●"
        ZoneState.YELLOW -> "▲"
        ZoneState.RED -> "■"
    }

private val ZoneId.shortCn: String
    get() = when (this) {
        ZoneId.SLEEP -> "睡眠"
        ZoneId.STRENGTH -> "肌力"
        ZoneId.NUTRITION -> "营养"
        ZoneId.SURFACE -> "体表"
        ZoneId.MIND -> "精神"
        ZoneId.POSTURE -> "体态"
    }