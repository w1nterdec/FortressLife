package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentCodec
import com.fortresslife.foundlife.data.content.TaskDef
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.SaveFactory
import com.fortresslife.foundlife.data.model.TaskKind
import com.fortresslife.foundlife.data.model.TaskSchedule
import com.fortresslife.foundlife.data.model.TaskSource
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * v3.0 自定义任务 / 数量型 / 周频次 / 历史补记的引擎回归。
 *
 * 重点守住四件事：
 * 1. 自建任务不能稀释基础防守，也不能绕过红灯；
 * 2. 每天最多 3 项自建任务影响侵蚀，防止「加任务刷下降」；
 * 3. 数量型任务只看 done=true，半程记录不算完成；
 * 4. 补记只写事实标记，额外的侵蚀效果与当天记录完全同一套规则。
 */
class TaskEngineCustomTest {

    private val bundle by lazy {
        val file = listOf(
            File("src/main/assets/content/content.json"),
            File("app/src/main/assets/content/content.json"),
        ).firstOrNull { it.exists() } ?: error("找不到 content.json")
        ContentCodec.decode(file.readText())
    }

    private val engine by lazy { TaskEngine(bundle, ErosionEngine()) }
    private val now = 1_760_000_000_000L
    private val day: LocalDate = LocalDate.of(2026, 11, 13)

    private fun custom(
        id: String,
        zone: ZoneId = ZoneId.SLEEP,
        kind: TaskKind = TaskKind.BOOLEAN,
        target: Int = 1,
        schedule: TaskSchedule = TaskSchedule.DAILY,
        weeklyTarget: Int = 1,
        weekdays: List<Int> = emptyList(),
    ) = TaskDef(
        id = id,
        tier = TaskTier.CUSTOM,
        zone = zone,
        title = id,
        kind = kind,
        target = target,
        unit = if (kind == TaskKind.DURATION) "分钟" else "次",
        schedule = schedule,
        weeklyTarget = weeklyTarget,
        weekdays = weekdays,
        source = TaskSource.USER,
        erosionMilli = -Balance.CUSTOM_TASK_EROSION_MILLI,
        stones = Balance.CUSTOM_TASK_STONES,
        createdAt = now,
    )

    private fun save(vararg tasks: TaskDef): GameSave =
        SaveFactory.newSave("custom", now).copy(customTasks = tasks.toList())

    @Test
    fun `自建任务不进入基础防守也不影响达标`() {
        val s = save(custom("custom.a"))
        val required = engine.requiredOf(s, day)
        val result = engine.toggle(s, "custom.a", true, now, day)

        assertThat(result.record.baselineRequired).isEqualTo(required)
        assertThat(result.record.baselineDone).isEqualTo(0)
        assertThat(result.record.customDone).isEqualTo(1)
        assertThat(engine.attainment(result.save, day)).isEqualTo(0f)
    }

    @Test
    fun `自建任务完成后发放固定效果`() {
        val result = engine.toggle(save(custom("custom.a")), "custom.a", true, now, day)

        val item = result.record.items.single()
        assertThat(item.tier).isEqualTo(TaskTier.CUSTOM)
        assertThat(item.erosionDelta).isEqualTo(-1)
        assertThat(result.stonesGained).isEqualTo(1)
        assertThat(result.save.zone(ZoneId.SLEEP).erosion)
            .isEqualTo(10 - 1)
    }

    @Test
    fun `每天只有前三项自建任务影响侵蚀`() {
        var s = save(
            custom("custom.a", ZoneId.SLEEP),
            custom("custom.b", ZoneId.STRENGTH),
            custom("custom.c", ZoneId.NUTRITION),
            custom("custom.d", ZoneId.SURFACE),
        )
        listOf("custom.a", "custom.b", "custom.c", "custom.d").forEach { id ->
            s = engine.toggle(s, id, true, now, day).save
        }

        val record = engine.recordOf(s, day)!!
        assertThat(record.customDone).isEqualTo(4)
        val deltas = record.items.associate { it.taskId to it.erosionDelta }
        assertThat(deltas["custom.d"]).isEqualTo(0)
        // 前三条各 -1，第四条只记事实
        assertThat(record.items.count { it.erosionDelta == -1 }).isEqualTo(3)
    }

    @Test
    fun `红灯期自建任务不改变侵蚀`() {
        val red = save(custom("custom.a")).let {
            val z = it.zone(ZoneId.SLEEP).copy(erosion = 80, stateSnapshot = ZoneState.RED, redTriggeredAt = now - 1000)
            it.copy(zones = it.zones.map { zone -> if (zone.zoneId == ZoneId.SLEEP) z else zone })
        }
        val result = engine.toggle(red, "custom.a", true, now, day)

        assertThat(result.save.zone(ZoneId.SLEEP).erosion).isEqualTo(80)
        assertThat(result.record.items.single().erosionDelta).isEqualTo(0)
    }

