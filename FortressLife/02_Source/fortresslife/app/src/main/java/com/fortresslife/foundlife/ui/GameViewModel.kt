package com.fortresslife.foundlife.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fortresslife.foundlife.AppContainer
import com.fortresslife.foundlife.FortressApp
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.TaskDef
import com.fortresslife.foundlife.data.model.AuditEntry
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.ClockState
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.DayMode
import com.fortresslife.foundlife.data.model.EmergencyPeriod
import com.fortresslife.foundlife.data.model.ExerciseSet
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.LogicalDay
import com.fortresslife.foundlife.data.model.MonthlyReport
import com.fortresslife.foundlife.data.model.ReportKind
import com.fortresslife.foundlife.data.model.ReviewAnswers
import com.fortresslife.foundlife.data.model.SaveFactory
import com.fortresslife.foundlife.data.model.TamperInfo
import com.fortresslife.foundlife.data.model.TaskKind
import com.fortresslife.foundlife.data.model.TaskSchedule
import com.fortresslife.foundlife.data.model.TaskSource
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.data.model.TrainingSession
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.domain.engine.ApplyResult
import com.fortresslife.foundlife.domain.engine.LevelEngine
import com.fortresslife.foundlife.widget.WidgetUpdater
import com.fortresslife.foundlife.work.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

data class UiState(
    val loading: Boolean = true,
    val save: GameSave? = null,
    val now: Long = 0L,
    /** v2.0 P1：loading 期的占位值；bootstrap 完成后立即被 [GameClock] 的可信逻辑日覆盖 */
    val today: LocalDate = LocalDate.ofEpochDay(0L),
    val tamper: TamperInfo? = null,
    val notice: String? = null,
    val corrupted: Boolean = false,
    val recoveredFromBackup: Boolean = false,
    val busy: Boolean = false,
)

/**
 * 全局 ViewModel：唯一的状态与动作入口。
 *
 * 所有动作都遵循同一套顺序：
 *   1. 用 ClockGuard 刷新游戏时间（拒绝篡改后的时间）
 *   2. 修改存档
 *   3. 跑成就判定
 *   4. 落库（CONFLATED channel，只写最新一版）
 *
 * 没有网络、没有后台服务、没有推送。
 */
class GameViewModel(app: Application) : AndroidViewModel(app) {

