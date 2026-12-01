package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.SaveFactory
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.data.model.ZoneStateMachine
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * 红灯状态机用例集。
 * 核心断言：红灯只能被"现实就医 + 时间"解除，任何打卡/基线行为都无法解除。
 */
class RedLightMachineTest {

    private val engine = ErosionEngine()
    private val machine = RedLightMachine(engine)
    private val now = 1_760_000_000_000L
    private val hour = 3_600_000L

    private fun redSave(
        erosion: Int = 85,
        triggeredAt: Long? = now - 100 * hour,
        ackAt: Long? = null,
        medicalAt: Long? = null,
        followUpDays: Int = 0,
        rounds: Int = 0,
    ): GameSave {
        val base = SaveFactory.newSave("test-red", now)
        return base.copy(
            zones = base.zones.map {
                if (it.zoneId != ZoneId.SLEEP) it
                else it.copy(
                    erosion = erosion,
                    stateSnapshot = ZoneStateMachine.computeWithPrev(erosion, ZoneState.GREEN),
                    redTriggeredAt = triggeredAt,
                    redAckAt = ackAt,
                    medicalConfirmedAt = medicalAt,
                    followUpDays = followUpDays,
                    followUpRounds = rounds,
                )
            }
        )
    }

    @Test
    fun `未确认阅读指引时任务被全局锁定`() {
        val save = redSave()

        assertThat(save.isTaskLocked).isTrue()
        assertThat(machine.pendingAlerts(save)).hasSize(1)
    }

    @Test
    fun `确认阅读后解锁操作但红灯与侵蚀都保留`() {
        val save = redSave()

        val acked = machine.acknowledge(save, ZoneId.SLEEP, now)

        assertThat(acked.zone(ZoneId.SLEEP).redAckAt).isEqualTo(now)
        assertThat(acked.zone(ZoneId.SLEEP).erosion).isEqualTo(85)
        assertThat(acked.zone(ZoneId.SLEEP).state).isEqualTo(ZoneState.RED)
        assertThat(acked.isTaskLocked).isFalse()
    }

    @Test
    fun `确认阅读后打卡依然不能降低侵蚀`() {
        val acked = machine.acknowledge(redSave(), ZoneId.SLEEP, now)

        val r = engine.apply(acked, ZoneId.SLEEP, -2_000, DeltaSource.TASK_BASELINE, "op-after-ack", now)

        val applied = r as ApplyResult.Applied
        assertThat(applied.zone.erosion).isEqualTo(85)
        assertThat(applied.effectiveDeltaMilli).isEqualTo(0)
    }

    @Test
    fun `未就医时不允许解除红灯`() {
        val acked = machine.acknowledge(redSave(), ZoneId.SLEEP, now)

        val r = machine.tryClear(acked, ZoneId.SLEEP, now)

        assertThat(r).isInstanceOf(ApplyResult.Rejected::class.java)
        assertThat((r as ApplyResult.Rejected).reason).isEqualTo(RedLightMachine.REASON_NEED_MEDICAL)
    }

    @Test
    fun `已就医但不足 72 小时不允许解除`() {
        val save = redSave(triggeredAt = now - 10 * hour, ackAt = now - 9 * hour, medicalAt = now - 8 * hour)

        val r = machine.tryClear(save, ZoneId.SLEEP, now)

        assertThat((r as ApplyResult.Rejected).reason).isEqualTo(RedLightMachine.REASON_COOLDOWN)
    }

    @Test
    fun `三条件齐备时解除红灯并定点复位到 79`() {
        val save = redSave(triggeredAt = now - 100 * hour, ackAt = now - 90 * hour, medicalAt = now - 80 * hour)

        val r = machine.tryClear(save, ZoneId.SLEEP, now) as ApplyResult.Applied

        assertThat(r.zone.erosion).isEqualTo(Balance.RED_EXIT_AT)
        assertThat(r.zone.state).isEqualTo(ZoneState.YELLOW)
        assertThat(r.zone.redTriggeredAt).isNull()
        assertThat(r.events.filterIsInstance<EngineEvent.RedCleared>()).hasSize(1)
    }

    @Test
    fun `解除红灯不依赖任何打卡记录`() {
        val save = redSave(triggeredAt = now - 100 * hour, ackAt = now - 90 * hour, medicalAt = now - 80 * hour)

        assertThat(save.dailyRecords).isEmpty()

        val r = machine.tryClear(save, ZoneId.SLEEP, now)

        assertThat(r).isInstanceOf(ApplyResult.Applied::class.java)
    }

    @Test
    fun `未就医时不允许记录医嘱执行`() {
        val r = machine.recordFollowUpDay(redSave(), ZoneId.SLEEP, now)

        assertThat((r as ApplyResult.Rejected).reason).isEqualTo(RedLightMachine.REASON_NEED_MEDICAL)
    }

    @Test
    fun `医嘱执行满七天才折算一次下调`() {
        var save = redSave(medicalAt = now - 80 * hour, ackAt = now - 90 * hour)

        // 前 6 天：只计数，不动侵蚀
        repeat(6) {
            val r = machine.recordFollowUpDay(save, ZoneId.SLEEP, now) as ApplyResult.Applied
            save = r.save
            assertThat(r.effectiveDeltaMilli).isEqualTo(0)
        }
        assertThat(save.zone(ZoneId.SLEEP).followUpDays).isEqualTo(6)
        assertThat(save.zone(ZoneId.SLEEP).erosion).isEqualTo(85)

        // 第 7 天：-5，进入 80（仍红灯）
        val seventh = machine.recordFollowUpDay(save, ZoneId.SLEEP, now) as ApplyResult.Applied
        assertThat(seventh.zone.erosion).isEqualTo(80)
        assertThat(seventh.zone.followUpDays).isEqualTo(0)
        assertThat(seventh.zone.followUpRounds).isEqualTo(1)
        assertThat(seventh.zone.state).isEqualTo(ZoneState.RED)
    }

    @Test
    fun `医嘱执行最多三轮`() {
        val save = redSave(medicalAt = now - 80 * hour, ackAt = now - 90 * hour, followUpDays = 6, rounds = 3)

        val r = machine.recordFollowUpDay(save, ZoneId.SLEEP, now)

        assertThat((r as ApplyResult.Rejected).reason).isEqualTo(RedLightMachine.REASON_MAX_ROUNDS)
    }

    @Test
    fun `非红灯分区调用解除会被拒绝`() {
        val save = redSave(erosion = 50)

        val r = machine.tryClear(save, ZoneId.SLEEP, now)

        assertThat((r as ApplyResult.Rejected).reason).isEqualTo(RedLightMachine.REASON_NOT_RED)
    }
}
