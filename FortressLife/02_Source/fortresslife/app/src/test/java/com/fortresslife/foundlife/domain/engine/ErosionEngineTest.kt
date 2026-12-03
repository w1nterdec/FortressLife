package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.SaveFactory
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.data.model.ZoneStateMachine
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * 侵蚀引擎用例集，重点覆盖红线：
 * - 红灯期打卡增量为 0（第 6 条）
 * - 红灯期事件负向减免归零
 * - 红灯地板：任何来源都不能把侵蚀压到 80 以下
 */
class ErosionEngineTest {

    private val engine = ErosionEngine()
    private val now = 1_760_000_000_000L

    private fun saveWith(zoneId: ZoneId, erosion: Int, redTriggeredAt: Long? = null): GameSave {
        val base = SaveFactory.newSave("test-save", now)
        return base.copy(
            zones = base.zones.map {
                if (it.zoneId != zoneId) it
                else it.copy(
                    erosion = erosion,
                    stateSnapshot = ZoneStateMachine.computeWithPrev(erosion, ZoneState.GREEN),
                    redTriggeredAt = redTriggeredAt,
                )
            }
        )
    }

    private fun applied(result: ApplyResult): ApplyResult.Applied {
        assertThat(result).isInstanceOf(ApplyResult.Applied::class.java)
        return result as ApplyResult.Applied
    }

    // ---------------- 绿灯正常路径 ----------------

    @Test
    fun `绿灯下基础任务降低侵蚀`() {
        val save = saveWith(ZoneId.SLEEP, 30)

        val r = applied(engine.apply(save, ZoneId.SLEEP, -2_000, DeltaSource.TASK_BASELINE, "op-1", now))

        assertThat(r.zone.erosion).isEqualTo(28)
        assertThat(r.zone.state).isEqualTo(ZoneState.GREEN)
        assertThat(r.effectiveDeltaMilli).isEqualTo(-2_000)
    }

    @Test
    fun `侵蚀不会低于 0`() {
        var save = saveWith(ZoneId.SLEEP, 3)
        repeat(5) { i ->
            save = applied(
                engine.apply(save, ZoneId.SLEEP, -2_000, DeltaSource.TASK_BASELINE, "op-low-$i", now)
            ).save
        }
        assertThat(save.zone(ZoneId.SLEEP).erosion).isEqualTo(0)
    }

    @Test
    fun `单次涨幅被限制在 20 点以内`() {
        val save = saveWith(ZoneId.STRENGTH, 50)

        val r = applied(engine.apply(save, ZoneId.STRENGTH, 50_000, DeltaSource.TRAINING_PAIN, "op-pain", now))

        assertThat(r.zone.erosion).isEqualTo(70)
    }

    @Test
    fun `侵蚀上限恒为 100`() {
        val save = saveWith(ZoneId.STRENGTH, 95)

        val r = applied(engine.apply(save, ZoneId.STRENGTH, 20_000, DeltaSource.TRAINING_PAIN, "op-pain-2", now))

        assertThat(r.zone.erosion).isEqualTo(100)
    }

    @Test
    fun `小数增量通过进位累积`() {
        var save = saveWith(ZoneId.MIND, 10)
        repeat(4) { i ->
            save = applied(
                engine.apply(save, ZoneId.MIND, 300, DeltaSource.DAILY_SETTLEMENT, "op-drift-$i", now)
            ).save
        }
        // 0.3 × 4 = 1.2 -> 侵蚀 +1，余 0.2
        assertThat(save.zone(ZoneId.MIND).erosion).isEqualTo(11)
    }

    @Test
    fun `同一个 opId 只生效一次`() {
        val save = saveWith(ZoneId.SLEEP, 50)
        val first = applied(engine.apply(save, ZoneId.SLEEP, -2_000, DeltaSource.TASK_BASELINE, "op-dup", now))

        val second = engine.apply(first.save, ZoneId.SLEEP, -2_000, DeltaSource.TASK_BASELINE, "op-dup", now)

        assertThat(second).isInstanceOf(ApplyResult.Rejected::class.java)
        assertThat((second as ApplyResult.Rejected).reason).isEqualTo(ErosionEngine.REASON_DUPLICATE_OP)
        assertThat(first.save.zone(ZoneId.SLEEP).erosion).isEqualTo(48)
    }

    // ---------------- 红灯触发 ----------------

    @Test
    fun `侵蚀达到 80 触发红灯事件`() {
        val save = saveWith(ZoneId.STRENGTH, 79)

        val r = applied(engine.apply(save, ZoneId.STRENGTH, 2_000, DeltaSource.TRAINING_REGRESS, "op-red", now))

        assertThat(r.zone.erosion).isEqualTo(81)
        assertThat(r.zone.state).isEqualTo(ZoneState.RED)
        assertThat(r.zone.redTriggeredAt).isEqualTo(now)
        assertThat(r.events.filterIsInstance<EngineEvent.RedTriggered>()).hasSize(1)
        assertThat(r.save.audit.map { it.type }).contains("RED_TRIGGER")
    }

