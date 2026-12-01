package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.FortressZone
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneStateMachine

/**
 * 红灯状态机（业务侧入口）。
 *
 * 红灯的完整生命周期：
 *
 *   侵蚀 ≥ 80
 *      ↓ 引擎产出 RedTriggered
 *   弹「寻求外部医师援助」全屏窗（任务全部锁定）
 *      ↓ 用户滚到底 + 点「我已阅读并确认」
 *   [acknowledge] → 写 redAckAt，**红灯仍在，侵蚀不变**，仅解锁操作
 *      ↓ 用户现实中去就医
 *   [confirmMedical] → 写 medicalConfirmedAt
 *      ↓ 72h 后 + 侵蚀被正规来源降到 < 80
 *   [tryClear] → RED_CLAMP 到 79 → 变黄灯，清空 ack/medical
 *
 * 关键约束：`tryClear` 不读任何"打卡/基石/道具"数据，只读就医确认与时间。
 */
class RedLightMachine(private val engine: ErosionEngine) {

    /** 用户阅读完就医指引并确认：解锁操作，但红灯不消失 */
    fun acknowledge(save: GameSave, zoneId: ZoneId, nowMillis: Long): GameSave {
        val zone = save.zones.firstOrNull { it.zoneId == zoneId } ?: return save
        if (zone.erosion < Balance.RED_AT) return save   // 非红灯，无可确认
        if (zone.redAckAt != null) return save           // 幂等
        return save.withZone(zone.copy(redAckAt = nowMillis, lastChangedAt = nowMillis))
    }

    /** 用户现实中去过医院：记录回执。必须先读过指引 */
    fun confirmMedical(save: GameSave, zoneId: ZoneId, nowMillis: Long): GameSave {
        val zone = save.zones.firstOrNull { it.zoneId == zoneId } ?: return save
        if (zone.erosion < Balance.RED_AT) return save
        if (zone.redAckAt == null) return save           // 未读指引不允许直接点"已就医"
        if (zone.medicalConfirmedAt != null) return save // 幂等
        return save.withZone(zone.copy(medicalConfirmedAt = nowMillis, lastChangedAt = nowMillis))
    }

    /**
     * 记录一天"医嘱执行"。
     * 连续/累计 7 天折算一次 -5 侵蚀，最多 3 轮（合计 -15），
     * 这是红灯期除月度检修外唯一的下调通道，且与游戏内任务无关。
     */
    fun recordFollowUpDay(save: GameSave, zoneId: ZoneId, nowMillis: Long): ApplyResult {
        val zone = save.zones.firstOrNull { it.zoneId == zoneId }
            ?: return ApplyResult.Rejected(ErosionEngine.REASON_ZONE_NOT_FOUND)
        if (zone.medicalConfirmedAt == null) {
            return ApplyResult.Rejected(REASON_NEED_MEDICAL)
        }
        if (zone.followUpRounds >= MAX_FOLLOW_UP_ROUNDS) {
            return ApplyResult.Rejected(REASON_MAX_ROUNDS)
        }

        val days = zone.followUpDays + 1
        if (days < DAYS_PER_ROUND) {
            val updated = save.withZone(
                zone.copy(followUpDays = days, lastChangedAt = nowMillis)
            )
            return ApplyResult.Applied(
                save = updated,
                zone = updated.zone(zoneId),
                requestedDeltaMilli = 0,
                effectiveDeltaMilli = 0,
                events = emptyList(),
            )
        }

        // 满 7 天：轮次 +1，走引擎下调（仍然受"只能 -5"的红线策略约束）
        val withRound = save.withZone(
            zone.copy(followUpDays = 0, followUpRounds = zone.followUpRounds + 1)
        )
        return engine.apply(
            save = withRound,
            zoneId = zoneId,
            deltaMilli = FOLLOW_UP_DELTA_MILLI,
            source = DeltaSource.MEDICAL_FOLLOWUP,
            opId = "followup:$zoneId:${zone.followUpRounds + 1}",
            nowMillis = nowMillis,
        )
    }

    /** 查询红灯能否解除（供 UI 显示倒计时/缺哪一步） */
    fun evaluate(save: GameSave, zoneId: ZoneId, nowMillis: Long): ZoneStateMachine.ClearRedCheck {
        val zone = save.zones.firstOrNull { it.zoneId == zoneId }
            ?: return ZoneStateMachine.ClearRedCheck.NotRed
        return ZoneStateMachine.canClearRed(zone, nowMillis)
    }

    /**
     * 尝试解除红灯。
     * 三条件（均已就医 / 距触发 ≥ 72h / 侵蚀 < 80 可复位）缺一不可；
     * 注意：侵蚀 ≥ 80 时这里只会做 RED_CLAMP 定点复位，不会"清零"。
     */
    fun tryClear(save: GameSave, zoneId: ZoneId, nowMillis: Long): ApplyResult {
        val zone = save.zones.firstOrNull { it.zoneId == zoneId }
            ?: return ApplyResult.Rejected(ErosionEngine.REASON_ZONE_NOT_FOUND)

        when (ZoneStateMachine.canClearRed(zone, nowMillis)) {
            is ZoneStateMachine.ClearRedCheck.Allowed -> Unit
            is ZoneStateMachine.ClearRedCheck.NotRed -> return ApplyResult.Rejected(REASON_NOT_RED)
            is ZoneStateMachine.ClearRedCheck.NoTriggerTimestamp ->
                return ApplyResult.Rejected(REASON_NO_TRIGGER_TS)
            is ZoneStateMachine.ClearRedCheck.Cooldown ->
                return ApplyResult.Rejected(REASON_COOLDOWN)
            is ZoneStateMachine.ClearRedCheck.NeedMedicalConfirm ->
                return ApplyResult.Rejected(REASON_NEED_MEDICAL)
        }

        val deltaMilli = (Balance.RED_EXIT_AT - zone.erosion) * 1000
        return engine.apply(
            save = save,
            zoneId = zoneId,
            deltaMilli = deltaMilli,
            source = DeltaSource.RED_CLAMP,
            opId = "redclamp:$zoneId:${zone.redTriggeredAt}:$nowMillis",
            nowMillis = nowMillis,
        )
    }

    /** 仍处于红灯、且用户尚未阅读指引的分区（决定是否全屏阻断） */
    fun pendingAlerts(save: GameSave): List<FortressZone> =
        save.zones.filter { it.erosion >= Balance.RED_AT && it.redAckAt == null }

    private fun GameSave.withZone(zone: FortressZone): GameSave =
        copy(zones = zones.map { if (it.zoneId == zone.zoneId) zone else it })

    companion object {
        const val DAYS_PER_ROUND = 7
        const val MAX_FOLLOW_UP_ROUNDS = 3
        const val FOLLOW_UP_DELTA_MILLI = -5_000

        const val REASON_NOT_RED = "NOT_RED"
        const val REASON_NO_TRIGGER_TS = "NO_TRIGGER_TIMESTAMP"
        const val REASON_COOLDOWN = "COOLDOWN_72H"
        const val REASON_NEED_MEDICAL = "NEED_MEDICAL_CONFIRM"
        const val REASON_MAX_ROUNDS = "MAX_FOLLOW_UP_ROUNDS"
    }
}
