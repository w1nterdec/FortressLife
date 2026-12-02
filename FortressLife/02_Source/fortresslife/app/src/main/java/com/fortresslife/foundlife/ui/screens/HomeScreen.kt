package com.fortresslife.foundlife.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.core.time.LocalGameToday
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.LevelStatus
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.ui.art.ZoneArt
import com.fortresslife.foundlife.ui.components.data.CompletionRing
import com.fortresslife.foundlife.ui.components.data.DataSectionLabel
import com.fortresslife.foundlife.ui.components.data.DataTopBar
import com.fortresslife.foundlife.ui.components.data.FeedbackBar
import com.fortresslife.foundlife.ui.components.data.Heatmap
import com.fortresslife.foundlife.ui.components.data.LevelTrack
import com.fortresslife.foundlife.ui.components.data.TaskCheckRow
import com.fortresslife.foundlife.ui.components.data.TaskFeedback
import com.fortresslife.foundlife.ui.components.data.ZonePulseStrip
import com.fortresslife.foundlife.ui.components.data.taskFeedback
import com.fortresslife.foundlife.domain.grove.GroveEngine
import com.fortresslife.foundlife.domain.grove.GroveStage
import com.fortresslife.foundlife.ui.components.forest.ForestScene
import com.fortresslife.foundlife.ui.components.forest.ForestTopBar
import com.fortresslife.foundlife.ui.components.forest.ForestTreeSheet
import com.fortresslife.foundlife.ui.components.forest.MoreRecordsSection
import com.fortresslife.foundlife.ui.components.forest.QuickActions
import com.fortresslife.foundlife.ui.components.forest.TaskItemView
import com.fortresslife.foundlife.ui.components.forest.ZoneCard
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1100)
        onFinished()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(LocalFortressColors.current.canvas, LocalFortressColors.current.sunken)
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(120.dp)) {
                ZoneArt(ZoneId.SLEEP, ZoneState.GREEN, Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(18.dp))
            Text("筑基人生", style = MaterialTheme.typography.displaySmall, color = LocalFortressColors.current.ink)
            Spacer(Modifier.height(DesignTokens.Space.Xs))
            Text("FortressLife", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
            Spacer(Modifier.height(20.dp))
            Text("一座属于你的身体堡垒", style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.inkSoft)
            Spacer(Modifier.height(40.dp))
            Text("无网络 · 无账号 · 数据只在本机", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft.copy(alpha = 0.7f))
        }
    }
}

private data class OnboardingPage(val title: String, val body: String, val zone: ZoneId)

