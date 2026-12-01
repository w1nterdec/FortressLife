package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.TaskDef
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.DayMode
import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.TaskItemRecord
import com.fortresslife.foundlife.data.model.TaskKind
import com.fortresslife.foundlife.data.model.TaskSchedule
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.domain.economy.StoneLedger
import java.time.LocalDate

/**
 * 打卡引擎。
 *
 * 设计要点：
 * 1. 勾选即生效（不做"提交时才结算"），避免用户杀进程丢进度。
 * 2. 取消勾选**不回退侵蚀、不回收基石**——否则可以反复勾选刷分。
 * 3. 基石有每日上限，且与侵蚀增量完全解耦（经济引擎不碰侵蚀）。
 * 4. 红灯期引擎会把 TASK_* 增量压成 0，本层只负责如实记录。
 * 5. v3.0：内置任务与用户自建任务共用同一套记录结构；自建任务不进入
 *    `baselineRequired`，每天最多 [Balance.CUSTOM_TASK_EFFECT_CAP_PER_DAY] 项实际影响侵蚀。
 * 6. v3.0：数量型任务允许留 `done=false` 的半程记录；所有计数只统计 `done=true`。
 */
class TaskEngine(
    private val content: ContentBundle,
    private val erosion: ErosionEngine,
) {

    data class ToggleResult(
        val save: GameSave,
        val record: DailyTaskRecord,
        val changed: Boolean,
        val message: String? = null,
        val stateEvents: List<EngineEvent> = emptyList(),
        /** 本次应发放的基石数。引擎只算数，不写钱包——钱包由上层经济模块处理 */
        val stonesGained: Int = 0,
    )

    // ============================================================
    // 任务解析
    // ============================================================

    /** 内置任务 + 用户任务。顺序稳定：内置在前，自建按创建时间。 */
    fun allTasks(save: GameSave): List<TaskDef> =
        content.tasks + save.customTasks.sortedBy { it.createdAt }

    fun taskOf(save: GameSave, taskId: String): TaskDef? =
        content.task(taskId) ?: save.customTasks.firstOrNull { it.id == taskId }

    /** 今日/某日应显示的任务（已归档与不在当天频次内的都不返回） */
    fun tasksForDay(save: GameSave, date: LocalDate): List<TaskDef> =
        allTasks(save).filter { !it.archived && it.scheduledOn(date) }

    fun baselineTasksFor(save: GameSave, date: LocalDate): List<TaskDef> =
        tasksForDay(save, date).filter { it.tier == TaskTier.BASELINE }

    fun advancedTasksFor(save: GameSave, date: LocalDate): List<TaskDef> =
        tasksForDay(save, date).filter { it.tier == TaskTier.ADVANCED }

    fun customTasksFor(save: GameSave, date: LocalDate): List<TaskDef> =
        tasksForDay(save, date).filter { it.tier == TaskTier.CUSTOM }

    fun archivedCustomTasks(save: GameSave): List<TaskDef> =
        save.customTasks.filter { it.archived }.sortedByDescending { it.createdAt }

    // ============================================================
    // 记录读取
    // ============================================================

    fun modeOf(save: GameSave, date: LocalDate): DayMode =
        if (save.emergency.isOn(date)) DayMode.EMERGENCY else DayMode.NORMAL

    fun requiredOf(save: GameSave, date: LocalDate): Int =
        if (modeOf(save, date) == DayMode.EMERGENCY) Balance.BASELINE_REQUIRED_EMERGENCY
        else Balance.BASELINE_REQUIRED_NORMAL

    fun recordOf(save: GameSave, date: LocalDate): DailyTaskRecord? =
        save.dailyRecords.firstOrNull { it.logicalDate == date.toString() }

    /** 某天已完成的任务 id 集合（只含 done=true，半程数量任务不算完成） */
    fun doneIdsOf(save: GameSave, date: LocalDate): Set<String> =
        recordOf(save, date)?.items?.filter { it.done }?.map { it.taskId }?.toSet().orEmpty()

    fun itemOf(save: GameSave, date: LocalDate, taskId: String): TaskItemRecord? =
        recordOf(save, date)?.items?.firstOrNull { it.taskId == taskId }

    // ============================================================
    // 周频次
    // ============================================================

    /** 包含 [date] 的那一周的周一 */
    fun weekStartOf(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

    fun weeklyDone(save: GameSave, date: LocalDate, taskId: String): Int {
        val start = weekStartOf(date)
        val end = start.plusDays(6)
        return save.dailyRecords
            .filter { it.logicalDate >= start.toString() && it.logicalDate <= end.toString() }
            .sumOf { rec -> rec.items.count { it.taskId == taskId && it.done } }
    }

    fun weeklyTargetOf(task: TaskDef): Int = when (task.schedule) {
        TaskSchedule.WEEKLY_N -> task.weeklyTarget.coerceIn(1, Balance.WEEKLY_TARGET_MAX)
        else -> 7
    }

    fun weeklyMet(save: GameSave, date: LocalDate, task: TaskDef): Boolean =
        task.schedule == TaskSchedule.WEEKLY_N && weeklyDone(save, date, task.id) >= weeklyTargetOf(task)

    // ============================================================
    // 勾选
    // ============================================================

    /**
     * 勾选 / 取消勾选一个任务。
     * @param done true=完成，false=取消
     * @param backfilled 事后补记；只写事实标记，不重跑结算与事件
     */
    fun toggle(
        save: GameSave,
        taskId: String,
        done: Boolean,
        nowMillis: Long,
        date: LocalDate,
        backfilled: Boolean = false,
    ): ToggleResult {
        val task = taskOf(save, taskId)
            ?: return ToggleResult(save, emptyRecord(save, date, nowMillis), false, "任务不存在")

        val existing = recordOf(save, date) ?: emptyRecord(save, date, nowMillis)
        val existingItem = existing.items.firstOrNull { it.taskId == taskId }

        if (!done) {
            if (existingItem == null) return ToggleResult(save, existing, false, null)
            val stripped = existing.copy(
                items = existing.items.filterNot { it.taskId == taskId },
                updatedAt = nowMillis,
            )
            return ToggleResult(upsert(save, recount(stripped)), stripped, true, "已取消勾选（侵蚀不会退回）")
        }

        // 已经是 done：重复勾选不再发任何东西
        if (existingItem?.done == true) return ToggleResult(save, existing, false, null)

        // 周频次任务：本周目标已满，多记一天只算事实、不给效果
        val weeklyBlocked = weeklyMet(save, date, task)
        if (weeklyBlocked) {
            val item = TaskItemRecord(
                taskId = task.id,
                tier = task.tier,
                zone = task.zone,
                doneAt = nowMillis,
                erosionDelta = 0,
                actual = task.target.coerceAtLeast(1),
                done = true,
                backfilled = backfilled,
                note = "本周目标已完成",
            )
            val updated = existing.copy(
                items = existing.items.filterNot { it.taskId == taskId } + item,
                updatedAt = nowMillis,
            )
            return ToggleResult(upsert(save, recount(updated)), updated, true, "本周目标已完成，本次只记事实。")
        }

        return complete(
            save = save,
            existing = existing,
            task = task,
            date = date,
            nowMillis = nowMillis,
            actual = task.target.coerceAtLeast(1),
            backfilled = backfilled,
        )
    }

    // ============================================================
    // 数量 / 时长
    // ============================================================

    /**
     * 设置数量型任务当日的累计值。
     *
     * 规则：
     * - `actual = 0` 等价于取消记录（侵蚀与基石同样不退回）；
     * - 一旦达到目标，`done` 保持为 true（不做「掉回未完成」），避免反复刷效果；
     * - 未到目标时只落 `actual`，不写侵蚀。
     */
    fun setProgress(
        save: GameSave,
        taskId: String,
        actual: Int,
        nowMillis: Long,
        date: LocalDate,
        backfilled: Boolean = false,
    ): ToggleResult {
        val task = taskOf(save, taskId)
            ?: return ToggleResult(save, emptyRecord(save, date, nowMillis), false, "任务不存在")

        val target = task.target.coerceAtLeast(1)
        val clamped = actual.coerceIn(0, target)
        if (task.kind == TaskKind.BOOLEAN) {
            return toggle(save, taskId, clamped > 0, nowMillis, date, backfilled)
        }

        val existing = recordOf(save, date) ?: emptyRecord(save, date, nowMillis)
        val existingItem = existing.items.firstOrNull { it.taskId == taskId }

        if (clamped == 0 && existingItem == null) return ToggleResult(save, existing, false, null)

        if (clamped == 0) {
            val stripped = existing.copy(
                items = existing.items.filterNot { it.taskId == taskId },
                updatedAt = nowMillis,
            )
            return ToggleResult(upsert(save, recount(stripped)), stripped, true, "已取消记录")
        }

        // 已完成的记录只允许把数字往上补，不允许回退
        if (existingItem?.done == true) {
            if (clamped <= existingItem.actual) return ToggleResult(save, existing, false, null)
            val merged = existingItem.copy(actual = clamped)
            val updated = existing.copy(
                items = existing.items.map { if (it.taskId == taskId) merged else it },
                updatedAt = nowMillis,
            )
            return ToggleResult(upsert(save, recount(updated)), updated, true, null)
        }

        if (clamped < target) {
            val item = TaskItemRecord(
                taskId = task.id,
                tier = task.tier,
                zone = task.zone,
                doneAt = nowMillis,
                erosionDelta = 0,
                actual = clamped,
                done = false,
                backfilled = backfilled,
            )
            val updated = existing.copy(
                items = existing.items.filterNot { it.taskId == taskId } + item,
                updatedAt = nowMillis,
            )
            return ToggleResult(upsert(save, recount(updated)), updated, true, null)
        }

        // 达到目标：此时才写侵蚀 / 基石
        if (weeklyMet(save, date, task)) {
            val item = TaskItemRecord(
                taskId = task.id,
                tier = task.tier,
                zone = task.zone,
                doneAt = nowMillis,
                erosionDelta = 0,
                actual = target,
                done = true,
                backfilled = backfilled,
                note = "本周目标已完成",
            )
            val updated = existing.copy(
                items = existing.items.filterNot { it.taskId == taskId } + item,
                updatedAt = nowMillis,
            )
            return ToggleResult(upsert(save, recount(updated)), updated, true, "本周目标已完成，本次只记事实。")
        }
        return complete(save, existing, task, date, nowMillis, target, backfilled)
    }

    // ============================================================
    // 内部：完成一项任务（写侵蚀 + 基石 + 记录）
    // ============================================================

    private fun complete(
        save: GameSave,
        existing: DailyTaskRecord,
        task: TaskDef,
        date: LocalDate,
        nowMillis: Long,
        actual: Int,
        backfilled: Boolean,
    ): ToggleResult {
        val effectAllowed = effectAllowed(save, existing, task)
        val source = when (task.tier) {
            TaskTier.BASELINE -> DeltaSource.TASK_BASELINE
            TaskTier.ADVANCED -> DeltaSource.TASK_ADVANCED
            TaskTier.CUSTOM -> DeltaSource.TASK_CUSTOM
        }
        val opId = "task:${date}:${task.id}"

        val applied = if (effectAllowed && task.erosionMilli != 0) {
            erosion.apply(
                save = save,
                zoneId = task.zone,
                deltaMilli = task.erosionMilli,
                source = source,
                opId = opId,
                nowMillis = nowMillis,
            )
        } else {
            null
        }
        val appliedOk = applied as? ApplyResult.Applied
        val baseSave = appliedOk?.save ?: save

        val item = TaskItemRecord(
            taskId = task.id,
            tier = task.tier,
            zone = task.zone,
            doneAt = nowMillis,
            erosionDelta = (appliedOk?.effectiveDeltaMilli ?: 0) / 1000,
            actual = actual.coerceAtLeast(1),
            done = true,
            backfilled = backfilled,
        )
        val items = existing.items.filterNot { it.taskId == task.id } + item

        // 基石：与侵蚀完全解耦，只按任务定义发放，且受每日上限约束。
        // v2.0：统一走 StoneLedger，以「逻辑日 + 任务」为稳定键；
        // 取消勾选后再勾、重复提交、杀进程重进都只会发一次（审计 M7）。
        val room = (Balance.STONE_DAILY_CAP - existing.stonesEarned).coerceAtLeast(0)
        val wantStones = if (effectAllowed) task.stones.coerceAtMost(room) else 0
        val grant = StoneLedger.grant(
            save = baseSave,
            opId = StoneLedger.taskOpId(date.toString(), task.id),
            amount = wantStones,
        )
        val gained = grant.granted

        val updated = recount(
            existing.copy(
                items = items,
                stonesEarned = existing.stonesEarned + gained,
                updatedAt = nowMillis,
            ),
        )
        val savedWithRecord = upsert(grant.save, updated)

        val msg = when {
            !effectAllowed -> "已记录。自建任务每天只有前 ${Balance.CUSTOM_TASK_EFFECT_CAP_PER_DAY} 项影响侵蚀。"
            applied == null -> null
            appliedOk == null -> "已记录。该分区处于红灯，打卡不会降低侵蚀。"
            appliedOk.effectiveDeltaMilli == 0 -> "已记录。红灯期间打卡不改变侵蚀数值。"
            else -> null
        }
        return ToggleResult(savedWithRecord, updated, true, msg, appliedOk?.events ?: emptyList(), gained)
    }

    /**
     * 自建任务的效果上限：每天前 N 项（按完成顺序）实际影响侵蚀与基石，其余只记事实。
     * 内置任务不受影响——它们是六个分区固定的防守动作。
     */
    private fun effectAllowed(save: GameSave, existing: DailyTaskRecord, task: TaskDef): Boolean {
        if (task.tier != TaskTier.CUSTOM) return true
        val used = existing.items.count {
            it.tier == TaskTier.CUSTOM && it.done && it.taskId != task.id
        }
        return used < Balance.CUSTOM_TASK_EFFECT_CAP_PER_DAY
    }

    /** 统一重算计数，避免任何一条写路径忘记过滤 done=false */
    private fun recount(record: DailyTaskRecord): DailyTaskRecord {
        val done = record.items.filter { it.done }
        return record.copy(
            baselineDone = done.count { it.tier == TaskTier.BASELINE },
            advancedDone = done.count { it.tier == TaskTier.ADVANCED },
            customDone = done.count { it.tier == TaskTier.CUSTOM },
            backfilledCount = done.count { it.backfilled },
        )
    }

    // ============================================================
    // 其它
    // ============================================================

    fun setScores(
        save: GameSave,
        date: LocalDate,
        energy: Int?,
        stress: Int?,
        nowMillis: Long,
    ): GameSave {
        val existing = recordOf(save, date) ?: emptyRecord(save, date, nowMillis)
        val updated = existing.copy(
            energyScore = energy?.coerceIn(1, 5),
            stressScore = stress?.coerceIn(1, 5),
            updatedAt = nowMillis,
        )
        return upsert(save, updated)
    }

    /** 生成（或补全）某天的空记录，供 UI 展示 */
    fun emptyRecord(save: GameSave, date: LocalDate, nowMillis: Long): DailyTaskRecord = DailyTaskRecord(
        logicalDate = date.toString(),
        mode = modeOf(save, date),
        items = emptyList(),
        baselineRequired = requiredOf(save, date),
        baselineDone = 0,
        advancedDone = 0,
        customDone = 0,
        stonesEarned = 0,
        firstSubmitAt = nowMillis,
        updatedAt = nowMillis,
        settled = false,
    )

    fun upsert(save: GameSave, record: DailyTaskRecord): GameSave {
        val others = save.dailyRecords.filterNot { it.logicalDate == record.logicalDate }
        val list = (others + record).sortedBy { it.logicalDate }
        return save.copy(dailyRecords = list.takeLast(Balance.MAX_DAILY_RECORDS))
    }

    /** 今日达成率（仅基础防守，进阶与自建不影响） */
    fun attainment(save: GameSave, date: LocalDate): Float {
        val record = recordOf(save, date) ?: return 0f
        val required = record.baselineRequired.coerceAtLeast(1)
        return (record.baselineDone.toFloat() / required).coerceIn(0f, 1f)
    }

    // ============================================================
    // 历史补记窗口
    // ============================================================

    /** 只允许补最近 [Balance.BACKFILL_MAX_DAYS] 天，且不能改未来 */
    fun canBackfill(today: LocalDate, date: LocalDate): Boolean {
        if (date.isAfter(today)) return false
        val days = java.time.temporal.ChronoUnit.DAYS.between(date, today)
        return days in 0..Balance.BACKFILL_MAX_DAYS.toLong()
    }

    /** 补记不得改写已经结算过的日子？结算只是漏做惩罚，事实仍可补——但 UI 必须二次确认。 */
    fun isBackfilledByDate(today: LocalDate, date: LocalDate): Boolean = date.isBefore(today)
}