    @Test
    fun `数量型任务半程只记进度不给效果`() {
        val s = save(custom("custom.water", kind = TaskKind.COUNT, target = 4))
        val half = engine.setProgress(s, "custom.water", 2, now, day)

        val item = half.record.items.single()
        assertThat(item.actual).isEqualTo(2)
        assertThat(item.done).isFalse()
        assertThat(item.erosionDelta).isEqualTo(0)
        assertThat(half.record.customDone).isEqualTo(0)
        assertThat(half.stonesGained).isEqualTo(0)
        assertThat(half.save.zone(ZoneId.SLEEP).erosion).isEqualTo(10)

        val full = engine.setProgress(half.save, "custom.water", 4, now + 1, day)
        assertThat(full.record.items.single().done).isTrue()
        assertThat(full.record.customDone).isEqualTo(1)
        assertThat(full.save.zone(ZoneId.SLEEP).erosion).isEqualTo(9)
    }

    @Test
    fun `数量型任务完成后不会因为下调数字而退回`() {
        val s = save(custom("custom.water", kind = TaskKind.DURATION, target = 20))
        val full = engine.setProgress(s, "custom.water", 20, now, day)
        val lower = engine.setProgress(full.save, "custom.water", 5, now + 1, day)

        assertThat(lower.record.items.single().actual).isEqualTo(20)
        assertThat(lower.record.items.single().done).isTrue()
        assertThat(lower.changed).isFalse()
    }

    @Test
    fun `周频次任务达到目标后多记不重复生效`() {
        val task = custom("custom.run", schedule = TaskSchedule.WEEKLY_N, weeklyTarget = 2)
        var s = save(task)

        s = engine.toggle(s, "custom.run", true, now, day).save
        s = engine.toggle(s, "custom.run", true, now, day.plusDays(1)).save
        assertThat(engine.weeklyDone(s, day, "custom.run")).isEqualTo(2)

        val third = engine.toggle(s, "custom.run", true, now, day.plusDays(2))
        assertThat(third.record.items.last().erosionDelta).isEqualTo(0)
        // 只记事实，不给第三份效果
        assertThat(third.save.zones.sumOf { it.erosion }).isEqualTo(s.zones.sumOf { it.erosion })
    }

    @Test
    fun `指定星期的任务只在该星期出现`() {
        val task = custom("custom.gym", schedule = TaskSchedule.WEEKDAYS, weekdays = listOf(1, 4))
        val s = save(task)

        // 2026-11-13 是周五
        assertThat(engine.tasksForDay(s, LocalDate.of(2026, 11, 13)).map { it.id })
            .doesNotContain("custom.gym")
        assertThat(engine.tasksForDay(s, LocalDate.of(2026, 11, 16)).map { it.id })
            .contains("custom.gym")
    }

    @Test
    fun `归档后不再出现在当天列表但历史记录保留`() {
        val s = save(custom("custom.a"))
        val done = engine.toggle(s, "custom.a", true, now, day).save
        val archived = done.copy(customTasks = done.customTasks.map { it.copy(archived = true) })

        assertThat(engine.tasksForDay(archived, day).map { it.id }).doesNotContain("custom.a")
        assertThat(engine.recordOf(archived, day)!!.items.map { it.taskId }).contains("custom.a")
        assertThat(engine.archivedCustomTasks(archived).map { it.id }).contains("custom.a")
    }

    @Test
    fun `补记会打上标记且不影响基础防守计数规则`() {
        val result = engine.toggle(
            save = save(),
            taskId = "baseline.sleep.lights_out",
            done = true,
            nowMillis = now,
            date = day.minusDays(2),
            backfilled = true,
        )

        assertThat(result.record.backfilledCount).isEqualTo(1)
        assertThat(result.record.items.single().backfilled).isTrue()
        assertThat(result.record.baselineDone).isEqualTo(1)
    }

    @Test
    fun `补记窗口限制为最近七天且不能改未来`() {
        assertThat(engine.canBackfill(day, day)).isTrue()
        assertThat(engine.canBackfill(day, day.minusDays(Balance.BACKFILL_MAX_DAYS.toLong()))).isTrue()
        assertThat(engine.canBackfill(day, day.minusDays(Balance.BACKFILL_MAX_DAYS + 1L))).isFalse()
        assertThat(engine.canBackfill(day, day.plusDays(1))).isFalse()
    }
}