package com.fortresslife.foundlife.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.core.time.LocalGameToday
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.TaskDef
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.TaskKind
import com.fortresslife.foundlife.data.model.TaskSchedule
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.domain.grove.GroveEngine
import com.fortresslife.foundlife.domain.grove.GroveStage
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.ui.components.FortressCard
import com.fortresslife.foundlife.ui.components.StatePill
import com.fortresslife.foundlife.ui.components.TopBar
import com.fortresslife.foundlife.ui.components.data.CompletionRing
import com.fortresslife.foundlife.ui.components.data.DataSectionLabel
import com.fortresslife.foundlife.ui.components.data.DataTopBar
import com.fortresslife.foundlife.ui.components.data.FeedbackBar
import com.fortresslife.foundlife.ui.components.data.ScoreScale
import com.fortresslife.foundlife.ui.components.data.TaskCheckRow
import com.fortresslife.foundlife.ui.components.data.TaskFeedback
import com.fortresslife.foundlife.ui.components.data.taskFeedback
import com.fortresslife.foundlife.ui.components.forest.StageTicks
import com.fortresslife.foundlife.ui.components.forest.TreeArt
import com.fortresslife.foundlife.ui.components.forest.WateringMoment
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * 今日任务：紧凑行 + 任务详情 BottomSheet。
 *
 * 勾选即落库；底部不再有「提交今日打卡」大按钮。达标后顶部出现「结束今天」，
 * 只负责触发结算/事件/关卡刷新。体感默认收起，展开后即时保存。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayTasksScreen(
    save: GameSave,
    bundle: ContentBundle,
    today: LocalDate,
    record: DailyTaskRecord?,
    locked: Boolean,
    onBack: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onScores: (Int?, Int?) -> Unit,
    onSubmit: () -> Unit,
    onOpenKnowledge: (String) -> Unit,
    onEmergency: (Boolean) -> Unit,
    onProgress: (String, Int) -> Unit = { _, _ -> },
    onCreateTask: (
        String, ZoneId, TaskKind, Int, String, TaskSchedule, Int, Set<Int>,
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onArchiveTask: (String, Boolean) -> Unit = { _, _ -> },
) {
    val c = LocalFortressColors.current
    val emergency = save.emergency.isOn(today)
    val baseline = bundle.baselineTasks()
    val advanced = bundle.advancedTasks()
    val custom = save.customTasks
        .filter { !it.archived && it.scheduledOn(today) && it.tier == TaskTier.CUSTOM }
        .sortedBy { it.createdAt }
    val required = record?.baselineRequired ?: if (emergency) 2 else 6
    val done = record?.baselineDone ?: 0
    val rate = (done.toFloat() / required.coerceAtLeast(1)).coerceIn(0f, 1f)
    val doneIds = record?.items?.filter { it.done }?.map { it.taskId }?.toSet() ?: emptySet()
    val itemsById = record?.items?.associateBy { it.taskId }.orEmpty()
    val zoneOf = remember(save.zones) { save.zones.associateBy { it.zoneId } }
    val settled = record?.settled == true
    val canEnd = !locked && !settled && rate >= Balance.LEVEL_PASS_RATE
    val remaining = (required - done).coerceAtLeast(0)

    // v2.0 P2：体感在进程重建后不归零
    var energy by rememberSaveable(record?.logicalDate, record?.energyScore) {
        mutableIntStateOf(record?.energyScore ?: 3)
    }
    var stress by rememberSaveable(record?.logicalDate, record?.stressScore) {
        mutableIntStateOf(record?.stressScore ?: 3)
    }
    var bodyOpen by rememberSaveable { mutableStateOf(false) }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var newTaskOpen by rememberSaveable { mutableStateOf(false) }
    var archiveOpen by rememberSaveable { mutableStateOf(false) }
    // 浇水时刻：「结束今天」先过仪式覆盖层，确认后才走 onSubmit 写入
    var showWateringMoment by rememberSaveable { mutableStateOf(false) }
    val archived = save.customTasks.filter { it.archived }.sortedByDescending { it.createdAt }
    val detailTask = (baseline + advanced + custom).firstOrNull { it.id == detailId }
    var feedback by remember { mutableStateOf<TaskFeedback?>(null) }

    LaunchedEffect(feedback) {
        val current = feedback ?: return@LaunchedEffect
        delay(3500)
        if (feedback == current) feedback = null
    }

    Box(Modifier.fillMaxSize().background(c.canvas)) {
        Column(Modifier.fillMaxSize()) {
        DataTopBar(
            title = "今日任务",
            subtitle = today.format(DateTimeFormatter.ofPattern("M 月 d 日")) + " · 04:00 换日",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = {
                        val anchor = baseline.firstOrNull()?.manualAnchor
                        if (anchor != null) onOpenKnowledge(anchor)
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = "查看知识库",
                        tint = c.inkSoft,
                    )
                }
            },
        )

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = DesignTokens.Space.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompletionRing(
                        done = done,
                        required = required,
                        ringSize = DesignTokens.Layout.RingSmallSize,
                        stroke = DesignTokens.Layout.RingSmallStroke,
                        showText = false,
                    )
                    Spacer(Modifier.width(DesignTokens.Space.Md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (emergency) "基础防守 · 应急" else "基础防守",
                            style = FortressType.TitleS,
                            color = c.ink,
                        )
                        Text(
                            "$done / $required",
                            style = FortressType.Micro,
                            color = c.inkSoft,
                        )
                    }
                    when {
                        locked -> Text("红灯锁定", style = FortressType.Micro, color = c.redInk)
                        settled -> Text("今天已结束", style = FortressType.Micro, color = c.inkSoft)
                        canEnd -> Button(
                            onClick = { showWateringMoment = true },
                            modifier = Modifier.height(40.dp),
                            contentPadding = PaddingValues(horizontal = DesignTokens.Space.Md),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent),
                        ) {
                            Text("浇水时刻", style = FortressType.LabelS)
                        }
                        else -> Text("还差 $remaining 项", style = FortressType.Micro, color = c.inkSoft)
                    }
                }
            }

            if (locked) {
                item {
                    Text(
                        "红灯锁定 · 请先在首页处理红灯",
                        style = FortressType.Micro,
                        color = c.redInk,
                        modifier = Modifier.padding(vertical = DesignTokens.Space.Sm),
                    )
                }
            }

            item {
                DataSectionLabel(
                    text = "基础防守",
                    trailing = {
                        Text(
                            "${baseline.size} 项",
                            style = FortressType.Micro,
                            color = c.inkSoft,
                            modifier = Modifier.padding(end = DesignTokens.Space.Xs),
                        )
                    },
                )
            }

            items(baseline.size) { index ->
                val task = baseline[index]
                TaskCheckRow(
                    task = task,
                    checked = task.id in doneIds,
                    enabled = !locked,
                    zoneState = zoneOf[task.zone]?.state,
                    onCheckedChange = { checked ->
                        onToggle(task.id, checked)
                        feedback = taskFeedback(task, checked)
                    },
                    onClick = { detailId = task.id },
                )
            }

            if (!emergency) {
                item {
                    DataSectionLabel(
                        text = "进阶演练",
                        trailing = {
                            Text(
                                "选做 · 不影响通关",
                                style = FortressType.Micro,
                                color = c.inkSoft,
                                modifier = Modifier.padding(end = DesignTokens.Space.Xs),
                            )
                        },
                    )
                }
                items(advanced.size) { index ->
                    val task = advanced[index]
                    TaskCheckRow(
                        task = task,
                        checked = task.id in doneIds,
                        enabled = !locked,
                        zoneState = zoneOf[task.zone]?.state,
                        onCheckedChange = { onToggle(task.id, it) },
                        onClick = { detailId = task.id },
                    )
                }
            }

            item {
                DataSectionLabel(
                    text = "自建",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (archived.isNotEmpty()) {
                                Box(
                                    Modifier
                                        .sizeIn(
                                            minWidth = DesignTokens.Touch.Min,
                                            minHeight = DesignTokens.Touch.Min,
                                        )
                                        .clickable(role = Role.Button) { archiveOpen = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "归档 ${archived.size}",
                                        style = FortressType.LabelS,
                                        color = c.inkSoft,
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .sizeIn(
                                        minWidth = DesignTokens.Touch.Min,
                                        minHeight = DesignTokens.Touch.Min,
                                    )
                                    .clickable(role = Role.Button) { newTaskOpen = true },
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Text("＋ 新建", style = FortressType.LabelS, color = c.accent)
                            }
                        }
                    },
                )
            }

            if (custom.isEmpty()) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesignTokens.Layout.RowMin)
                            .clickable(role = Role.Button) { newTaskOpen = true },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text("新建一个自己的任务 ›", style = FortressType.BodyM, color = c.inkSoft)
                    }
                }
            } else {
                items(custom.size) { index ->
                    val task = custom[index]
                    val item = itemsById[task.id]
                    val stepHandler: ((Int) -> Unit)? = if (task.isBoolean) {
                        null
                    } else {
                        { value -> onProgress(task.id, value) }
                    }
                    val weekly = if (task.schedule == TaskSchedule.WEEKLY_N) {
                        "本周 ${weeklyDone(save, today, task.id)}/${task.weeklyTarget.coerceIn(1, Balance.WEEKLY_TARGET_MAX)}"
                    } else {
                        null
                    }
                    TaskCheckRow(
                        task = task,
                        checked = task.id in doneIds,
                        enabled = !locked,
                        zoneState = zoneOf[task.zone]?.state,
                        onCheckedChange = { checked -> onToggle(task.id, checked) },
                        onClick = { detailId = task.id },
                        actual = item?.actual ?: 0,
                        onStep = stepHandler,
                        weeklyLabel = weekly,
                    )
                }
            }

            item {
                DataSectionLabel(
                    text = "今日体感",
                    trailing = {
                        Box(
                            Modifier
                                .sizeIn(minWidth = DesignTokens.Touch.Min, minHeight = DesignTokens.Touch.Min)
                                .clickable(role = Role.Button) { bodyOpen = !bodyOpen },
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Text(
                                if (bodyOpen) "收起" else "展开",
                                style = FortressType.LabelS,
                                color = c.accent,
                            )
                        }
                    },
                )
            }

            if (bodyOpen) {
                item {
                    Column(Modifier.padding(top = DesignTokens.Space.Md)) {
                        ScoreBlock("精力", energy) {
                            energy = it
                            onScores(energy, stress)
                        }
                        Spacer(Modifier.height(DesignTokens.Space.Xl))
                        ScoreBlock("压力", stress) {
                            stress = it
                            onScores(energy, stress)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(DesignTokens.Space.Xxxl)) }
        }
    }
    FeedbackBar(
        message = feedback?.text,
        actionLabel = if (feedback?.canUndo == true) "取消记录" else null,
        onAction = {
            feedback?.let { onToggle(it.taskId, false) }
            feedback = null
        },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = DesignTokens.Space.Md),
    )
    }

    detailTask?.let { task ->
        val checked = task.id in doneIds
        val delta = task.erosionMilli / 1000
        ModalBottomSheet(
            onDismissRequest = { detailId = null },
            containerColor = c.surface,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Space.Xl)
                    .padding(bottom = DesignTokens.Space.Xl),
            ) {
                Text(task.title, style = FortressType.TitleL, color = c.ink)

                Spacer(Modifier.height(DesignTokens.Space.Xl))
                DetailRow("分区", task.zone.cn)
                DetailRow("侵蚀", if (delta < 0) "−${-delta}" else "+$delta")
                DetailRow("基石", "◆ ${task.stones}")
                DetailRow(
                    "类型",
                    when (task.tier) {
                        TaskTier.BASELINE -> "基础防守"
                        TaskTier.ADVANCED -> "进阶演练"
                        TaskTier.CUSTOM -> "自建任务"
                    },
                )
                if (!task.isBoolean) {
                    DetailRow("目标", "${task.target} ${task.unitLabel}")
                }
                if (task.schedule == TaskSchedule.WEEKLY_N) {
                    DetailRow("频次", "每周 ${task.weeklyTarget} 次")
                }
                if (task.schedule == TaskSchedule.WEEKDAYS) {
                    DetailRow("频次", task.weekdays.sorted().joinToString("、") { weekdayLabel(it) })
                }

                val anchor = task.manualAnchor
                if (anchor != null) {
                    Spacer(Modifier.height(DesignTokens.Space.Md))
                    TextButton(
                        onClick = {
                            detailId = null
                            onOpenKnowledge(anchor)
                        },
                        modifier = Modifier.heightIn(min = DesignTokens.Touch.Comfortable),
                    ) {
                        Text("查看手册条目 ›", style = FortressType.LabelS, color = c.accent)
                    }
                }

                Spacer(Modifier.height(DesignTokens.Space.Sm))
                Button(
                    onClick = {
                        val next = !checked
                        onToggle(task.id, next)
                        feedback = taskFeedback(task, next)
                        detailId = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    enabled = !locked,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        disabledContainerColor = c.line,
                    ),
                ) {
                    Text(if (checked) "取消记录" else "标记完成")
                }
                if (task.tier == TaskTier.CUSTOM) {
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    TextButton(
                        onClick = {
                            onArchiveTask(task.id, true)
                            detailId = null
                        },
                        modifier = Modifier.heightIn(min = DesignTokens.Touch.Comfortable),
                    ) {
                        Text("归档任务（保留历史记录）", style = FortressType.LabelS, color = c.inkSoft)
                    }
                }
            }
        }
    }

    if (newTaskOpen) {
        NewTaskSheet(
            bundle = bundle,
            onClose = { newTaskOpen = false },
            onCreate = { name, zoneId, kind, target, schedule ->
                onCreateCustom(name, zoneId, kind, target, schedule)
                newTaskOpen = false
            },
        )
    }

    // 浇水时刻：雨落 → 六棵树生长 → 今日小结 → 「完成结算」才走原写入路径
    if (showWateringMoment) {
        val groveTrees = remember(save.zones, save.dailyRecords, bundle) { GroveEngine.derive(save, bundle) }
        WateringMoment(
            trees = groveTrees,
            doneCount = done,
            requiredCount = required,
            stonesEarned = record?.stonesEarned ?: 0,
            onSettle = {
                showWateringMoment = false
                onSubmit()
            },
            onDismiss = { showWateringMoment = false },
        )
    }

    if (archiveOpen) {
        ModalBottomSheet(onDismissRequest = { archiveOpen = false }, containerColor = c.surface) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Space.Xl)
                    .padding(bottom = DesignTokens.Space.Xl),
            ) {
                Text("已归档", style = FortressType.TitleL, color = c.ink)
                Spacer(Modifier.height(DesignTokens.Space.Xs))
                Text(
                    "归档只影响今日列表，历史记录全部保留。",
                    style = FortressType.Micro,
                    color = c.inkSoft,
                )
                Spacer(Modifier.height(DesignTokens.Space.Md))
                archived.forEach { task ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesignTokens.Touch.Comfortable),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(task.title, style = FortressType.BodyL, color = c.ink)
                            Text(task.zone.cn, style = FortressType.Micro, color = c.inkSoft)
                        }
                        TextButton(onClick = {
                            onArchiveTask(task.id, false)
                            archiveOpen = false
                        }) {
                            Text("恢复", style = FortressType.LabelS, color = c.accent)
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
        }
    }
}

