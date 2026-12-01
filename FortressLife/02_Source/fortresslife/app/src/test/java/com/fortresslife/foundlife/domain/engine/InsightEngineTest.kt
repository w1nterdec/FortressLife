package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.DayMode
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.SaveFactory
import com.fortresslife.foundlife.data.model.TaskItemRecord
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.data.model.TrainingRecord
import com.fortresslife.foundlife.data.model.TrainingSession
import com.fortresslife.foundlife.data.model.ZoneId
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/** v3.0 周报与趋势的纯函数回归：只读已有记录，不插值、不制造完美主义指标。 */
class InsightEngineTest {

    private val engine = InsightEngine()
    private val now = 1_760_000_000_000L
    private val today: LocalDate = LocalDate.of(2026, 11, 13) // 周五

    private fun record(
        date: LocalDate,
        done: Int,
        required: Int = 6,
        backfilled: Int = 0,
    ) = DailyTaskRecord(
        logicalDate = date.toString(),
        mode = DayMode.NORMAL,
        items = (0 until done).map { index ->
            TaskItemRecord(
                taskId = "baseline.$index",
                tier = TaskTier.BASELINE,
                zone = ZoneId.SLEEP,
                doneAt = now,
                erosionDelta = -1,
                backfilled = index < backfilled,
            )
        },
        baselineRequired = required,
        baselineDone = done,
        backfilledCount = backfilled,
        firstSubmitAt = now,
        updatedAt = now,
    )

    private fun save(records: List<DailyTaskRecord>): GameSave =
        SaveFactory.newSave("insight", now).copy(dailyRecords = records)

    @Test
    fun `没有记录时平均完成率为空而不是零`() {
        val digest = engine.weekly(save(emptyList()), today)

        assertThat(digest.recordedDays).isEqualTo(0)
        assertThat(digest.averageRate).isNull()
        assertThat(digest.hasAnyRecord).isFalse()
        // 周五时本周已过 5 天
        assertThat(digest.elapsedDays).isEqualTo(5)
    }

    @Test
    fun `只对有记录的天求平均`() {
        val digest = engine.weekly(
            save(
                listOf(
                    record(today.minusDays(1), done = 6),
                    record(today, done = 3),
                )
            ),
            today,
        )

        assertThat(digest.recordedDays).isEqualTo(2)
        assertThat(digest.averageRate).isEqualTo(0.75f)
    }

    @Test
    fun `周报区分当天记录与补记`() {
        val digest = engine.weekly(
            save(
                listOf(
                    record(today.minusDays(2), done = 4, backfilled = 2),
                    record(today, done = 5),
                )
            ),
            today,
        )

        assertThat(digest.sameDayItems).isEqualTo(7)
        assertThat(digest.backfilledItems).isEqualTo(2)
    }

    @Test
    fun `训练次数只统计本周`() {
        val save = save(listOf(record(today, done = 1))).copy(
            training = listOf(
                TrainingRecord(
                    id = "t1",
                    date = today.toString(),
                    session = TrainingSession.A,
                    createdAt = now,
                ),
                TrainingRecord(
                    id = "t2",
                    date = today.minusDays(20).toString(),
                    session = TrainingSession.B,
                    createdAt = now,
                ),
            )
        )
        val digest = engine.weekly(save, today)

        assertThat(digest.trainingCount).isEqualTo(1)
    }

    @Test
    fun `本周图从周一到周日且未来日子只留空槽`() {
        val digest = engine.weekly(save(listOf(record(today, done = 5))), today)

        assertThat(digest.days).hasSize(7)
        assertThat(digest.days.first().date).isEqualTo("2026-11-09") // 周一
        assertThat(digest.days.last().date).isEqualTo("2026-11-15") // 周日
        assertThat(digest.days.count { it.future }).isEqualTo(2) // 周六、周日
        assertThat(digest.days.last().recorded).isFalse()
    }

    @Test
    fun `最近七天固定返回七天且未来不计算`() {
        val points = engine.last7(save(listOf(record(today, done = 6))), today)

        assertThat(points).hasSize(7)
        assertThat(points.last().date).isEqualTo(today.toString())
        assertThat(points.last().rate).isEqualTo(1f)
        assertThat(points.first().date).isEqualTo(today.minusDays(6).toString())
    }

    @Test
    fun `关注点是当前侵蚀最高的分区`() {
        val base = SaveFactory.newSave("focus", now)
        val raised = base.copy(
            zones = base.zones.map {
                if (it.zoneId == ZoneId.POSTURE) it.copy(erosion = 66) else it
            }
        )
        val digest = engine.weekly(raised, today)

        assertThat(digest.focusZone).isEqualTo(ZoneId.POSTURE)
        assertThat(digest.focusErosion).isEqualTo(66)
    }
}