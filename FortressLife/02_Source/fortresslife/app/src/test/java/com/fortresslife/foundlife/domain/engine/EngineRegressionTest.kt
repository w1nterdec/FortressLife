package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentCodec
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.DayMode
import com.fortresslife.foundlife.data.model.EmergencyState
import com.fortresslife.foundlife.data.model.EventRecord
import com.fortresslife.foundlife.data.model.ExerciseSet
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.SaveFactory
import com.fortresslife.foundlife.data.model.StoryEntry
import com.fortresslife.foundlife.data.model.StoryKind
import com.fortresslife.foundlife.data.model.TrainingRecord
import com.fortresslife.foundlife.data.model.TrainingSession
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * v2.0 第一批的引擎层回归集合。
 * 每一条都对应审计报告里一个具体缺陷，在 v1.0 代码上会失败。
 */
class EngineRegressionTest {

    private val bundle by lazy {
        val f = listOf(
            File("src/main/assets/content/content.json"),
            File("app/src/main/assets/content/content.json"),
        ).firstOrNull { it.exists() } ?: error("找不到 content.json")
        ContentCodec.decode(f.readText())
    }

    private val erosion = ErosionEngine()
    private val tasks by lazy { TaskEngine(bundle, erosion) }
    private val levels by lazy { LevelEngine(bundle, tasks) }
    private val settlements by lazy { SettlementEngine(erosion) }
    private val training by lazy { TrainingEngine(bundle, erosion) }
    private val events by lazy { EventEngine(bundle, erosion) }
    private val achievements by lazy { AchievementEngine(bundle) }

    private val now = 1_760_000_000_000L
    private val day = LocalDate.of(2026, 11, 13)
    private val taskId = "baseline.sleep.lights_out"

    private fun save(): GameSave = SaveFactory.newSave("regression", now)

    // ---------------- M7：基石重复发放 ----------------

    @Test
    fun `取消再勾选任务不会重复发放基石`() {
        val first = tasks.toggle(save(), taskId, true, now, day)
        assertThat(first.stonesGained).isEqualTo(3)

        val cancelled = tasks.toggle(first.save, taskId, false, now + 1, day)
        val again = tasks.toggle(cancelled.save, taskId, true, now + 2, day)

        assertThat(again.stonesGained).isEqualTo(0)
        assertThat(again.save.wallet.stones).isEqualTo(first.save.wallet.stones)
        assertThat(again.save.stoneGrants.count { it == "task:$day:$taskId" }).isEqualTo(1)
    }

    @Test
    fun `同一任务连续点击只发一次基石`() {
        val first = tasks.toggle(save(), taskId, true, now, day)
        val second = tasks.toggle(first.save, taskId, true, now + 1, day)

        assertThat(second.changed).isFalse()
        assertThat(second.save.wallet.stones).isEqualTo(first.save.wallet.stones)
    }

    // ---------------- M4：离开红灯重置医嘱轮次 ----------------

    @Test
    fun `红灯解除后医嘱轮次与天数一并归零`() {
        val red = save().let { s ->
            val z = s.zone(ZoneId.SLEEP).copy(
                erosion = 80,
                stateSnapshot = ZoneState.RED,
                redTriggeredAt = now - 100L,
                followUpDays = 4,
                followUpRounds = 3,
            )
            s.copy(zones = s.zones.map { if (it.zoneId == z.zoneId) z else it })
        }
        val applied = erosion.apply(
            save = red,
            zoneId = ZoneId.SLEEP,
            deltaMilli = -10_000,
            source = com.fortresslife.foundlife.data.model.DeltaSource.MEDICAL_FOLLOWUP,
            opId = "followup-exit-test",
            nowMillis = now,
        )

        assertThat(applied).isInstanceOf(ApplyResult.Applied::class.java)
        val zone = (applied as ApplyResult.Applied).save.zone(ZoneId.SLEEP)
        assertThat(zone.followUpDays).isEqualTo(0)
        assertThat(zone.followUpRounds).isEqualTo(0)
    }

    // ---------------- M2：历史达成率不被事后应急模式篡改 ----------------

    @Test
    fun `buildCycles使用当日落库快照而非当前应急开关`() {
        val record = DailyTaskRecord(
            logicalDate = day.toString(),
            mode = DayMode.NORMAL,
            baselineRequired = 6,
            baselineDone = 2,
            firstSubmitAt = now,
            updatedAt = now,
        )
        val before = save().copy(dailyRecords = listOf(record))
        assertThat(levels.buildCycles(before, day, day).single().required).isEqualTo(6)

        val after = before.copy(emergency = EmergencyState(manualOn = true))
        val tally = levels.buildCycles(after, day, day).single()

        assertThat(tally.required).isEqualTo(6)
        assertThat(tally.mode).isEqualTo(DayMode.NORMAL)
    }

