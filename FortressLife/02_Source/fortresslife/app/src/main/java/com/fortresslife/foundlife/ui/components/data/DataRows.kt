package com.fortresslife.foundlife.ui.components.data

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.content.TaskDef
import com.fortresslife.foundlife.data.model.TaskKind

import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import kotlinx.coroutines.delay

/**
 * 极简数据行组件：完成圈、紧凑任务行、分组标签、1~5 体感刻度、顶栏。
 *
 * 任务行不再使用卡片；发丝线 + 52dp 行高保证高密度，同时完成圈保留 48dp
 * 触控目标。所有状态同时用文字/符号表达，不依赖颜色单通道。
 */

@Composable
fun CheckCircle(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    circleSize: androidx.compose.ui.unit.Dp = 24.dp,
) {
    val c = LocalFortressColors.current
    Box(
        modifier = modifier
            .size(DesignTokens.Touch.Comfortable)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(circleSize)
                .clip(CircleShape)
                .background(if (checked) c.accent else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = when {
                        !enabled -> c.line
                        checked -> c.accent
                        else -> c.lineStrong
                    },
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = c.surface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskCheckRow(
    task: TaskDef,
    checked: Boolean,
    enabled: Boolean,
    zoneState: ZoneState?,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 数量型任务当日累计值；BOOLEAN 忽略 */
    actual: Int = 0,
    /** 数量型任务 +/− 回调；为 null 时退化成普通勾选行 */
    onStep: ((Int) -> Unit)? = null,
    /** 周频次任务的「本周 n / m」标签 */
    weeklyLabel: String? = null,
) {
    val c = LocalFortressColors.current
    val delta = task.erosionMilli / 1000
    val fontScale = LocalDensity.current.fontScale
    val showStepper = !task.isBoolean && onStep != null
    val target = task.target.coerceAtLeast(1)
    val step = if (task.kind == TaskKind.DURATION) 5 else 1
    val progress = actual.coerceIn(0, target)
    val deltaText = when {
        delta < 0 -> "−${-delta}"
        delta > 0 -> "+$delta"
        else -> "0"
    }
    val deltaColor = when {
        delta < 0 -> c.greenInk
        delta > 0 -> c.redInk
        else -> c.inkSoft
    }
    // D 手势浇灌：按住整行蓄力灌满=完成（或撤销），中途松手取消，单击仍打开详情；
    // 数量型任务灌满=注入一格。TalkBack 走「详情→标记完成」备用路径，双通道兜底。
    var charging by remember { mutableStateOf(false) }
    val fill by animateFloatAsState(
        targetValue = if (charging) 1f else 0f,
        animationSpec = tween(600, easing = LinearEasing),
        label = "waterFill",
    )
    LaunchedEffect(charging) {
        if (charging) {
            delay(600)
            charging = false
            if (showStepper) {
                onStep?.invoke((progress + step).coerceAtMost(target))
            } else {
                onCheckedChange(!checked)
            }
        }
    }
    val fillColor = c.greenInk.copy(alpha = 0.22f)

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = DesignTokens.Layout.RowMin)
                .drawBehind {
                    if (fill > 0f) {
                        drawRect(color = fillColor, size = size.copy(width = size.width * fill))
                    }
                }
                .then(
                    if (enabled) {
                        Modifier.pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { onClick() },
                                onPress = {
                                    charging = true
                                    tryAwaitRelease()
                                    charging = false
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = buildString {
                        append(task.title)
                        append("，").append(task.zone.cn)
                        if (delta < 0) append("，侵蚀 $deltaText")
                        append("，基石 ${task.stones}")
                        if (showStepper) append("，进度 $progress / $target ${task.unitLabel}")
                        weeklyLabel?.let { append("，").append(it) }
                        zoneState?.let { append("，分区").append(it.name) }
                        append("，按住浇灌完成")
                    }
                    stateDescription = when {
                        checked -> "已完成"
                        showStepper && progress > 0 -> "进行中 $progress / $target"
                        else -> "未完成"
                    }
                    role = Role.Button
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckCircle(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                circleSize = if (fontScale > 1.3f) 28.dp else 24.dp,
            )

            Column(Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = FortressType.BodyL,
                    color = if (checked) c.inkSoft else c.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(DesignTokens.Space.Sm))

            if (showStepper) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StepButton(
                        icon = Icons.Filled.Remove,
                        label = "减少 ${task.title}",
                        enabled = enabled && progress > 0,
                    ) { onStep!!((progress - step).coerceAtLeast(0)) }
                    Text(
                        "$progress/$target",
                        style = FortressType.MetricS,
                        color = if (checked) c.greenInk else c.ink,
                    )
                    StepButton(
                        icon = Icons.Filled.Add,
                        label = "增加 ${task.title}",
                        enabled = enabled && progress < target,
                    ) { onStep!!((progress + step).coerceAtMost(target)) }
                }
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        deltaText,
                        style = FortressType.MetricS,
                        color = deltaColor,
                    )
                    Text(
                        "◆ ${task.stones}",
                        style = FortressType.Micro,
                        color = c.inkSoft,
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(DesignTokens.Layout.Hairline)
                .background(c.line),
        )
    }
}

@Composable
private fun StepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(DesignTokens.Touch.Min),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) c.inkSoft else c.line,
            modifier = Modifier.size(18.dp),
        )
    }
}