private val onboardingPages = listOf(
    OnboardingPage(
        "你的身体是一座堡垒",
        "它由六个功能分区组成：睡眠中枢、肌力库房、营养食堂、体表防线、精神中枢、体态骨架。\n\n" +
            "每个分区有自己的侵蚀度，0 到 100。侵蚀来自现实里的长期习惯，不来自游戏里的怪物。",
        ZoneId.SLEEP,
    ),
    OnboardingPage(
        "游戏不替你变好",
        "这个 App 不会生成虚拟属性，也不会给你加 buff。\n\n" +
            "所有堡垒状态都来自你手动录入的现实行为：几点睡、有没有训练、吃没吃到蛋白质。\n\n" +
            "你记录得越诚实，它越有用；你不记录，它也不会扣你分。",
        ZoneId.STRENGTH,
    ),
    OnboardingPage(
        "红灯不是游戏失败",
        "当某个分区的侵蚀到 80，它会亮红灯，并锁定全部打卡。\n\n" +
            "打卡、基石、皮肤都不能消除红灯。你只能去现实中处理——就医、休息、减少负荷。\n\n" +
            "确认阅读就医指引后，App 会解锁，但红灯会一直亮着，直到你真的处理完。",
        ZoneId.MIND,
    ),
    OnboardingPage(
        "随时可以降低标准",
        "考试周、项目上线、生病的时候，打开「应急堡垒模式」。\n\n" +
            "它会隐藏全部进阶任务，只保留最低执行版。关卡达成率也会按应急标准计算。\n\n" +
            "通关只需要两周内基础任务达到 80%，不要求全勤，不要求完美。",
        ZoneId.POSTURE,
    ),
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    // v2.0 P2：引导页码与两个风险勾选在进程重建后保留，避免用户重填
    var page by rememberSaveable { mutableIntStateOf(0) }
    var risk1 by rememberSaveable { mutableStateOf(false) }
    var risk2 by rememberSaveable { mutableStateOf(false) }
    val last = page == onboardingPages.size - 1

    Column(
        Modifier
            .fillMaxSize()
            .background(LocalFortressColors.current.canvas)
            .padding(horizontal = 22.dp, vertical = 18.dp)
    ) {
        LinearProgressIndicator(
            progress = { (page + 1f) / onboardingPages.size },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(DesignTokens.Radius.PillPercent)),
            color = LocalFortressColors.current.accent,
            trackColor = LocalFortressColors.current.sunken,
        )
        Spacer(Modifier.height(28.dp))

        // v2.0 P2：固定高度改 min，200% 字体下不再把正文挤出屏幕
        Box(Modifier.fillMaxWidth().heightIn(min = 150.dp), contentAlignment = Alignment.Center) {
            ZoneArt(onboardingPages[page].zone, ZoneState.GREEN, Modifier.size(150.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(onboardingPages[page].title, style = MaterialTheme.typography.headlineMedium, color = LocalFortressColors.current.ink)
        Spacer(Modifier.height(DesignTokens.Space.Md))
        Text(onboardingPages[page].body, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.inkSoft)

        Spacer(Modifier.weight(1f))

        if (last) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(checked = risk1, onCheckedChange = { risk1 = it })
                Text(
                    "我已理解：卸载或清除数据会丢失全部进度，我会自己导出备份。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.ink,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(checked = risk2, onCheckedChange = { risk2 = it })
                Text(
                    "我已理解：本 App 不提供医疗诊断，红灯时我会优先处理现实问题。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.ink,
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (page > 0) {
                OutlinedButton(onClick = { page -= 1 }, modifier = Modifier.weight(1f)) { Text("上一步") }
            }
            Button(
                onClick = { if (last) onDone() else page += 1 },
                modifier = Modifier.weight(1f).height(48.dp),
                enabled = !last || (risk1 && risk2),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LocalFortressColors.current.accent,
                    disabledContainerColor = LocalFortressColors.current.line,
                ),
            ) {
                Text(if (last) "进入堡垒" else "下一步", fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(DesignTokens.Space.Sm))
        Text(
            "本 App 不联网、不收集数据。飞行模式下功能完全一致。",
            style = MaterialTheme.typography.bodySmall,
            color = LocalFortressColors.current.inkSoft,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 今日仪表盘。
 *
 * 打卡即时落库，首页完成圈与任务行直接调用 onToggleTask；底部不再有「提交」大按钮。
 * 「结束今天」只在基础防守达到 80% 后出现，用于触发结算/事件/关卡刷新。
 */
@Composable
fun HomeScreen(
    save: GameSave,
    onZoneClick: (ZoneId) -> Unit,
    onOpenTasks: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLevels: () -> Unit,
    onEmergencyToggle: (Boolean) -> Unit,
    onExportBackup: (android.net.Uri) -> Unit,
    bundle: ContentBundle? = null,
    record: DailyTaskRecord? = null,
    locked: Boolean = false,
    onToggleTask: (String, Boolean) -> Unit = { _, _ -> },
    onSubmit: () -> Unit = {},
    onOpenRecords: () -> Unit = onOpenTasks,
    onOpenFortress: () -> Unit = onOpenLevels,
    onOpenGrove: () -> Unit = {},
) {
    val c = LocalFortressColors.current
    val fontScale = LocalDensity.current.fontScale
    // Q1 A+：森林主干派生数据（只读本地存档，GroveEngine 纯函数）
    val trees = remember(save.zones, save.dailyRecords, bundle) { GroveEngine.derive(save, bundle) }
    val summary = remember(trees) { GroveEngine.summary(trees) }
    var moreExpanded by rememberSaveable { mutableStateOf(false) }
    var sheetZone by remember { mutableStateOf<ZoneId?>(null) }
    val today = LocalGameToday.current
    val todayRecord = record ?: save.dailyRecords.firstOrNull { it.logicalDate == today.toString() }
    val emergency = save.emergency.isOn(today)
    val baseline = bundle?.baselineTasks().orEmpty()
    val required = todayRecord?.baselineRequired ?: if (emergency) 2 else 6
    val done = todayRecord?.baselineDone ?: 0
    val rate = (done.toFloat() / required.coerceAtLeast(1)).coerceIn(0f, 1f)
    val doneIds = todayRecord?.items?.filter { it.done }?.map { it.taskId }?.toSet().orEmpty()
    val zoneOf = remember(save.zones) { save.zones.associateBy { it.zoneId } }
    val currentLevel = save.levels.levels.firstOrNull {
        it.status == LevelStatus.ACTIVE || it.status == LevelStatus.GRACE
    }
    val weekRecorded = remember(save.dailyRecords, today) {
        val from = today.minusDays(6).toString()
        val to = today.toString()
        save.dailyRecords.count { it.logicalDate in from..to && it.baselineDone > 0 }
    }
    val remaining = baseline.filter { it.id !in doneIds }
    val settled = todayRecord?.settled == true
    val canEnd = !locked && !settled && rate >= Balance.LEVEL_PASS_RATE
    val levelDay = currentLevel?.let { level ->
        runCatching {
            (ChronoUnit.DAYS.between(LocalDate.parse(level.startDate), today).toInt() + 1)
                .coerceIn(1, Balance.LEVEL_DAYS)
        }.getOrDefault(1)
    } ?: 0
    val levelTitle = when {
        currentLevel == null -> "主线已完成"
        currentLevel.status == LevelStatus.GRACE -> "第 ${currentLevel.levelId} 关 · 补时中"
        else -> "第 ${currentLevel.levelId} 关 · 第 $levelDay / ${Balance.LEVEL_DAYS} 天"
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(onExportBackup) }
    val backupName = "fortresslife-backup-$today.json"

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var confirmAll by rememberSaveable { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<TaskFeedback?>(null) }

    LaunchedEffect(feedback) {
        val current = feedback ?: return@LaunchedEffect
        delay(3500)
        if (feedback == current) feedback = null
    }

    Box(Modifier.fillMaxSize().background(c.canvas)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = DesignTokens.Space.Xl),
        ) {
        // ---- Q1 A+ Web 主干 ----
        item {
            ForestTopBar(
                averageHealth = summary.averageHealth,
                stones = save.wallet.stones,
                onRefresh = {},
                compact = fontScale > 1.4f,
            )
        }

        item {
            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm)) {
                Text(
                    "早上好，${save.profile.nickname.ifBlank { "你" }}",
                    style = FortressType.TitleL,
                    color = c.ink,
                )
                Text(
                    today.format(DateTimeFormatter.ofPattern("yyyy.MM.dd · EEE", Locale.SIMPLIFIED_CHINESE)),
                    style = FortressType.Micro,
                    color = c.inkSoft,
                )
            }
        }

        item {
            ForestScene(
                trees = trees,
                summary = summary,
                onTreeClick = { zoneId -> sheetZone = zoneId },
            )
        }

        item {
            QuickActions(
                onSettle = onSubmit,
                onOpenTasks = onOpenTasks,
                // U-2：不新增 onOpenAdvice 参数，复用 onOpenRecords → 月度检修 → 建议卡
                onOpenAdvice = onOpenRecords,
                undoneCount = baseline.count { it.id !in doneIds },
            )
        }

        item {
            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm)) {
                Text("六分区", style = FortressType.TitleS, color = c.ink)
                Spacer(Modifier.height(DesignTokens.Space.Sm))
                save.zones.sortedBy { it.zoneId.ordinal }.chunked(2).forEach { pair ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = DesignTokens.Space.Xs),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Md),
                    ) {
                        pair.forEach { zone ->
                            val tree = trees.firstOrNull { it.zone == zone.zoneId }
                            ZoneCard(
                                zoneName = zone.zoneId.cn,
                                state = zone.state,
                                health = tree?.health ?: (100 - zone.erosion),
                                stage = tree?.stage ?: GroveStage.SEEDLING,
                                streakDays = tree?.streakDays ?: 0,
                                onClick = { sheetZone = zone.zoneId },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm)) {
                Text("今日待办", style = FortressType.TitleS, color = c.ink)
                Spacer(Modifier.height(DesignTokens.Space.Xs))
                if (baseline.isEmpty()) {
                    Text(
                        "今天没有待办的基础任务。",
                        style = FortressType.BodyM,
                        color = c.inkSoft,
                        modifier = Modifier.heightIn(min = DesignTokens.Touch.Min),
                    )
                } else {
                    baseline.take(3).forEach { task ->
                        TaskCheckRow(
                            task = task,
                            checked = task.id in doneIds,
                            enabled = !locked,
                            zoneState = zoneOf[task.zone]?.state,
                            onCheckedChange = { checked ->
                                onToggleTask(task.id, checked)
                                feedback = taskFeedback(task, checked)
                            },
                            onClick = onOpenTasks,
                        )
                    }
                }
            }
        }

        // ---- ① 更多记录（默认收起，rememberSaveable 记忆；原有功能一项不删）----
        item {
            MoreRecordsSection(
                save = save,
                record = todayRecord,
                bundle = bundle,
                today = today,
                locked = locked,
                expanded = moreExpanded,
                onExpandedChange = { moreExpanded = it },
                onSubmit = onSubmit,
                onToggleTask = onToggleTask,
                onOpenRecords = onOpenRecords,
                onOpenGrove = onOpenGrove,
                onZoneClick = onZoneClick,
                onEmergencyToggle = onEmergencyToggle,
                onExportBackup = onExportBackup,
                onOpenLevels = onOpenLevels,
                onOpenSettings = onOpenSettings,
                content = {
            DataTopBar(
                title = "今日",
                subtitle = today.format(DateTimeFormatter.ofPattern("yyyy.MM.dd · EEE", Locale.SIMPLIFIED_CHINESE)),
                trailing = {
                    Text(
                        "◆ ${save.wallet.stones}",
                        style = FortressType.MetricS,
                        color = c.ink,
                        modifier = Modifier
                            .padding(horizontal = DesignTokens.Space.Xs)
                            .semantics { contentDescription = "基石 ${save.wallet.stones}" },
                    )
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(DesignTokens.Touch.Comfortable),
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多", tint = c.inkSoft)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("导出备份") },
                                onClick = {
                                    menuOpen = false
                                    backupLauncher.launch(backupName)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("我的森林") },
                                onClick = {
                                    menuOpen = false
                                    onOpenGrove()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("主线关卡") },
                                onClick = {
                                    menuOpen = false
                                    onOpenLevels()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("设置") },
                                onClick = {
                                    menuOpen = false
                                    onOpenSettings()
                                },
                            )
                        }
                    }
                },
            )

            GroveEntryCard(save = save, bundle = bundle, onClick = onOpenGrove)

            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Sm),
            ) {
                val compact = maxWidth < 340.dp
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CompletionRing(
                        done = done,
                        required = required,
                        ringSize = if (compact) 112.dp else DesignTokens.Layout.RingSize,
                        stroke = if (compact) 8.dp else DesignTokens.Layout.RingStroke,
                        showText = true,
                    )
                    Spacer(Modifier.width(if (compact) DesignTokens.Space.Md else DesignTokens.Space.Xl))
                    Column(Modifier.weight(1f)) {
                        if (fontScale > 1.4f) {
                            Text(
                                "$done / $required 项 · 达标线 80%",
                                style = FortressType.Micro,
                                color = c.inkSoft,
                            )
                            Spacer(Modifier.height(DesignTokens.Space.Xs))
                        }
                        Text(
                            levelTitle,
                            style = FortressType.TitleS,
                            color = c.ink,
                            maxLines = if (fontScale > 1.4f) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                        LevelTrack(progress = currentLevel)
                        Spacer(Modifier.height(DesignTokens.Space.Md))
                        Text(
                            "本周 $weekRecorded / 7 天有记录",
                            style = FortressType.Micro,
                            color = c.inkSoft,
                        )
                        Spacer(Modifier.height(DesignTokens.Space.Xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Md)) {
                            HeroLink("任务 ›") { onOpenTasks() }
                            when {
                                settled -> Text(
                                    "今天已结束",
                                    style = FortressType.LabelS,
                                    color = c.inkSoft,
                                    modifier = Modifier.heightIn(min = DesignTokens.Touch.Min).padding(top = 13.dp),
                                )
                                canEnd -> HeroLink("结束今天", accent = true) { onSubmit() }
                            }
                        }
                    }
                }
            }

            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen)) {
                DataSectionLabel(
                    text = if (emergency) "基础防守 · 应急" else "基础防守",
                    trailing = {
                        if (remaining.isNotEmpty() && !locked) {
                            Box(
                                Modifier
                                    .sizeIn(
                                        minWidth = DesignTokens.Touch.Min,
                                        minHeight = DesignTokens.Touch.Min,
                                    )
                                    .clickable(role = Role.Button) { confirmAll = true },
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Text("全部记录", style = FortressType.LabelS, color = c.accent)
                            }
                        } else {
                            Text(
                                "$done / $required",
                                style = FortressType.LabelS,
                                color = c.inkSoft,
                                modifier = Modifier.padding(end = DesignTokens.Space.Xs),
                            )
                        }
                    },
                )

                if (baseline.isEmpty()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesignTokens.Touch.Comfortable)
                            .clickable(role = Role.Button, onClick = onOpenTasks),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text("打开今日任务 ›", style = FortressType.BodyM, color = c.accent)
                    }
                } else {
                    baseline.forEach { task ->
                        val zoneState = zoneOf[task.zone]?.state
                        TaskCheckRow(
                            task = task,
                            checked = task.id in doneIds,
                            enabled = !locked,
                            zoneState = zoneState,
                            onCheckedChange = { checked ->
                                onToggleTask(task.id, checked)
                                feedback = taskFeedback(task, checked)
                            },
                            onClick = onOpenTasks,
                        )
                    }
                }

                if (locked) {
                    Text(
                        "红灯锁定 · 先处理分区红灯",
                        style = FortressType.Micro,
                        color = c.redInk,
                        modifier = Modifier.padding(top = DesignTokens.Space.Sm),
                    )
                }
            }

            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen)) {
                DataSectionLabel(
                    text = "六分区",
                    trailing = {
                        Text(
                            "侵蚀 / 100",
                            style = FortressType.Micro,
                            color = c.inkSoft,
                            modifier = Modifier.padding(end = DesignTokens.Space.Xs),
                        )
                    },
                )
                ZonePulseStrip(
                    zones = save.zones,
                    onZoneClick = onZoneClick,
                    modifier = Modifier.padding(top = DesignTokens.Space.Sm),
                )
            }

            Column(Modifier.padding(horizontal = DesignTokens.Space.Screen)) {
                DataSectionLabel(
                    text = "最近 12 周",
                    trailing = {
                        Box(
                            Modifier
                                .sizeIn(
                                    minWidth = DesignTokens.Touch.Min,
                                    minHeight = DesignTokens.Touch.Min,
                                )
                                .clickable(role = Role.Button, onClick = onOpenRecords),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Text("记录 ›", style = FortressType.LabelS, color = c.accent)
                        }
                    },
                )
                Heatmap(
                    records = save.dailyRecords,
                    today = today,
                    weeks = 12,
                    fillWidth = true,
                    onDayClick = { onOpenRecords() },
                    modifier = Modifier.padding(top = DesignTokens.Space.Sm),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = DesignTokens.Space.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text("少", style = FortressType.Micro, color = c.inkSoft)
                    listOf(c.heat0, c.heat1, c.heat2, c.heat3, c.heat4).forEach { color ->
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(color),
                        )
                    }
                    Text("多", style = FortressType.Micro, color = c.inkSoft)
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Space.Screen)
                    .heightIn(min = 56.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription =
                            "应急堡垒模式，当前${if (save.emergency.manualOn) "已开启" else "已关闭"}"
                        role = Role.Switch
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("应急堡垒", style = FortressType.BodyM, color = c.ink)
                    Text("只保留最低执行版", style = FortressType.Micro, color = c.inkSoft)
                }
                Switch(
                    checked = save.emergency.manualOn,
                    onCheckedChange = onEmergencyToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = c.surface,
                        checkedTrackColor = c.accent,
                        uncheckedThumbColor = c.lineStrong,
                        uncheckedTrackColor = c.sunken,
                        uncheckedBorderColor = c.line,
                    ),
                )
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Space.Screen, vertical = DesignTokens.Space.Lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("本地保存", style = FortressType.Micro, color = c.inkSoft)
                    Text(" · ", style = FortressType.Micro, color = c.inkSoft)
                    Box(
                        Modifier
                            .sizeIn(
                                minWidth = DesignTokens.Touch.Min,
                                minHeight = DesignTokens.Touch.Min,
                            )
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "导出备份",
                                onClick = { backupLauncher.launch(backupName) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("导出备份", style = FortressType.Micro, color = c.inkSoft)
                    }
                }
                Text(
                    "不提供医疗诊断，不替代医生。",
                    style = FortressType.Micro,
                    color = c.inkSoft,
                    textAlign = TextAlign.Center,
                )
            }
                },
            )
        }

    }
    // Q1 A+：六树 / 六分区卡点击打开树详情 Sheet，仍可从「更多记录」里的脉条直达 zone/{id}
    sheetZone?.let { zoneId ->
        val tree = trees.firstOrNull { it.zone == zoneId }
        if (tree != null) {
            ForestTreeSheet(
                tree = tree,
                zoneState = zoneOf[zoneId]?.state ?: ZoneState.GREEN,
                tasks = todayRecord?.items?.filter { it.zone == zoneId }
                    ?.map { item ->
                        TaskItemView(
                            title = bundle?.task(item.taskId)?.title ?: item.taskId,
                            done = item.done,
                            tierLabel = item.tier.name,
                        )
                    }.orEmpty(),
                redHint = if (zoneOf[zoneId]?.state == ZoneState.RED) {
                    "这棵树现在需要照顾。打卡不会降低侵蚀，请按就医提示处理后再回来。"
                } else null,
                onDismiss = { sheetZone = null },
                onZoneDetail = { onZoneClick(zoneId); sheetZone = null },
            )
        }
    }

    FeedbackBar(
            message = feedback?.text,
            actionLabel = if (feedback?.canUndo == true) "取消记录" else null,
            onAction = {
                feedback?.let { onToggleTask(it.taskId, false) }
                feedback = null
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = DesignTokens.Space.Md),
        )
    }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("补记剩余 ${remaining.size} 项？") },
            text = { Text("这会把这 ${remaining.size} 项基础任务记为已完成。如果不确定，请逐项确认。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        remaining.forEach { onToggleTask(it.id, true) }
                        feedback = TaskFeedback(
                            taskId = "",
                            canUndo = false,
                            text = "已补记 ${remaining.size} 项",
                        )
                        confirmAll = false
                    },
                ) { Text("补记") }
            },
            dismissButton = {
                TextButton(onClick = { confirmAll = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun HeroLink(
    text: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val c = LocalFortressColors.current
    Box(
        Modifier
            .heightIn(min = DesignTokens.Touch.Min)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            style = FortressType.LabelS,
            color = if (accent) c.accent else c.inkSoft,
        )
    }
}