    @Test
    fun `结算使用历史日的模式快照`() {
        val record = DailyTaskRecord(
            logicalDate = day.minusDays(2).toString(),
            mode = DayMode.NORMAL,
            baselineRequired = 6,
            baselineDone = 0,
            firstSubmitAt = now,
            updatedAt = now,
        )
        val s = save().copy(
            dailyRecords = listOf(record),
            emergency = EmergencyState(manualOn = true),
            clock = save().clock.copy(lastSettledDate = day.minusDays(3).toString()),
        )

        val result = settlements.settle(s, day, now)

        // 单日惩罚是 +0.3（小数进位），整数侵蚀不一定立刻变；
        // 用「是否写入了当天的结算 opId」判断是否按漏做结算，最稳定。
        assertThat(result.save.appliedOps.any { it.startsWith("settle:2026-11-11") }).isTrue()
    }

    // ---------------- M8：训练容量不再被组数平方 ----------------

    @Test
    fun `训练容量按真实volume比较不被组数平方放大`() {
        fun rec(date: String, sets: Int, load: Float) = TrainingRecord(
            id = "training-$date",
            date = date,
            session = TrainingSession.A,
            exercises = listOf(ExerciseSet("squat", sets = sets, reps = 8, loadKg = load)),
            createdAt = now,
        )
        // 真实容量：前两次 3200，后两次 2880（比值 0.9，未达下滑判定线）
        // v1.0 因为再乘一次 sets，会把后两次算成 8640 / 12800 = 0.675 而误判退步
        val s = save().copy(
            training = listOf(
                rec("2026-11-10", 4, 100f),
                rec("2026-11-11", 4, 100f),
                rec("2026-11-12", 3, 120f),
                rec("2026-11-13", 3, 120f),
            )
        )

        assertThat(training.detectRegression(s)).isEmpty()
    }

    // ---------------- L3：锐痛按逻辑日去重 ----------------

    @Test
    fun `同一天反复记录关节锐痛不会无限累加侵蚀`() {
        val first = training.submit(
            save = save(), date = day, session = TrainingSession.A,
            exercises = emptyList(), sharpPain = true, painLocation = "膝",
            painScale = 6, durationMin = null, note = null, now = now,
        )
        val second = training.submit(
            save = first.save, date = day, session = TrainingSession.A,
            exercises = emptyList(), sharpPain = true, painLocation = "膝",
            painScale = 6, durationMin = null, note = null, now = now + 1,
        )

        assertThat(second.save.zone(ZoneId.STRENGTH).erosion)
            .isEqualTo(first.save.zone(ZoneId.STRENGTH).erosion)
    }

    // ---------------- M10：事件模板按各自 minGapDays 冷却 ----------------

    @Test
    fun `事件冷却按模板各自的minGapDays生效`() {
        val recent = EventRecord(
            eventId = "e1",
            templateId = "event.exam_night",   // minGapDays = 3
            occurredAt = now - 5 * 86_400_000L,
            logicalDate = day.minusDays(5).toString(),
            chosenOptionId = "a",
        )
        val s = save().copy(
            events = listOf(recent),
            dailyRecords = listOf(
                DailyTaskRecord(
                    logicalDate = day.minusDays(5).toString(),
                    mode = DayMode.NORMAL,
                    baselineRequired = 6,
                    baselineDone = 6,
                    firstSubmitAt = now,
                    updatedAt = now,
                )
            ),
        )

        val ids = events.eligibleTemplates(s, day).map { it.id }

        // 5 天前出现过，超过它自己的 3 天冷却 → 重新可选（v1.0 会统一按 21 天排除）
        assertThat(ids).contains("event.exam_night")
    }

    // ---------------- M3：确定性事件种子 ----------------

    @Test
    fun `同一存档同一天的事件抽取结果可复现`() {
        val s = save().copy(
            zones = save().zones.map {
                it.copy(erosion = 85, stateSnapshot = ZoneState.RED)
            }
        )
        val outcomes = (1..20).map { events.maybeSpawn(s, now + it).spawned?.templateId }

        // v1.0 用 Random.Default，20 次会掷出多个不同结果；v2.0 恒定
        assertThat(outcomes.distinct().size).isEqualTo(1)
    }

    // ---------------- M5：故事集上限 ----------------

    @Test
    fun `故事集不会无限增长`() {
        val many = (1..500).map { i ->
            StoryEntry(
                id = "story.$i",
                kind = StoryKind.EVENT_SUMMARY,
                refId = "$i",
                title = "t$i",
                body = "b",
                createdAt = now,
            )
        }
        val s = save().copy(stories = many, achievements = emptyList())

        val result = achievements.evaluate(s, now)

        assertThat(result.save.stories.size).isAtMost(Balance.MAX_STORIES)
    }
}
