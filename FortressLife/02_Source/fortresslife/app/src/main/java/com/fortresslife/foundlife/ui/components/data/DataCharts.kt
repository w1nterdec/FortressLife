package com.fortresslife.foundlife.ui.components.data

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.FortressZone
import com.fortresslife.foundlife.data.model.LevelProgress
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

/**
 * 极简数据组件：完成环、分区脉条、关卡节奏、热力图。
 *
 * 所有颜色走 [LocalFortressColors]，浅色/深色同一套组件；
 * 语义信息同时包含文字与数值，不依赖颜色单通道。
 */

@Composable
fun CompletionRing(
    done: Int,
    required: Int,
    modifier: Modifier = Modifier,
    ringSize: Dp = DesignTokens.Layout.RingSize,
    stroke: Dp = DesignTokens.Layout.RingStroke,
    showText: Boolean = true,
) {
    val c = LocalFortressColors.current
    val safeRequired = required.coerceAtLeast(1)
    val safeDone = done.coerceIn(0, safeRequired)
    val progress = safeDone.toFloat() / safeRequired
    val tickColor = c.lineStrong
    val track = c.sunken
    val fill = c.accent
    val fontScale = LocalDensity.current.fontScale
    val showCenter = showText && fontScale <= 1.4f

    Box(
        modifier = modifier
            .size(ringSize)
            .semantics {
                contentDescription = "今日完成 $safeDone / $safeRequired 项，达标线 80%"
                stateDescription = if (progress >= Balance.LEVEL_PASS_RATE) "已达标" else "未达标"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = stroke.toPx()
            val diameter = size.minDimension - strokePx
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            val gap = if (safeRequired <= 1) 0f else 10f
            val slot = 360f / safeRequired
            repeat(safeRequired) { index ->
                if (index < safeDone) {
                    drawArc(
                        color = fill,
                        startAngle = -90f + index * slot + gap / 2f,
                        sweepAngle = slot - gap,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                }
            }

            // 80% 达标刻度：在环带上切一小段径向刻度
            val tickAngle = Math.toRadians((-90f + 288f).toDouble())
            val radius = diameter / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawLine(
                color = tickColor,
                start = Offset(
                    center.x + (radius - strokePx * 0.65f) * cos(tickAngle).toFloat(),
                    center.y + (radius - strokePx * 0.65f) * sin(tickAngle).toFloat(),
                ),
                end = Offset(
                    center.x + (radius + strokePx * 0.65f) * cos(tickAngle).toFloat(),
                    center.y + (radius + strokePx * 0.65f) * sin(tickAngle).toFloat(),
                ),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        if (showCenter) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$safeDone", style = FortressType.MetricL, color = c.ink)
                    Text(
                        " / $safeRequired",
                        style = FortressType.MetricS,
                        color = c.inkSoft,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                Text(
                    if (progress >= Balance.LEVEL_PASS_RATE) "已达标" else "还差 ${(safeRequired - safeDone).coerceAtLeast(0)} 项",
                    style = FortressType.Micro,
                    color = if (progress >= Balance.LEVEL_PASS_RATE) c.greenInk else c.inkSoft,
                )
            }
        } else if (showText) {
            // 大字号下只保留完成数；完整分母在环外文本里，避免文字溢出环
            Text("$safeDone", style = FortressType.MetricM, color = c.ink)
        }
    }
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

@Composable
fun ZonePulseStrip(
    zones: List<FortressZone>,
    onZoneClick: (ZoneId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalFortressColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        zones.sortedBy { it.zoneId.ordinal }.forEach { zone ->
            val barColor = when (zone.state) {
                ZoneState.GREEN -> c.greenInk
                ZoneState.YELLOW -> c.yellowInk
                ZoneState.RED -> c.redInk
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                    .clickable(role = Role.Button) { onZoneClick(zone.zoneId) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${zone.zoneId.cn}，${zone.state.label()}，侵蚀 ${zone.erosion} / 100"
                        role = Role.Button
                    }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${zone.erosion}",
                        style = FortressType.MetricS,
                        color = c.ink,
                    )
                    if (zone.state != ZoneState.GREEN) {
                        Text(
                            zone.state.symbol(),
                            style = FortressType.Micro,
                            color = barColor,
                            modifier = Modifier.padding(start = 1.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Canvas(
                    Modifier
                        .height(DesignTokens.Layout.ZoneBarHeight)
                        .width(DesignTokens.Layout.ZoneBarWidth),
                ) {
                    val w = size.width
                    val h = size.height
                    val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    drawRoundRect(color = c.sunken, cornerRadius = radius)
                    val filled = if (zone.erosion <= 0) {
                        0f
                    } else {
                        (h * (zone.erosion.coerceIn(0, 100) / 100f)).coerceAtLeast(4.dp.toPx())
                    }
                    if (filled > 0f) {
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(0f, h - filled),
                            size = Size(w, filled),
                            cornerRadius = radius,
                        )
                    }
                    val redLineY = h * 0.2f
                    drawLine(
                        color = c.lineStrong,
                        start = Offset(0f, redLineY),
                        end = Offset(w, redLineY),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    zone.zoneId.shortCn,
                    style = FortressType.Micro,
                    color = c.inkSoft,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun ZoneState.label(): String = when (this) {
    ZoneState.GREEN -> "绿灯"
    ZoneState.YELLOW -> "黄灯"
    ZoneState.RED -> "红灯"
}

private fun ZoneState.symbol(): String = when (this) {
    ZoneState.GREEN -> "●"
    ZoneState.YELLOW -> "▲"
    ZoneState.RED -> "■"
}

@Composable
fun LevelTrack(
    progress: LevelProgress?,
    modifier: Modifier = Modifier,
    days: Int = Balance.LEVEL_DAYS,
) {
    val c = LocalFortressColors.current
    val cycles = progress?.cycles ?: emptyList()
    val currentIndex = when {
        cycles.isEmpty() -> 0
        cycles.size >= days -> days - 1
        else -> cycles.size - 1
    }
    val recorded = cycles.count { it.required > 0 && it.done.toFloat() / it.required >= Balance.LEVEL_PASS_RATE }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "关卡进度 $recorded / $days 天达标"
                stateDescription = if (progress?.status?.name == "PASSED") "已通关" else "进行中"
            },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(days) { index ->
            val cycle = cycles.getOrNull(index)
            val ratio = if (cycle == null || cycle.required == 0) -1f else cycle.done.toFloat() / cycle.required
            val color = when {
                ratio < 0f -> c.sunken
                ratio >= Balance.LEVEL_PASS_RATE -> c.accent
                ratio > 0f -> c.accentSoft
                else -> c.sunken
            }
            val isCurrent = index == currentIndex
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(DesignTokens.Radius.Xs))
                    .background(color)
                    .then(
                        if (isCurrent) {
                            Modifier
                                .clip(RoundedCornerShape(DesignTokens.Radius.Xs))
                                .background(c.ink.copy(alpha = 0.12f))
                        } else Modifier
                    ),
            )
        }
    }
}

/** 周报柱数据；UI 不直接依赖引擎，避免把领域对象带进组件层 */
data class WeekBar(
    val label: String,
    val rate: Float,
    val recorded: Boolean,
    val backfilled: Boolean,
    val done: Int,
    val required: Int,
    /** 还没到的日子：只留空槽，不画成 0% */
    val future: Boolean = false,
)

/**
 * 最近 7 天完成率柱条（Compose 自绘，不引图表库）。
 *
 * 空白天画基线而不是红色；补记日加描边，和当天记录区分开。
 * 不写「连续 N 天」，只表达「这一天记录了什么」。
 */
@Composable
fun WeeklyBars(
    bars: List<WeekBar>,
    modifier: Modifier = Modifier,
) {
    val c = LocalFortressColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { bar ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                        contentDescription = buildString {
                            append(bar.label).append("，")
                            append(
                                when {
                                    bar.future -> "还没到"
                                    bar.required == 0 && !bar.recorded -> "无记录"
                                    else -> "完成 ${bar.done} / ${bar.required}"
                                }
                            )
                            if (bar.backfilled) append("，含补记")
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.62f)
                            .height(2.dp)
                            .background(c.line),
                    )
                    val filled = if (bar.rate <= 0f) 0f else (bar.rate.coerceIn(0f, 1f) * 52f)
                    if (filled > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.62f)
                                .height(filled.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (bar.rate >= Balance.LEVEL_PASS_RATE) c.accent else c.accentSoft)
                                .then(
                                    if (bar.backfilled) {
                                        Modifier.border(1.dp, c.lineStrong, RoundedCornerShape(2.dp))
                                    } else Modifier
                                ),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    bar.label,
                    style = FortressType.Micro,
                    color = if (bar.recorded) c.inkSoft else c.lineStrong,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun Heatmap(
    records: List<DailyTaskRecord>,
    today: LocalDate,
    modifier: Modifier = Modifier,
    weeks: Int = 12,
    cell: Dp = DesignTokens.Layout.HeatCell,
    gap: Dp = DesignTokens.Layout.HeatGap,
    showWeekdayLabels: Boolean = false,
    /** 短区间（如 12 周）按可用宽度放大格子，让热力图成为页面主体而不是居中的小方块 */
    fillWidth: Boolean = false,
    onDayClick: ((LocalDate) -> Unit)? = null,
) {
    val c = LocalFortressColors.current
    val byDate = remember(records) { records.associateBy { it.logicalDate } }
    val safeWeeks = weeks.coerceAtLeast(1)
    val endOfWeek = today.plusDays((7 - today.dayOfWeek.value).toLong())
    val start = endOfWeek.minusDays((safeWeeks * 7 - 1).toLong())
    val scroll = rememberScrollState()

    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 12 周时格子铺不满整行：fillWidth 时按可用宽度放大（封顶 26dp），
        // 否则让「星期标签 + 网格」整体居中；52 周时内容超宽，startPad 归零，
        // 标签固定、网格横向滚动。
        val labelWidth = if (showWeekdayLabels) 12.dp + gap else 0.dp
        val fitted = (maxWidth - labelWidth - gap * (safeWeeks - 1)) * (1f / safeWeeks)
        val cellSize = if (fillWidth) fitted.coerceIn(cell, 26.dp) else cell
        val contentWidth = labelWidth + cellSize * safeWeeks + gap * (safeWeeks - 1)
        val startPad = ((maxWidth - contentWidth) / 2).coerceAtLeast(0.dp)
        Row {
            Spacer(Modifier.width(startPad))
            if (showWeekdayLabels) {
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    listOf("一", "", "三", "", "五", "", "日").forEach { label ->
                        Box(Modifier.height(cellSize).width(12.dp), contentAlignment = Alignment.CenterStart) {
                            Text(label, style = FortressType.Micro, color = c.inkSoft)
                        }
                    }
                }
                Spacer(Modifier.width(gap))
            }
            Box(Modifier.weight(1f).horizontalScroll(scroll)) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(safeWeeks) { week ->
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            repeat(7) { day ->
                                val index = week * 7 + day
                                val date = start.plusDays(index.toLong())
                                val record = byDate[date.toString()]
                                val level = when {
                                    date > today -> -1
                                    record == null -> 0
                                    record.completionRate >= 0.8f -> 4
                                    record.completionRate >= 0.6f -> 3
                                    record.completionRate >= 0.4f -> 2
                                    record.completionRate > 0f -> 1
                                    else -> 0
                                }
                                val color = when (level) {
                                    -1 -> c.heat0.copy(alpha = 0.28f)
                                    0 -> c.heat0
                                    1 -> c.heat1
                                    2 -> c.heat2
                                    3 -> c.heat3
                                    else -> c.heat4
                                }
                                Box(
                                    Modifier
                                        .size(cellSize)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(color)
                                        .border(
                                            width = 1.dp,
                                            color = if (level <= 0) {
                                                c.line.copy(alpha = if (level == -1) 0.35f else 0.75f)
                                            } else {
                                                Color.Transparent
                                            },
                                            shape = RoundedCornerShape(2.dp),
                                        )
                                        .then(
                                            if (onDayClick != null && date <= today) {
                                                Modifier.clickable(role = Role.Button) { onDayClick(date) }
                                            } else Modifier
                                        )
                                        .semantics {
                                            val state = when {
                                                date > today -> "未来"
                                                record == null -> "无记录"
                                                else -> "完成 ${record.baselineDone} / ${record.baselineRequired}"
                                            }
                                            contentDescription = "${date.monthValue}月${date.dayOfMonth}日，$state"
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}