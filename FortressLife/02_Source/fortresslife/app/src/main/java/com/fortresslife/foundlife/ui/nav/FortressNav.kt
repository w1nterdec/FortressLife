package com.fortresslife.foundlife.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.foundation.layout.Column
import com.fortresslife.foundlife.data.model.ReportKind
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.ui.GameViewModel
import com.fortresslife.foundlife.ui.components.FortressBottomBar
import com.fortresslife.foundlife.ui.components.RedAlertDialog
import com.fortresslife.foundlife.ui.components.TamperDialog
import com.fortresslife.foundlife.ui.components.EventDialog
import com.fortresslife.foundlife.ui.screens.CalendarScreen
import com.fortresslife.foundlife.ui.screens.FortressHubScreen
import com.fortresslife.foundlife.ui.screens.GroveScreen
import com.fortresslife.foundlife.ui.screens.HomeScreen
import com.fortresslife.foundlife.ui.screens.KnowledgeScreen
import com.fortresslife.foundlife.ui.screens.LevelDetailScreen
import com.fortresslife.foundlife.ui.screens.LevelsScreen
import com.fortresslife.foundlife.ui.screens.MeHubScreen
import com.fortresslife.foundlife.ui.screens.OnboardingScreen
import com.fortresslife.foundlife.ui.screens.RecordsScreen
import com.fortresslife.foundlife.ui.screens.ReviewReportScreen
import com.fortresslife.foundlife.ui.screens.ReviewScreen
import com.fortresslife.foundlife.ui.screens.SettingsScreen
import com.fortresslife.foundlife.ui.screens.SkinsScreen
import com.fortresslife.foundlife.ui.screens.SplashScreen
import com.fortresslife.foundlife.ui.screens.StoriesScreen
import com.fortresslife.foundlife.ui.screens.TodayTasksScreen
import com.fortresslife.foundlife.ui.screens.TrainingScreen
import com.fortresslife.foundlife.ui.screens.ZoneDetailScreen
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalContentBundle
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import kotlinx.coroutines.delay

private val mainRoutes = setOf("home", "records", "fortress", "knowledge", "me")