    private val container: AppContainer = (app as FortressApp).container
    val content: ContentBundle = container.content.bundle

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var save: GameSave? = null
    private val saveChannel = Channel<GameSave>(Channel.CONFLATED)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            for (s in saveChannel) {
                container.store.save(s)
            }
        }
        viewModelScope.launch { bootstrap() }
    }

    // ============================================================
    // 启动与时间
    // ============================================================

    private suspend fun bootstrap() {
        val loaded = withContext(Dispatchers.IO) { container.store.load() }
        if (loaded.corrupted) {
            _state.value = UiState(loading = false, corrupted = true)
            return
        }

        // v2.0-P0-02：先用落库的 ClockState 建立可信时钟，再取时间。
        // v1.0 在这里直接用 clock.now() 播种系统墙钟，把被篡改的未来时间写进新档。
        val existing = loaded.save
        val verdict = container.clock.refresh(existing?.clock ?: ClockState())
        val now = verdict.effectiveNowMillis
        var s = (existing ?: SaveFactory.newSave(UUID.randomUUID().toString(), now))
            .copy(clock = verdict.state)
        val today = LogicalDay.of(now, s.settings.logicalDayCutHour)

        // v2.0-P0-04：frozen 不再只是落库的死字段。冻结期间跳过补结算与关卡推进，
        // 避免「守卫说冻结、业务照常用冻结日期跑结算」的语义分裂。
        if (!verdict.isFrozen) {
            s = container.settlementEngine.settle(s, today, now).save
            s = container.levelEngine.refresh(s, today, now).save
        }
        s = container.achievementEngine.evaluate(s, now).save

        save = s
        _state.value = UiState(
            loading = false,
            save = s,
            now = now,
            today = today,
            tamper = verdict.tamper?.takeIf { verdict.shouldWarn },
            recoveredFromBackup = loaded.usedBackup,
            notice = loaded.message,
        )
        saveChannel.trySend(s)
        // 提醒排程随存档走：导入备份、重装后由这里恢复，不依赖开机广播
        ReminderScheduler.sync(getApplication(), s.settings.reminderEnabled, s.settings.reminderHour)
    }

    /** 回到前台时调用：刷新时钟、补结算、推进关卡 */
    fun onResume() {
        val current = save ?: return
        viewModelScope.launch {
            val verdict = container.clock.refresh(current.clock)
            var s = current.copy(clock = verdict.state)
            val now = verdict.effectiveNowMillis
            val today = LogicalDay.of(now, s.settings.logicalDayCutHour)
            // v2.0：冻结期间不推进关卡与补结算（见 bootstrap 同处注释）
            val levelResult = if (verdict.isFrozen) {
                LevelEngine.RefreshResult(s)
            } else {
                s = container.settlementEngine.settle(s, today, now).save
                container.levelEngine.refresh(s, today, now)
            }
            s = levelResult.save
            s = container.achievementEngine.evaluate(s, now).save
            save = s
            _state.update {
                it.copy(
                    save = s,
                    now = now,
                    today = today,
                    tamper = verdict.tamper?.takeIf { v -> verdict.shouldWarn } ?: it.tamper,
                )
            }
            saveChannel.trySend(s)
            levelResult.events.filterIsInstance<LevelEngine.LevelEvent.Passed>().firstOrNull()?.let {
                notice("「${it.name}」已通关。")
            }
        }
    }

    private fun refreshTime(): Pair<GameSave, Long>? {
        val current = save ?: return null
        val verdict = container.clock.refresh(current.clock)
        val now = verdict.effectiveNowMillis
        val next = current.copy(clock = verdict.state)
        if (verdict.shouldWarn) {
            _state.update { it.copy(tamper = verdict.tamper) }
        }
        return next to now
    }

    private fun mutate(block: (GameSave, Long) -> GameSave) {
        val (base, now) = refreshTime() ?: return
        var next = block(base, now)
        next = container.achievementEngine.evaluate(next, now).save
        commit(next, now)
    }

    private fun commit(s: GameSave, now: Long) {
        save = s
        _state.update {
            it.copy(save = s, now = now, today = LogicalDay.of(now, s.settings.logicalDayCutHour))
        }
        saveChannel.trySend(s)
        // 桌面小组件与主界面读同一份存档；每次落库后刷新一次
        WidgetUpdater.refresh(getApplication())
    }

    fun notice(text: String) = _state.update { it.copy(notice = text) }
    fun clearNotice() = _state.update { it.copy(notice = null) }
    fun clearTamper() = _state.update { it.copy(tamper = null) }

    // ============================================================
    // 新手引导
    // ============================================================

    fun completeOnboarding() = mutate { s, now ->
        s.copy(profile = s.profile.copy(onboardingDone = true, startedAt = now))
    }

    fun recoverFresh() {
        // v2.0：重开新档时同步重建时钟基准，避免沿用一个被篡改/冻结的状态
        val verdict = container.clock.refresh(ClockState())
        val now = verdict.effectiveNowMillis
        val s = SaveFactory.newSave(UUID.randomUUID().toString(), now, verdict.state)
        save = s
        _state.value = UiState(loading = false, save = s, now = now, today = LogicalDay.of(now))
        saveChannel.trySend(s)
    }

    // ============================================================
    // 任务
    // ============================================================

    /** 今日打卡（保留旧签名，兼容现有调用点） */
    fun toggleTask(taskId: String, done: Boolean) {
        val (base, now) = refreshTime() ?: return
        toggleTask(LogicalDay.of(now, base.settings.logicalDayCutHour), taskId, done)
    }

    /**
     * 指定日期的打卡 / 取消。
     *
     * v3.0：允许补记最近 [Balance.BACKFILL_MAX_DAYS] 天。补记只写「记录」，
     * 不重跑当日结算、关卡推进或事件抽取——历史事实可以补，历史剧情不能重演。
     */
    fun toggleTask(date: LocalDate, taskId: String, done: Boolean) {
        val (base, now) = refreshTime() ?: return
        val today = LogicalDay.of(now, base.settings.logicalDayCutHour)
        if (!container.taskEngine.canBackfill(today, date)) {
            notice("只能补记最近 ${Balance.BACKFILL_MAX_DAYS} 天，未来的日子也记不了。")
            return
        }
        val result = container.taskEngine.toggle(
            save = base,
            taskId = taskId,
            done = done,
            nowMillis = now,
            date = date,
            backfilled = date.isBefore(today),
        )
        // v2.0：基石已由 TaskEngine 经 StoneLedger 幂等发放并写入存档，
        // 这里不再二次写钱包（v1.0 的重复写入是刷基石的入口之一）。
        val next = container.achievementEngine.evaluate(result.save, now).save
        commit(next, now)
        result.message?.let { notice(it) }
        if (result.stateEvents.any { it is com.fortresslife.foundlife.domain.engine.EngineEvent.RedTriggered }) {
            notice("有分区进入红灯。请先阅读就医指引。")
        }
    }

    /** 数量型任务的当日累计值（次数 / 分钟） */
    fun setTaskProgress(date: LocalDate, taskId: String, actual: Int) {
        val (base, now) = refreshTime() ?: return
        val today = LogicalDay.of(now, base.settings.logicalDayCutHour)
        if (!container.taskEngine.canBackfill(today, date)) {
            notice("只能补记最近 ${Balance.BACKFILL_MAX_DAYS} 天。")
            return
        }
        val result = container.taskEngine.setProgress(
            save = base,
            taskId = taskId,
            actual = actual,
            nowMillis = now,
            date = date,
            backfilled = date.isBefore(today),
        )
        val next = container.achievementEngine.evaluate(result.save, now).save
        commit(next, now)
        result.message?.let { notice(it) }
    }

    // ============================================================
    // 自建任务
    // ============================================================

    /**
     * 新建用户任务。返回 null 表示参数不合法/超过上限（原因已通过 notice 告知）。
     *
     * 自建任务固定 −1 侵蚀 / +1 基石，且每天只有前 3 项实际生效；
     * 用户不能自定义效果值，避免把「加任务」变成刷侵蚀的工具。
     */
    fun createCustomTask(
        title: String,
        zone: ZoneId,
        kind: TaskKind,
        target: Int,
        unit: String,
        schedule: TaskSchedule,
        weeklyTarget: Int,
        weekdays: Set<Int>,
    ): String? {
        val current = save ?: return null
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            notice("给任务起个名字。")
            return null
        }
        if (current.customTasks.size >= Balance.MAX_CUSTOM_TASKS) {
            notice("自建任务最多 ${Balance.MAX_CUSTOM_TASKS} 个。先归档一些。")
            return null
        }
        val id = "custom." + UUID.randomUUID().toString().replace("-", "").take(10)

        var created: String? = null
        mutate { s, now ->
            val task = TaskDef(
                id = id,
                tier = TaskTier.CUSTOM,
                zone = zone,
                title = cleanTitle.take(24),
                hint = "",
                manualAnchor = null,
                erosionMilli = -Balance.CUSTOM_TASK_EROSION_MILLI,
                stones = Balance.CUSTOM_TASK_STONES,
                kind = kind,
                target = if (kind == TaskKind.BOOLEAN) 1 else target.coerceIn(1, 99),
                unit = if (kind == TaskKind.DURATION) "分钟" else if (kind == TaskKind.COUNT) unit.ifBlank { "次" } else "",
                schedule = schedule,
                weeklyTarget = if (schedule == TaskSchedule.WEEKLY_N) weeklyTarget.coerceIn(1, Balance.WEEKLY_TARGET_MAX) else 1,
                weekdays = if (schedule == TaskSchedule.WEEKDAYS) weekdays.sorted() else emptyList(),
                source = TaskSource.USER,
                archived = false,
                createdAt = now,
            )
            created = id
            s.copy(customTasks = s.customTasks + task)
        }
        if (created != null) notice("已添加「${cleanTitle.take(24)}」。")
        return created
    }

    /** 归档 / 恢复自建任务；历史记录不删 */
    fun archiveCustomTask(taskId: String, archived: Boolean) = mutate { s, _ ->
        s.copy(customTasks = s.customTasks.map { if (it.id == taskId) it.copy(archived = archived) else it })
    }

    /** 编辑自建任务的标题与目标（不开放效果值） */
    fun updateCustomTask(taskId: String, title: String, target: Int) = mutate { s, _ ->
        val clean = title.trim()
        s.copy(
            customTasks = s.customTasks.map {
                if (it.id != taskId) it
                else it.copy(
                    title = clean.ifBlank { it.title }.take(24),
                    target = if (it.kind == TaskKind.BOOLEAN) 1 else target.coerceIn(1, 99),
                )
            }
        )
    }

    /** 彻底删除自建任务；已产生的历史记录保持原样（记录里只存 taskId） */
    fun deleteCustomTask(taskId: String) = mutate { s, _ ->
        s.copy(customTasks = s.customTasks.filterNot { it.id == taskId })
    }

    /** 本地每日提醒开关。权限由调用方（设置页）负责申请。 */
    fun setReminder(enabled: Boolean) {
        mutate { s, _ -> s.copy(settings = s.settings.copy(reminderEnabled = enabled)) }
        ReminderScheduler.sync(
            getApplication(),
            enabled,
            save?.settings?.reminderHour ?: ReminderScheduler.DEFAULT_HOUR,
        )
    }

    fun setScores(energy: Int?, stress: Int?) {
        mutate { s, now ->
            val today = LogicalDay.of(now, s.settings.logicalDayCutHour)
            container.taskEngine.setScores(s, today, energy, stress, now)
        }
    }

    fun submitDay() {
        val (base, now) = refreshTime() ?: return
        val today = LogicalDay.of(now, base.settings.logicalDayCutHour)
        val record = container.taskEngine.recordOf(base, today)
            ?: container.taskEngine.emptyRecord(base, today, now)
        var next = container.taskEngine.upsert(base, record.copy(settled = true))

        val rate = (record.baselineDone.toFloat() / record.baselineRequired.coerceAtLeast(1))
            .coerceIn(0f, 1f)
        val spawn = container.eventEngine.maybeSpawn(next, now)
        next = spawn.save
        next = container.levelEngine.refresh(next, today, now).save
        next = container.achievementEngine.evaluate(next, now).save
        commit(next, now)
        val pct = (rate * 100).toInt()
        notice(
            if (spawn.spawned != null) "今日达成 $pct%。有一件事需要你做个决定。"
            else "今日达成 $pct%。基础防守不要求 100%，80% 就算过关。"
        )
    }

    fun recordOf(date: LocalDate): DailyTaskRecord? = save?.let { container.taskEngine.recordOf(it, date) }

    fun modeOf(date: LocalDate): DayMode =
        save?.let { container.taskEngine.modeOf(it, date) } ?: DayMode.NORMAL

    // ============================================================
    // 应急堡垒模式
    // ============================================================

    fun setEmergency(on: Boolean) = mutate { s, now ->
        s.copy(emergency = s.emergency.copy(manualOn = on, manualSince = if (on) now else null))
    }

    fun addEmergencyPeriod(start: LocalDate, end: LocalDate, label: String) = mutate { s, _ ->
        val period = EmergencyPeriod(
            id = "period-" + UUID.randomUUID().toString().take(8),
            startDate = start.toString(),
            endDate = end.toString(),
            label = label,
        )
        s.copy(emergency = s.emergency.copy(periods = s.emergency.periods + period))
    }

    fun removeEmergencyPeriod(id: String) = mutate { s, _ ->
        s.copy(emergency = s.emergency.copy(periods = s.emergency.periods.filterNot { it.id == id }))
    }

    // ============================================================
    // 红灯
    // ============================================================

    fun acknowledgeRed(zoneId: ZoneId) = mutate { s, now ->
        container.redLightMachine.acknowledge(s, zoneId, now)
    }

    fun confirmMedical(zoneId: ZoneId) = mutate { s, now ->
        container.redLightMachine.confirmMedical(s, zoneId, now)
    }

    fun recordFollowUpDay(zoneId: ZoneId) {
        val (base, now) = refreshTime() ?: return
        val result = container.redLightMachine.recordFollowUpDay(base, zoneId, now)
        val next = when (result) {
            is ApplyResult.Applied -> result.save
            is ApplyResult.Rejected -> {
                notice(
                    when (result.reason) {
                        "NEED_MEDICAL_CONFIRM" -> "请先在现实中完成就医，并点「我已就医」。"
                        "MAX_FOLLOW_UP_ROUNDS" -> "医嘱执行已满 3 轮，剩下的交给时间和医生。"
                        else -> "暂时无法记录。"
                    }
                )
                base
            }
        }
        commit(next, now)
    }

    fun tryClearRed(zoneId: ZoneId) {
        val (base, now) = refreshTime() ?: return
        when (val result = container.redLightMachine.tryClear(base, zoneId, now)) {
            is ApplyResult.Applied -> {
                var next = result.save
                if (result.zone.state != ZoneState.RED) {
                    next = next.copy(
                        audit = (next.audit + AuditEntry(now, "RED_CLEARED", zoneId.name))
                            .takeLast(200)
                    )
                    notice("红灯已解除。它不是被打卡消掉的，是你真的处理了。")
                }
                next = container.achievementEngine.evaluate(next, now).save
                commit(next, now)
            }
            is ApplyResult.Rejected -> {
                val text = when (result.reason) {
                    "COOLDOWN_72H" -> "红灯至少保留 72 小时。给自己一点观察时间。"
                    "NEED_MEDICAL_CONFIRM" -> "需要先在现实中就医，并在分区页点「我已就医」。"
                    "NOT_RED" -> "该分区目前不是红灯。"
                    else -> "现在还无法解除。"
                }
                notice(text)
            }
        }
    }

    // ============================================================
    // 事件
    // ============================================================

    fun chooseEvent(pendingId: String, optionId: String) {
        val (base, now) = refreshTime() ?: return
        val result = container.eventEngine.choose(base, pendingId, optionId, now)
        if (result == null) {
            // v2.0-P0-12：v1.0 直接 return，但 EventDialog 的 onFinished 是空实现，
            // 模板/选项被删或存档损坏时弹窗永远关不掉，用户被卡死。
            commit(container.eventEngine.dismiss(base, pendingId), now)
            notice("这件事已经失效，已为你跳过。")
            return
        }
        var next = container.achievementEngine.evaluate(result.save, now).save
        next = container.levelEngine.refresh(next, LogicalDay.of(now), now).save
        commit(next, now)
        notice(result.resultText)
    }

    fun dismissEvent(pendingId: String) = mutate { s, _ ->
        container.eventEngine.dismiss(s, pendingId)
    }

    // ============================================================
    // 月度检修
    // ============================================================

    fun submitReview(answers: ReviewAnswers, kind: ReportKind): String? {
        val (base, now) = refreshTime() ?: return null
        val today = LogicalDay.of(now, base.settings.logicalDayCutHour)
        val periodStart = if (kind == ReportKind.MONTHLY) today.minusDays(29).toString() else today.minusDays(89).toString()
        val result = container.reviewEngine.generate(
            save = base,
            answers = answers,
            kind = kind,
            periodStart = periodStart,
            periodEnd = today.toString(),
            now = now,
        )
        var next = container.achievementEngine.evaluate(result.save, now).save
        commit(next, now)
        notice("检修完成。报告只给了 ${result.report.suggestions.size} 条建议。")
        return result.report.id
    }

    fun adoptSuggestion(reportId: String) = mutate { s, now ->
        val report = s.reports.firstOrNull { it.id == reportId } ?: return@mutate s
        val first = report.suggestions.firstOrNull() ?: return@mutate s
        s.copy(
            audit = (s.audit + AuditEntry(now, "ADOPT_ONE", "${reportId}:${first.ruleId}")).takeLast(200),
            stories = (s.stories + com.fortresslife.foundlife.data.model.StoryEntry(
                id = "story.adopt.$reportId",
                kind = com.fortresslife.foundlife.data.model.StoryKind.REVIEW,
                refId = reportId,
                title = "只改一件事",
                body = "你从报告里只挑了一条：${first.headline}\n\n其他的先放着。一个月后再看。",
                createdAt = now,
            )).takeLast(Balance.MAX_STORIES),
        )
    }

    fun report(id: String): MonthlyReport? = save?.reports?.firstOrNull { it.id == id }

    // ============================================================
    // 训练
    // ============================================================

    fun submitTraining(
        session: TrainingSession,
        exercises: List<ExerciseSet>,
        sharpPain: Boolean,
        painLocation: String?,
        painScale: Int?,
        durationMin: Int?,
        note: String?,
    ) {
        val (base, now) = refreshTime() ?: return
        val today = LogicalDay.of(now, base.settings.logicalDayCutHour)
        val result = container.trainingEngine.submit(
            save = base,
            date = today,
            session = session,
            exercises = exercises,
            sharpPain = sharpPain,
            painLocation = painLocation,
            painScale = painScale,
            durationMin = durationMin,
            note = note,
            now = now,
        )
        var next = container.achievementEngine.evaluate(result.save, now).save
        commit(next, now)
        notice(result.message)
    }

    fun trainingRecords() = save?.training?.sortedByDescending { it.date } ?: emptyList()

    // ============================================================
    // 皮肤
    // ============================================================

    fun purchaseSkin(skinId: String) {
        val (base, now) = refreshTime() ?: return
        when (val result = container.economyEngine.purchase(base, skinId)) {
            is com.fortresslife.foundlife.domain.economy.EconomyEngine.PurchaseResult.Success -> {
                var next = container.achievementEngine.evaluate(result.save, now).save
                commit(next, now)
                notice("已解锁「${result.skin.name}」。它只改变外观，不改变任何数值。")
            }
            is com.fortresslife.foundlife.domain.economy.EconomyEngine.PurchaseResult.Insufficient ->
                notice("基石还差 ${result.missing} 点。基石只能靠完成任务和检修获得。")
            is com.fortresslife.foundlife.domain.economy.EconomyEngine.PurchaseResult.AlreadyOwned ->
                notice("已经拥有这套外观了。")
            is com.fortresslife.foundlife.domain.economy.EconomyEngine.PurchaseResult.NotFound ->
                notice("外观不存在。")
        }
    }

    fun equipSkin(skinId: String) = mutate { s, _ ->
        container.economyEngine.equip(s, skinId) ?: s
    }

    // ============================================================
    // 备份 / PDF / 清除
    // ============================================================

    fun exportBackup(uri: Uri) {
        val s = save ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.backup.exportTo(uri, s)
            withContext(Dispatchers.Main) {
                notice(
                    result.fold(
                        onSuccess = { bytes -> "存档已导出（${bytes / 1024} KB）。请把它放到安全的地方。" },
                        onFailure = { "导出失败：${it.message}" },
                    )
                )
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.backup.importFrom(uri)
            withContext(Dispatchers.Main) {
                result.fold(
                    onSuccess = { imported ->
                        val verdict = container.clock.refresh(imported.clock)
                        var s = imported.copy(clock = verdict.state)
                        val now = verdict.effectiveNowMillis
                        s = container.levelEngine.refresh(s, LogicalDay.of(now), now).save
                        save = s
                        _state.update {
                            it.copy(save = s, now = now, today = LogicalDay.of(now), corrupted = false)
                        }
                        saveChannel.trySend(s)
                        notice("存档已恢复。关卡进度以导入文件为准。")
                    },
                    onFailure = { notice("导入失败：${it.message ?: "文件格式不正确"}") },
                )
            }
        }
    }

    fun exportReportPdf(uri: Uri, reportId: String) {
        val s = save ?: return
        val report = s.reports.firstOrNull { it.id == reportId } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.pdf.writeReport(uri, s, report)
            withContext(Dispatchers.Main) {
                result.fold(
                    onSuccess = {
                        val updated = container.reviewEngine.markExported(s, reportId, container.clock.now())
                        commit(updated, container.clock.now())
                        notice("PDF 已保存。")
                    },
                    onFailure = { notice("PDF 导出失败：${it.message}") },
                )
            }
        }
    }

    fun exportPaperTemplate(uri: Uri) {
        val s = save ?: return
        // v2.0 P1：模板起始日取游戏时钟口径，与关卡/日历保持一致
        val start = LogicalDay.of(container.clock.now(), s.settings.logicalDayCutHour)
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.pdf.writePaperTemplate(uri, s, start)
            withContext(Dispatchers.Main) {
                notice(result.fold({ "纸质模板已保存，可直接打印。" }, { "导出失败：${it.message}" }))
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            container.store.clearAll()
            val verdict = container.clock.refresh(ClockState())
            val now = verdict.effectiveNowMillis
            val fresh = SaveFactory.newSave(UUID.randomUUID().toString(), now, verdict.state)
            withContext(Dispatchers.Main) {
                save = fresh
                _state.value = UiState(loading = false, save = fresh, now = now, today = LogicalDay.of(now))
                saveChannel.trySend(fresh)
                notice("本地数据已清除。")
            }
        }
    }

    fun deleteSaveOnlyForTest() {
        container.store.clearAll()
    }

    fun versionName(): String = runCatching {
        val info = getApplication<Application>().packageManager
            .getPackageInfo(getApplication<Application>().packageName, 0)
        info.versionName ?: "1.0.0"
    }.getOrDefault("1.0.0")
}