@Composable
fun DataSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalFortressColors.current
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = DesignTokens.Space.Xl, bottom = DesignTokens.Space.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, style = FortressType.LabelS, color = c.inkSoft)
            Spacer(Modifier.weight(1f))
            trailing?.invoke()
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(DesignTokens.Layout.Hairline)
                .background(c.line),
        )
    }
}

@Composable
fun ScoreScale(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LocalFortressColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        (1..5).forEach { score ->
            val selected = score == value
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(DesignTokens.Touch.Min)
                    .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                    .background(if (selected) c.accent else c.sunken)
                    .selectable(
                        selected = selected,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onValueChange(score) },
                    )
                    .semantics {
                        contentDescription = "$score 分"
                        stateDescription = if (selected) "已选择" else "未选择"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$score",
                    style = FortressType.MetricS,
                    color = if (selected) c.surface else if (enabled) c.inkSoft else c.lineStrong,
                )
            }
        }
    }
}

@Composable
fun DataTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalFortressColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.Touch.Comfortable)
            .background(c.canvas)
            .padding(horizontal = DesignTokens.Space.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(DesignTokens.Touch.Comfortable)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = c.ink,
                )
            }
        } else {
            Spacer(Modifier.width(DesignTokens.Space.Sm))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = FortressType.TitleM, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = FortressType.Micro, color = c.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
        } else {
            Spacer(Modifier.width(DesignTokens.Space.Sm))
        }
    }
}

/** 任务勾选后的一句话反馈；canUndo 为 true 时显示「取消记录」。 */
data class TaskFeedback(
    val taskId: String,
    val canUndo: Boolean,
    val text: String,
)

fun taskFeedback(task: TaskDef, checked: Boolean): TaskFeedback {
    val delta = task.erosionMilli / 1000
    val deltaText = if (delta < 0) "−${-delta}" else "+$delta"
    return TaskFeedback(
        taskId = task.id,
        canUndo = checked,
        text = if (checked) {
            "已记录 · 侵蚀 $deltaText · ◆+${task.stones}"
        } else {
            "已取消记录"
        },
    )
}

@Composable
fun FeedbackBar(
    message: String?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    if (message == null) return
    val c = LocalFortressColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen)
            .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
            .background(c.ink)
            .padding(horizontal = DesignTokens.Space.Md, vertical = DesignTokens.Space.Sm)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            message,
            style = FortressType.BodyM,
            color = c.surface,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.width(DesignTokens.Space.Md))
            Text(
                actionLabel,
                style = FortressType.LabelS,
                color = c.heat2,
                modifier = Modifier
                    .heightIn(min = DesignTokens.Touch.Min)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(vertical = DesignTokens.Space.Sm),
            )
        }
    }
}