    // ---------------- 红线：红灯期行为 ----------------

    @Test
    fun `红灯期基础任务打卡不产生任何侵蚀变化`() {
        val save = saveWith(ZoneId.SLEEP, 85, redTriggeredAt = now - 1_000)

        val r = applied(engine.apply(save, ZoneId.SLEEP, -2_000, DeltaSource.TASK_BASELINE, "op-locked", now))

        assertThat(r.zone.erosion).isEqualTo(85)
        assertThat(r.effectiveDeltaMilli).isEqualTo(0)
        assertThat(r.events.filterIsInstance<EngineEvent.DeltaSuppressed>()).hasSize(1)
        assertThat(r.zone.state).isEqualTo(ZoneState.RED)
    }

    @Test
    fun `红灯期进阶演练同样为零`() {
        val save = saveWith(ZoneId.SLEEP, 85, redTriggeredAt = now - 1_000)

        val r = applied(engine.apply(save, ZoneId.SLEEP, -1_500, DeltaSource.TASK_ADVANCED, "op-adv", now))

        assertThat(r.zone.erosion).isEqualTo(85)
        assertThat(r.effectiveDeltaMilli).isEqualTo(0)
    }

    @Test
    fun `红灯期事件负向减免归零`() {
        val save = saveWith(ZoneId.MIND, 85, redTriggeredAt = now - 1_000)

        val r = applied(engine.apply(save, ZoneId.MIND, -3_000, DeltaSource.EVENT_CHOICE, "op-ev", now))

        assertThat(r.zone.erosion).isEqualTo(85)
        assertThat(r.effectiveDeltaMilli).isEqualTo(0)
    }

    @Test
    fun `红灯期事件正向照常生效`() {
        val save = saveWith(ZoneId.MIND, 85, redTriggeredAt = now - 1_000)

        val r = applied(engine.apply(save, ZoneId.MIND, 3_000, DeltaSource.EVENT_CHOICE, "op-ev-bad", now))

        assertThat(r.zone.erosion).isEqualTo(88)
    }

    @Test
    fun `红灯期月度检修不能把侵蚀压到阈值以下`() {
        val save = saveWith(ZoneId.SLEEP, 85, redTriggeredAt = now - 1_000)

        val r = applied(engine.apply(save, ZoneId.SLEEP, -8_000, DeltaSource.MONTHLY_REVIEW, "op-review", now))

        assertThat(r.zone.erosion).isEqualTo(80)          // 地板 80，红灯不消失
        assertThat(r.zone.state).isEqualTo(ZoneState.RED)
    }

    @Test
    fun `红灯期医嘱执行可以下调到阈值以下并解除红灯`() {
        val save = saveWith(ZoneId.SLEEP, 85, redTriggeredAt = now - 1_000)

        val r = applied(engine.apply(save, ZoneId.SLEEP, -5_000, DeltaSource.MEDICAL_FOLLOWUP, "op-follow", now))

        assertThat(r.zone.erosion).isEqualTo(80)   // 85 - 5 = 80，仍为红灯
        assertThat(r.zone.state).isEqualTo(ZoneState.RED)

        val r2 = applied(engine.apply(r.save, ZoneId.SLEEP, -5_000, DeltaSource.MEDICAL_FOLLOWUP, "op-follow-2", now))
        assertThat(r2.zone.erosion).isEqualTo(75)
        assertThat(r2.zone.state).isEqualTo(ZoneState.YELLOW)
        assertThat(r2.events.filterIsInstance<EngineEvent.RedCleared>()).hasSize(1)
        assertThat(r2.zone.redTriggeredAt).isNull()
    }

    @Test
    fun `红灯解除后 ack 与就医记录被清空`() {
        val base = saveWith(ZoneId.SLEEP, 85, redTriggeredAt = now - 100_000)
        val withAck = base.copy(
            zones = base.zones.map {
                if (it.zoneId == ZoneId.SLEEP) it.copy(redAckAt = now - 90_000, medicalConfirmedAt = now - 80_000) else it
            }
        )

        val r = applied(engine.apply(withAck, ZoneId.SLEEP, -5_000, DeltaSource.MEDICAL_FOLLOWUP, "op-clear", now))
        val r2 = applied(engine.apply(r.save, ZoneId.SLEEP, -5_000, DeltaSource.MEDICAL_FOLLOWUP, "op-clear-2", now))

        assertThat(r2.zone.erosion).isEqualTo(75)
        assertThat(r2.zone.redAckAt).isNull()
        assertThat(r2.zone.medicalConfirmedAt).isNull()
    }
}
