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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortresslife.foundlife.core.time.LocalGameToday
import com.fortresslife.foundlife.data.content.TaskDef
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.EmergencyPeriod
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.LevelStatus
import com.fortresslife.foundlife.data.model.TrainingSession
import com.fortresslife.foundlife.ui.components.FortressCard
import com.fortresslife.foundlife.ui.components.TopBar
import com.fortresslife.foundlife.ui.components.data.CheckCircle
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun CalendarScreen(
    save: GameSave,
    bundle: ContentBundle,
    onBack: () -> Unit,
    onAddPeriod: (LocalDate, LocalDate, String) -> Unit,
    onRemovePeriod: (String) -> Unit,
    onOpenReview: () -> Unit,
    onToggleTask: (LocalDate, String, Boolean) -> Unit = { _, _, _ -> },
) {
    // v2.0 P2：日期统一取可信游戏逻辑日；瞬时状态用可保存的基本类型，
    // 进程重建后月份 / 选中日 / 弹窗不归零。
    val today = LocalGameToday.current
    var monthEpoch by rememberSaveable { mutableIntStateOf(today.year * 12 + today.monthValue - 1) }
    val month = YearMonth.of(monthEpoch / 12, monthEpoch % 12 + 1)
    var selectedEpoch by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedEpoch)
    var showPeriodDialog by rememberSaveable { mutableStateOf(false) }

    val records = save.dailyRecords.associateBy { it.logicalDate }
    val events = save.events.groupBy { it.logicalDate }
    val levelDays = buildSet {
        save.levels.levels.filter { it.status != LevelStatus.LOCKED }.forEach { level ->
            runCatching {
                var d = LocalDate.parse(level.startDate)
                val end = LocalDate.parse(level.endDate)
                while (!d.isAfter(end)) {
                    add(d.toString()); d = d.plusDays(1)
                }
            }
        }
    }
    val emergencyDays = buildSet {
        save.emergency.periods.forEach { p ->
            runCatching {
                var d = LocalDate.parse(p.startDate)
                val end = LocalDate.parse(p.endDate)
                while (!d.isAfter(end)) { add(d.toString()); d = d.plusDays(1) }
            }
        }
    }
    val lastReport = save.reports.maxByOrNull { it.generatedAt }
    val reviewDue = lastReport == null || (save.clock.maxWallSeen - lastReport.generatedAt) > 30L * 24 * 3600 * 1000

    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(
            title = "日历日志",
            subtitle = "训练轮换、关卡周期、事件与打卡都在这里",
            onBack = onBack,
            actions = {
                TextButton(onClick = { showPeriodDialog = true }) { Text("标记忙碌期") }
            },
        )

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { monthEpoch -= 1 }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上个月", tint = LocalFortressColors.current.ink)
                        }
                        Text(
                            "${month.year} 年 ${month.monthValue} 月",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            color = LocalFortressColors.current.ink,
                        )
                        IconButton(onClick = { monthEpoch += 1 }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下个月", tint = LocalFortressColors.current.ink)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth()) {
                        listOf("一", "二", "三", "四", "五", "六", "日").forEach {
                            Text(
                                it,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalFortressColors.current.inkSoft,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                    Spacer(Modifier.height(DesignTokens.Space.Xs))
                    MonthGrid(
                        month = month,
                        records = records,
                        events = events.keys,
                        levelDays = levelDays,
                        emergencyDays = emergencyDays,
                        trainingA = save.settings.trainingDaysA.toSet(),
                        trainingB = save.settings.trainingDaysB.toSet(),
                        today = today,
                        selected = selected,
                        onSelect = { selectedEpoch = it.toEpochDay() },
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Legend("●", "打卡", LocalFortressColors.current.green)
                        Legend("◆", "训练日", LocalFortressColors.current.accent)
                        Legend("▲", "事件", LocalFortressColors.current.yellow)
                        Legend("▨", "忙碌期", LocalFortressColors.current.red)
                    }
                }
            }

            if (reviewDue) {
                item {
                    FortressCard(Modifier.fillMaxWidth(), onClick = onOpenReview) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("月度堡垒检修到期", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                                Text(
                                    if (lastReport == null) "还没有做过一次检修。大约 5 分钟。"
                                    else "距上次检修已超过 30 天。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalFortressColors.current.inkSoft,
                                )
                            }
                            Text("去检修 ›", color = LocalFortressColors.current.accent, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            item {
                DayDetail(
                    save = save,
                    bundle = bundle,
                    date = selected,
                    record = records[selected.toString()],
                    events = events[selected.toString()] ?: emptyList(),
                    today = today,
                    onToggleTask = onToggleTask,
                )
            }

            if (save.emergency.periods.isNotEmpty()) {
                item {
                    Column {
                        Text("已标记的忙碌期", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                        Spacer(Modifier.height(6.dp))
                        save.emergency.periods.forEach { p ->
                            FortressCard(Modifier.fillMaxWidth().padding(vertical = DesignTokens.Space.Xs)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(p.label, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.ink)
                                        Text(
                                            "${p.startDate} → ${p.endDate} · 已自动启用应急模式",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocalFortressColors.current.inkSoft,
                                        )
                                    }
                                    TextButton(onClick = { onRemovePeriod(p.id) }) { Text("删除") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPeriodDialog) {
        var days by rememberSaveable { mutableIntStateOf(7) }
        AlertDialog(
            onDismissRequest = { showPeriodDialog = false },
            title = { Text("标记忙碌期") },
            text = {
                Column {
                    Text(
                        "标记后，这段时间自动启用应急堡垒模式：只保留最低执行版任务，关卡达成率按应急标准计算。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(DesignTokens.Space.Md))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 14, 30).forEach { d ->
                            OutlinedButton(
                                onClick = { days = d },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (days == d) LocalFortressColors.current.greenSoft else Color.Transparent,
                                ),
                            ) { Text("$d 天") }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val start = today
                    onAddPeriod(start, start.plusDays((days - 1).toLong()), "忙碌期")
                    showPeriodDialog = false
                }) { Text("标记") }
            },
            dismissButton = { TextButton(onClick = { showPeriodDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    records: Map<String, DailyTaskRecord>,
    events: Set<String>,
    levelDays: Set<String>,
    emergencyDays: Set<String>,
    trainingA: Set<Int>,
    trainingB: Set<Int>,
    today: LocalDate,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val first = month.atDay(1)
    val leading = first.dayOfWeek.value - 1
    val total = month.lengthOfMonth()
    val cells = leading + total
    val rows = (cells + 6) / 7

    Column {
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val index = row * 7 + col
                    val dayNum = index - leading + 1
                    val valid = dayNum in 1..total
                    val date = if (valid) month.atDay(dayNum) else null
                    val key = date?.toString() ?: ""
                    val isSelected = date == selected
                    val hasRecord = records[key]?.items?.isNotEmpty() == true
                    val backfilled = records[key]?.backfilledCount ?: 0
                    val hasEvent = key in events
                    val isLevel = key in levelDays
                    val isEmergency = key in emergencyDays
                    val training = date?.let {
                        when (it.dayOfWeek.value) {
                            in trainingA -> "A"
                            in trainingB -> "B"
                            else -> null
                        }
                    }

                    Box(
                        Modifier
                            .weight(1f)
                            .sizeIn(minHeight = 44.dp)
                            .aspectRatio(0.92f)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                            .background(
                                when {
                                    isSelected -> LocalFortressColors.current.greenSoft
                                    isEmergency -> LocalFortressColors.current.redSoft.copy(alpha = 0.5f)
                                    else -> Color.Transparent
                                }
                            )
                            .then(
                                if (isLevel) Modifier.border(1.dp, LocalFortressColors.current.line, RoundedCornerShape(DesignTokens.Radius.Sm))
                                else Modifier
                            )
                            .clickable(
                                enabled = valid,
                                role = Role.Button,
                                onClickLabel = "查看当天记录",
                            ) { date?.let(onSelect) }
                            // v2.0 P2：日历格原本只有颜色与符号，TalkBack 读不出任何信息
                            .semantics(mergeDescendants = true) {
                                contentDescription = if (valid && date != null) {
                                    buildString {
                                        append("${date.monthValue} 月 ${date.dayOfMonth} 日")
                                        if (isSelected) append("，已选中")
                                        if (hasRecord) append("，有打卡")
                                        if (backfilled > 0) append("，含 $backfilled 项补记")
                                        if (hasEvent) append("，有事件")
                                        if (isLevel) append("，关卡周期内")
                                        if (isEmergency) append("，忙碌期")
                                        if (training != null) append("，训练 $training 组")
                                    }
                                } else {
                                    "空白日期"
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (valid) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "$dayNum",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (date == today) LocalFortressColors.current.red else LocalFortressColors.current.ink,
                                    fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal,
                                )
                                Row {
                                    if (hasRecord) Text("●", color = LocalFortressColors.current.greenInk, style = MaterialTheme.typography.bodySmall)
                                    // 补记用空心圈区分：记录是真的，但不是当天记的
                                    if (backfilled > 0) Text("◌", color = LocalFortressColors.current.inkSoft, style = MaterialTheme.typography.bodySmall)
                                    if (hasEvent) Text("▲", color = LocalFortressColors.current.yellowInk, style = MaterialTheme.typography.bodySmall)
                                }
                                if (training != null) {
                                    Text(
                                        training,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalFortressColors.current.accent,
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(symbol: String, label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(symbol, color = color, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.width(3.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
    }
}

/**
 * 选中日期的详情 + 历史补记。
 *
 * 补记规则（产品红线）：只改「记录」，不重跑当日结算、事件抽取与关卡推进。
 * 因此这里对历史日期一律先弹二次确认，确认文案必须把这件事说清楚。
 */
@Composable
private fun DayDetail(
    save: GameSave,
    bundle: ContentBundle,
    date: LocalDate,
    record: DailyTaskRecord?,
    events: List<com.fortresslife.foundlife.data.model.EventRecord>,
    today: LocalDate,
    onToggleTask: (LocalDate, String, Boolean) -> Unit,
) {
    val doneIds = record?.items?.filter { it.done }?.map { it.taskId }?.toSet().orEmpty()
    val itemById = record?.items?.associateBy { it.taskId }.orEmpty()
    val isToday = date == today
    val editable = date <= today &&
        java.time.temporal.ChronoUnit.DAYS.between(date, today) <= Balance.BACKFILL_MAX_DAYS.toLong()

    val tasks = remember(save.customTasks, date, bundle) {
        val builtIn = bundle.tasks.filter { !it.archived && it.scheduledOn(date) }
        val custom = save.customTasks.filter { !it.archived && it.scheduledOn(date) }
        builtIn + custom
    }

    var pending by remember(date) { mutableStateOf<Pair<String, Boolean>?>(null) }

    FortressCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                date.format(DateTimeFormatter.ofPattern("M 月 d 日")) + " 的记录",
                style = MaterialTheme.typography.titleMedium,
                color = LocalFortressColors.current.ink,
                modifier = Modifier.weight(1f),
            )
            if (!isToday) {
                Text(
                    if (date > today) "未来" else "可补记",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
            }
        }
        Spacer(Modifier.height(DesignTokens.Space.Sm))

        if (record != null) {
            Row {
                Text("基础防守 ${record.baselineDone}/${record.baselineRequired}", style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.ink)
                Spacer(Modifier.weight(1f))
                Text("◆ ${record.stonesEarned}", style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.stoneInk)
            }
            if (record.advancedDone > 0 || record.customDone > 0) {
                Text(
                    "进阶 ${record.advancedDone} 项 · 自建 ${record.customDone} 项" +
                        if (record.backfilledCount > 0) " · 补记 ${record.backfilledCount} 项" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
            }
            if (record.energyScore != null) {
                Text("精力 ${record.energyScore}/5 · 压力 ${record.stressScore ?: "-"}/5", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
            }
            Spacer(Modifier.height(6.dp))
        } else {
            Text(
                if (isToday) "今天还没有记录。" else "这天没有记录。",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalFortressColors.current.inkSoft,
            )
            Spacer(Modifier.height(DesignTokens.Space.Sm))
        }

        if (date > today) {
            Text(
                "未来的日子不能提前记。",
                style = MaterialTheme.typography.bodySmall,
                color = LocalFortressColors.current.inkSoft,
            )
        } else {
            if (!editable) {
                Text(
                    "只支持补记最近 ${Balance.BACKFILL_MAX_DAYS} 天。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
            }
            tasks.take(14).forEach { task: TaskDef ->
                val checked = task.id in doneIds
                val item = itemById[task.id]
                Row(
                    Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (editable) {
                        CheckCircle(
                            checked = checked,
                            enabled = true,
                            onCheckedChange = { next ->
                                if (isToday) {
                                    onToggleTask(date, task.id, next)
                                } else {
                                    pending = task.id to next
                                }
                            },
                        )
                    } else {
                        Text(
                            if (checked) "✓" else "·",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (checked) LocalFortressColors.current.greenInk else LocalFortressColors.current.inkSoft,
                            modifier = Modifier.width(32.dp),
                        )
                    }
                    Text(
                        task.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (checked) LocalFortressColors.current.inkSoft else LocalFortressColors.current.ink,
                        modifier = Modifier.weight(1f),
                    )
                    if (item?.backfilled == true) {
                        Text(
                            "补记",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalFortressColors.current.inkSoft,
                        )
                    }
                }
            }
        }

        if (events.isNotEmpty()) {
            Spacer(Modifier.height(DesignTokens.Space.Sm))
            Text("事件", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
            events.forEach {
                val def = bundle.event(it.templateId)
                val pick = def?.options?.firstOrNull { o -> o.id == it.chosenOptionId }?.label ?: it.chosenOptionId
                Text("· ${def?.title ?: it.templateId} → $pick", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
            }
        }
    }

    pending?.let { (taskId, next) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("补记这条记录？") },
            text = {
                Text(
                    "只补「${date.monthValue} 月 ${date.dayOfMonth} 日」的记录，" +
                        "不会重跑当天的结算、事件或关卡。侵蚀按当前规则计算，取消补记也不会退回。",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onToggleTask(date, taskId, next)
                        pending = null
                    },
                ) { Text("确认补记") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("取消") }
            },
        )
    }
}