private fun weeklyDone(save: GameSave, today: LocalDate, taskId: String): Int {
    val start = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val end = start.plusDays(6)
    return save.dailyRecords
        .filter { it.logicalDate >= start.toString() && it.logicalDate <= end.toString() }
        .sumOf { rec -> rec.items.count { it.taskId == taskId && it.done } }
}

private fun weekdayLabel(iso: Int): String =
    listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日").getOrElse(iso - 1) { "?" }

@Composable
private fun DetailRow(label: String, value: String) {
    val c = LocalFortressColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.Touch.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = FortressType.BodyM, color = c.inkSoft, modifier = Modifier.weight(1f))
        Text(value, style = FortressType.BodyM, color = c.ink)
    }
    Box(Modifier.fillMaxWidth().height(DesignTokens.Layout.Hairline).background(c.line))
}

@Composable
private fun ScoreBlock(label: String, value: Int, onChange: (Int) -> Unit) {
    val c = LocalFortressColors.current
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = FortressType.BodyM, color = c.ink)
            Spacer(Modifier.weight(1f))
            Text("$value / 5", style = FortressType.MetricS, color = c.ink)
        }
        Spacer(Modifier.height(DesignTokens.Space.Sm))
        ScoreScale(value = value, onValueChange = onChange)
    }
}