@Composable
fun FortressNavHost(vm: GameViewModel) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    LaunchedEffect(ui.notice) {
        ui.notice?.let {
            snackbar.showSnackbar(it)
            vm.clearNotice()
        }
    }

    val showBottom = route != null && mainRoutes.any { route.startsWith(it) }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = LocalFortressColors.current.canvas,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (showBottom) {
                    FortressBottomBar(currentRoute = route?.substringBefore("?")) { target ->
                        navController.navigate(target) {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = "splash",
                modifier = Modifier.padding(padding),
            ) {
                composable("splash") {
                    SplashScreen { }
                    LaunchedEffect(ui.loading, ui.corrupted, ui.save?.saveId) {
                        if (ui.loading) return@LaunchedEffect
                        delay(700)
                        when {
                            ui.corrupted -> navController.navigate("recovery") {
                                popUpTo("splash") { inclusive = true }
                            }
                            ui.save != null -> navController.navigate(
                                if (ui.save?.profile?.onboardingDone == true) "home" else "onboarding"
                            ) { popUpTo("splash") { inclusive = true } }
                            else -> navController.navigate("recovery") {
                                popUpTo("splash") { inclusive = true }
                            }
                        }
                    }
                }

                composable("onboarding") {
                    OnboardingScreen {
                        vm.completeOnboarding()
                        navController.navigate("home") { popUpTo("onboarding") { inclusive = true } }
                    }
                }

                composable("recovery") {
                    RecoveryScreen(
                        onRestart = {
                            vm.recoverFresh()
                            navController.navigate("onboarding") { popUpTo("recovery") { inclusive = true } }
                        }
                    )
                }

                composable("home") {
                    val save = ui.save ?: return@composable
                    val today = ui.today
                    HomeScreen(
                        save = save,
                        onZoneClick = { navController.navigate("zone/${it.name}") },
                        onOpenTasks = { navController.navigate("tasks") },
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenLevels = { navController.navigate("levels") },
                        onEmergencyToggle = vm::setEmergency,
                        onExportBackup = vm::exportBackup,
                        bundle = vm.content,
                        record = vm.recordOf(today),
                        locked = save.isTaskLocked,
                        onToggleTask = vm::toggleTask,
                        onSubmit = vm::submitDay,
                        onOpenRecords = { navController.navigate("records") },
                        onOpenFortress = { navController.navigate("fortress") },
                        onOpenGrove = { navController.navigate("grove") },
                    )
                }

                composable("records") {
                    val save = ui.save ?: return@composable
                    // U-3 / Q4：不改 RecordsScreen 签名，通过 CompositionLocal 提供只读内容包，
                    // 供石头账本把 taskId 显示成中文任务名。仅本机内存传递，零网络。
                    CompositionLocalProvider(LocalContentBundle provides vm.content) {
                        RecordsScreen(
                            save = save,
                            onOpenReview = { navController.navigate("review?kind=MONTHLY") },
                            onOpenZone = { navController.navigate("zone/${it.name}") },
                        )
                    }
                }

                composable("fortress") {
                    val save = ui.save ?: return@composable
                    FortressHubScreen(
                        save = save,
                        onNavigate = { navController.navigate(it) },
                    )
                }

                composable("grove") {
                    val save = ui.save ?: return@composable
                    GroveScreen(
                        save = save,
                        bundle = vm.content,
                        onBack = { navController.popBackStack() },
                        onZoneClick = { navController.navigate("zone/${it.name}") },
                    )
                }

                composable("me") {
                    val save = ui.save ?: return@composable
                    MeHubScreen(
                        save = save,
                        versionName = vm.versionName(),
                        onNavigate = { navController.navigate(it) },
                    )
                }

                composable("tasks") {
                    val save = ui.save ?: return@composable
                    val today = ui.today
                    TodayTasksScreen(
                        save = save,
                        bundle = vm.content,
                        today = today,
                        record = vm.recordOf(today),
                        locked = save.isTaskLocked,
                        onBack = { navController.popBackStack() },
                        onToggle = vm::toggleTask,
                        onScores = vm::setScores,
                        onSubmit = vm::submitDay,
                        onOpenKnowledge = { navController.navigate("knowledge?anchor=$it") },
                        onEmergency = vm::setEmergency,
                        onProgress = { id, value -> vm.setTaskProgress(today, id, value) },
                        onCreateTask = { title, zone, kind, target, unit, schedule, weekly, days ->
                            vm.createCustomTask(title, zone, kind, target, unit, schedule, weekly, days)
                        },
                        onArchiveTask = vm::archiveCustomTask,
                    )
                }

                composable(
                    "zone/{zoneId}",
                    arguments = listOf(navArgument("zoneId") { type = NavType.StringType }),
                ) { entry ->
                    val save = ui.save ?: return@composable
                    val zoneId = runCatching {
                        ZoneId.valueOf(entry.arguments?.getString("zoneId") ?: "SLEEP")
                    }.getOrDefault(ZoneId.SLEEP)
                    ZoneDetailScreen(
                        save = save,
                        bundle = vm.content,
                        zoneId = zoneId,
                        now = ui.now,
                        onBack = { navController.popBackStack() },
                        onOpenKnowledge = { navController.navigate("knowledge?anchor=$it") },
                        onAcknowledge = { vm.acknowledgeRed(zoneId) },
                        onConfirmMedical = { vm.confirmMedical(zoneId) },
                        onFollowUp = { vm.recordFollowUpDay(zoneId) },
                        onTryClear = { vm.tryClearRed(zoneId) },
                    )
                }

                composable("calendar") {
                    val save = ui.save ?: return@composable
                    CalendarScreen(
                        save = save,
                        bundle = vm.content,
                        onBack = { navController.popBackStack() },
                        onAddPeriod = { s, e, label -> vm.addEmergencyPeriod(s, e, label) },
                        onRemovePeriod = vm::removeEmergencyPeriod,
                        onOpenReview = { navController.navigate("review?kind=MONTHLY") },
                        onToggleTask = { date, id, done -> vm.toggleTask(date, id, done) },
                    )
                }

                composable(
                    "knowledge?anchor={anchor}",
                    arguments = listOf(
                        navArgument("anchor") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    ),
                ) { entry ->
                    KnowledgeScreen(
                        bundle = vm.content,
                        initialAnchor = entry.arguments?.getString("anchor"),
                        onBack = if (showBottom) null else ({ navController.popBackStack() }),
                    )
                }
                composable("knowledge") {
                    KnowledgeScreen(
                        bundle = vm.content,
                        initialAnchor = null,
                        onBack = null,
                    )
                }

                composable("stories") {
                    val save = ui.save ?: return@composable
                    StoriesScreen(
                        save = save,
                        bundle = vm.content,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable("skins") {
                    val save = ui.save ?: return@composable
                    SkinsScreen(
                        save = save,
                        onBack = { navController.popBackStack() },
                        onPurchase = vm::purchaseSkin,
                        onEquip = vm::equipSkin,
                    )
                }

                composable("settings") {
                    val save = ui.save ?: return@composable
                    SettingsScreen(
                        save = save,
                        versionName = vm.versionName(),
                        onBack = { navController.popBackStack() },
                        onExport = vm::exportBackup,
                        onImport = vm::importBackup,
                        onExportTemplate = vm::exportPaperTemplate,
                        onReminderChange = vm::setReminder,
                        onClearAll = {
                            vm.clearAllData()
                            navController.navigate("onboarding") { popUpTo("home") { inclusive = true } }
                        },
                    )
                }

                composable("levels") {
                    val save = ui.save ?: return@composable
                    LevelsScreen(
                        save = save,
                        bundle = vm.content,
                        onBack = { navController.popBackStack() },
                        onOpenLevel = { navController.navigate("level/$it") },
                    )
                }

                composable(
                    "level/{levelId}",
                    arguments = listOf(navArgument("levelId") { type = NavType.IntType }),
                ) { entry ->
                    val save = ui.save ?: return@composable
                    LevelDetailScreen(
                        save = save,
                        bundle = vm.content,
                        levelId = entry.arguments?.getInt("levelId") ?: 1,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    "review?kind={kind}",
                    arguments = listOf(
                        navArgument("kind") {
                            type = NavType.StringType
                            defaultValue = "MONTHLY"
                        }
                    ),
                ) { entry ->
                    val kind = runCatching {
                        ReportKind.valueOf(entry.arguments?.getString("kind") ?: "MONTHLY")
                    }.getOrDefault(ReportKind.MONTHLY)
                    ReviewScreen(
                        kind = kind,
                        onBack = { navController.popBackStack() },
                        onSubmit = { answers ->
                            vm.submitReview(answers, kind)?.let { id ->
                                navController.navigate("report/$id")
                            }
                        },
                    )
                }

                composable(
                    "report/{reportId}",
                    arguments = listOf(navArgument("reportId") { type = NavType.StringType }),
                ) { entry ->
                    val id = entry.arguments?.getString("reportId") ?: return@composable
                    val report = vm.report(id) ?: return@composable
                    val adopted = ui.save?.audit?.any { it.type == "ADOPT_ONE" && it.detail.startsWith(id) } == true
                    ReviewReportScreen(
                        report = report,
                        bundle = vm.content,
                        onBack = { navController.popBackStack() },
                        onAdopt = { vm.adoptSuggestion(id) },
                        onExportPdf = { uri -> vm.exportReportPdf(uri, id) },
                        adopted = adopted,
                    )
                }

                composable("training") {
                    TrainingScreen(
                        save = ui.save ?: return@composable,
                        bundle = vm.content,
                        records = vm.trainingRecords(),
                        onBack = { navController.popBackStack() },
                        onSubmit = { session, sets, pain, loc, scale, dur, note ->
                            vm.submitTraining(session, sets, pain, loc, scale, dur, note)
                        },
                    )
                }
            }
        }

        // ---------- 模态优先级：红灯 > 时间篡改 > 事件 ----------
        val save = ui.save
        if (save != null) {
            val reds = save.pendingRedAlerts
            if (reds.isNotEmpty()) {
                RedAlertDialog(
                    zones = reds,
                    bundle = vm.content,
                    onAcknowledge = {
                        reds.forEach { vm.acknowledgeRed(it.zoneId) }
                    },
                    onOpenGuide = { },
                )
            } else if (ui.tamper != null) {
                TamperDialog(onDismiss = vm::clearTamper)
            } else {
                val pending = save.pendingEvents.firstOrNull()
                val def = pending?.let { vm.content.event(it.templateId) }
                if (pending != null && def != null) {
                    EventDialog(
                        pending = pending,
                        def = def,
                        onChoose = { optionId -> vm.chooseEvent(pending.pendingId, optionId) },
                        // v2.0 P2：兜底关闭。若事件模板/选项被删或存档异常，
                        // onChoose 没能移除 pending，弹窗也不会把用户永久卡住。
                        onFinished = { vm.dismissEvent(pending.pendingId) },
                    )
                }
            }
        }

        if (ui.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("载入堡垒…", style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.inkSoft)
            }
        }
    }
}

@Composable
private fun RecoveryScreen(onRestart: () -> Unit) {
    Box(
        Modifier.fillMaxSize().padding(DesignTokens.Space.Xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("存档无法读取", style = MaterialTheme.typography.headlineSmall, color = LocalFortressColors.current.red)
            Text(
                "文件存在但校验失败。可能是在写入过程中被强制中断。\n\nApp 不会自动清空你的数据。你可以先在系统文件管理器里备份 files/save 目录，再选择重新开始。",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalFortressColors.current.inkSoft,
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(10.dp))
            androidx.compose.material3.Button(onClick = onRestart) { Text("重新开始") }
        }
    }
}