/**
 * 新建自建任务。
 *
 * 刻意只开放「名字 / 分区 / 计量 / 频次」四项：效果值固定为 −1 侵蚀、+1 基石，
 * 每天前 3 项生效。自建任务是个人安排，不是手册声明，因此不要求锚点。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewTaskSheet(
    onDismiss: () -> Unit,
    onCreate: (String, ZoneId, TaskKind, Int, String, TaskSchedule, Int, Set<Int>) -> Unit,
) {
    val c = LocalFortressColors.current
    var title by rememberSaveable { mutableStateOf("") }
    var zone by rememberSaveable { mutableStateOf(ZoneId.SLEEP) }
    var kind by rememberSaveable { mutableStateOf(TaskKind.BOOLEAN) }
    var target by rememberSaveable { mutableIntStateOf(1) }
    var schedule by rememberSaveable { mutableStateOf(TaskSchedule.DAILY) }
    var weekly by rememberSaveable { mutableIntStateOf(3) }
    var weekdays by remember { mutableStateOf(setOf<Int>()) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.Space.Xl)
                .padding(bottom = DesignTokens.Space.Xl),
        ) {
            Text("新建任务", style = FortressType.TitleL, color = c.ink)
            Spacer(Modifier.height(DesignTokens.Space.Md))
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 24) title = it },
                placeholder = { Text("比如：睡前拉伸", style = FortressType.BodyM) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SheetLabel("分区")
            ZoneId.entries.chunked(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = DesignTokens.Space.Xs),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Xs),
                ) {
                    row.forEach { id ->
                        ChoiceChip(
                            label = id.cn,
                            selected = zone == id,
                            modifier = Modifier.weight(1f),
                        ) { zone = id }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            SheetLabel("计量")
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Xs)) {
                ChoiceChip("勾选", kind == TaskKind.BOOLEAN, Modifier.weight(1f)) {
                    kind = TaskKind.BOOLEAN
                    target = 1
                }
                ChoiceChip("次数", kind == TaskKind.COUNT, Modifier.weight(1f)) {
                    kind = TaskKind.COUNT
                    target = 3
                }
                ChoiceChip("时长", kind == TaskKind.DURATION, Modifier.weight(1f)) {
                    kind = TaskKind.DURATION
                    target = 20
                }
            }
            if (kind != TaskKind.BOOLEAN) {
                Spacer(Modifier.height(DesignTokens.Space.Sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "每天目标",
                        style = FortressType.BodyM,
                        color = c.ink,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { target = (target - stepOf(kind)).coerceAtLeast(1) }) {
                        Text("−", style = FortressType.MetricS, color = c.ink)
                    }
                    Text(
                        "$target ${unitOf(kind)}",
                        style = FortressType.MetricS,
                        color = c.ink,
                    )
                    TextButton(onClick = { target = (target + stepOf(kind)).coerceAtMost(99) }) {
                        Text("＋", style = FortressType.MetricS, color = c.ink)
                    }
                }
            }

            SheetLabel("频次")
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Xs)) {
                ChoiceChip("每天", schedule == TaskSchedule.DAILY, Modifier.weight(1f)) {
                    schedule = TaskSchedule.DAILY
                }
                ChoiceChip("每周 N 次", schedule == TaskSchedule.WEEKLY_N, Modifier.weight(1f)) {
                    schedule = TaskSchedule.WEEKLY_N
                }
                ChoiceChip("指定星期", schedule == TaskSchedule.WEEKDAYS, Modifier.weight(1f)) {
                    schedule = TaskSchedule.WEEKDAYS
                }
            }
            if (schedule == TaskSchedule.WEEKLY_N) {
                Spacer(Modifier.height(DesignTokens.Space.Sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("每周目标", style = FortressType.BodyM, color = c.ink, modifier = Modifier.weight(1f))
                    TextButton(onClick = { weekly = (weekly - 1).coerceAtLeast(1) }) {
                        Text("−", style = FortressType.MetricS, color = c.ink)
                    }
                    Text("$weekly 次", style = FortressType.MetricS, color = c.ink)
                    TextButton(onClick = { weekly = (weekly + 1).coerceAtMost(Balance.WEEKLY_TARGET_MAX) }) {
                        Text("＋", style = FortressType.MetricS, color = c.ink)
                    }
                }
            }
            if (schedule == TaskSchedule.WEEKDAYS) {
                Spacer(Modifier.height(DesignTokens.Space.Sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    (1..7).forEach { iso ->
                        ChoiceChip(
                            label = weekdayLabel(iso).removePrefix("周"),
                            selected = iso in weekdays,
                            modifier = Modifier.weight(1f),
                        ) {
                            weekdays = if (iso in weekdays) weekdays - iso else weekdays + iso
                        }
                    }
                }
            }

            Spacer(Modifier.height(DesignTokens.Space.Lg))
            Spacer(Modifier.height(DesignTokens.Space.Md))
            Button(
                onClick = {
                    val days = if (schedule == TaskSchedule.WEEKDAYS && weekdays.isEmpty()) setOf(1) else weekdays
                    onCreate(title, zone, kind, target, unitOf(kind), schedule, weekly, days)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    disabledContainerColor = c.line,
                ),
            ) {
                Text("创建")
            }
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    val c = LocalFortressColors.current
    Text(
        text,
        style = FortressType.LabelS,
        color = c.inkSoft,
        modifier = Modifier.padding(top = DesignTokens.Space.Lg, bottom = DesignTokens.Space.Sm),
    )
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    Box(
        modifier = modifier
            .heightIn(min = DesignTokens.Touch.Min)
            .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
            .background(if (selected) c.accentSoft else c.sunken)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = FortressType.LabelS,
            color = if (selected) c.accent else c.inkSoft,
            maxLines = 1,
        )
    }
}

private fun stepOf(kind: TaskKind): Int = if (kind == TaskKind.DURATION) 5 else 1

private fun unitOf(kind: TaskKind): String = if (kind == TaskKind.DURATION) "分钟" else "次"

@Composable
fun ZoneDetailScreen(
    save: GameSave,
    bundle: ContentBundle,
    zoneId: com.fortresslife.foundlife.data.model.ZoneId,
    now: Long,
    onBack: () -> Unit,
    onOpenKnowledge: (String) -> Unit,
    onAcknowledge: () -> Unit,
    onConfirmMedical: () -> Unit,
    onFollowUp: () -> Unit,
    onTryClear: () -> Unit,
) {
    val zone = save.zone(zoneId)
    val knowledge = bundle.knowledge.filter { it.anchor.startsWith(zoneAnchorPrefix(zoneId)) }.take(3)
    val red = zone.state == com.fortresslife.foundlife.data.model.ZoneState.RED
    // 大树与阶段刻度：与首页同一推导（GroveEngine 只读纯函数），不改状态推导
    val tree = remember(save.zones, save.dailyRecords, bundle) {
        GroveEngine.derive(save, bundle).firstOrNull { it.zone == zoneId }
    }

    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(title = zoneId.cn, subtitle = "分区详情", onBack = onBack)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 150.dp), contentAlignment = Alignment.Center) {
                        TreeArt(
                            stage = tree?.stage ?: GroveStage.SEEDLING,
                            health = tree?.health ?: (100 - zone.erosion),
                            modifier = Modifier.size(150.dp),
                            animate = false,
                            zone = zoneId,
                        )
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        StageTicks(stage = tree?.stage ?: GroveStage.SEEDLING)
                    }
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("当前状态", style = FortressType.TitleS, color = LocalFortressColors.current.ink, modifier = Modifier.weight(1f))
                        StatePill(zone.state)
                    }
                    Spacer(Modifier.height(10.dp))
                    com.fortresslife.foundlife.ui.components.ErosionBar(zone.erosion, zone.state)
                }
            }

            // 任务列表：今日记录中该分区的任务（只读展示，不写数据）
            item {
                val today = LocalGameToday.current
                val zoneTasks = save.dailyRecords.firstOrNull { it.logicalDate == today.toString() }
                    ?.items?.filter { it.zone == zoneId }.orEmpty()
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("任务列表", style = FortressType.TitleS, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    if (zoneTasks.isEmpty()) {
                        Text(
                            "今天没有这个分区的任务。",
                            style = FortressType.Micro,
                            color = LocalFortressColors.current.inkSoft,
                        )
                    } else {
                        zoneTasks.forEach { zoneTask ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = DesignTokens.Touch.Min),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    bundle.task(zoneTask.taskId)?.title ?: zoneTask.taskId,
                                    style = FortressType.BodyM,
                                    color = LocalFortressColors.current.ink,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    if (zoneTask.done) "已完成" else "待完成",
                                    style = FortressType.Micro,
                                    color = if (zoneTask.done) LocalFortressColors.current.greenInk else LocalFortressColors.current.inkSoft,
                                )
                            }
                        }
                    }
                }
            }

            if (red) {
                item {
                    FortressCard(Modifier.fillMaxWidth()) {
                        Text("红灯处理流程", style = FortressType.TitleS, color = LocalFortressColors.current.red)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "① 阅读就医指引并确认（解锁操作）\n② 现实中去就医，回到这里点「我已就医」\n③ 满 72 小时后，按医嘱执行 7 天，红灯才会解除",
                            style = FortressType.BodyM,
                            color = LocalFortressColors.current.ink,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "已确认阅读：${if (zone.redAckAt != null) "是" else "否"}",
                                style = FortressType.Micro,
                                color = LocalFortressColors.current.inkSoft,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "已就医：${if (zone.medicalConfirmedAt != null) "是" else "否"}",
                                style = FortressType.Micro,
                                color = LocalFortressColors.current.inkSoft,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        if (zone.redAckAt == null) {
                            Button(onClick = onAcknowledge, Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = LocalFortressColors.current.red)) {
                                Text("我已阅读并确认")
                            }
                        } else if (zone.medicalConfirmedAt == null) {
                            Button(onClick = onConfirmMedical, Modifier.fillMaxWidth()) {
                                Text("我已就医（记录回执）")
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onFollowUp, Modifier.weight(1f)) {
                                    Text("记录医嘱执行（${zone.followUpDays}/7）")
                                }
                                Button(
                                    onClick = onTryClear,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = LocalFortressColors.current.green),
                                ) { Text("申请解除") }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "解除条件：距触发满 72 小时 + 已就医。解除后侵蚀降到 79，不会清零。",
                                style = FortressType.Micro,
                                color = LocalFortressColors.current.inkSoft,
                            )
                        }
                    }
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("数据", style = FortressType.TitleS, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    com.fortresslife.foundlife.ui.components.KeyValueRow("侵蚀度", "${zone.erosion} / 100")
                    com.fortresslife.foundlife.ui.components.KeyValueRow("状态", zone.state.name.let { when (it) { "GREEN" -> "绿灯"; "YELLOW" -> "黄灯"; "RED" -> "红灯"; else -> it } })
                    com.fortresslife.foundlife.ui.components.KeyValueRow("红灯触发", zone.redTriggeredAt?.let { fmt(it) } ?: "无")
                    com.fortresslife.foundlife.ui.components.KeyValueRow("医嘱执行轮次", "${zone.followUpRounds} / 3")
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("对应知识库", style = FortressType.TitleS, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    if (knowledge.isEmpty()) {
                        Text("暂无对应条目。", style = FortressType.Micro, color = LocalFortressColors.current.inkSoft)
                    } else {
                        knowledge.forEach { entry ->
                            // v2.0 P2：v1.0 的 onOpenKnowledge 形参声明了却零调用，
                            // 条目只是纯 Text，点不进手册。现在接回 NavHost 的跳转。
                            Text(
                                "· ${entry.title}",
                                style = FortressType.BodyM,
                                color = LocalFortressColors.current.accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .sizeIn(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "打开《${entry.title}》",
                                        onClick = { onOpenKnowledge(entry.anchor) },
                                    )
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun fmt(millis: Long): String = runCatching {
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
}.getOrDefault("-")

private fun zoneAnchorPrefix(zoneId: com.fortresslife.foundlife.data.model.ZoneId): String = when (zoneId) {
    com.fortresslife.foundlife.data.model.ZoneId.SLEEP -> "sleep."
    com.fortresslife.foundlife.data.model.ZoneId.STRENGTH -> "strength."
    com.fortresslife.foundlife.data.model.ZoneId.NUTRITION -> "nutrition."
    com.fortresslife.foundlife.data.model.ZoneId.SURFACE -> "surface."
    com.fortresslife.foundlife.data.model.ZoneId.MIND -> "mind."
    com.fortresslife.foundlife.data.model.ZoneId.POSTURE -> "posture."
}