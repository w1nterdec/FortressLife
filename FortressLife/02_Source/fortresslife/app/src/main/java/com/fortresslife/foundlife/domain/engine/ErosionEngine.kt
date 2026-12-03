package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.model.AuditEntry
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.FortressZone
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.data.model.ZoneStateMachine

/** 侵蚀写入结果 */
sealed interface ApplyResult {

    data class Applied(
        val save: GameSave,
        val zone: FortressZone,
        /** 调用方请求的增量（千分之一） */
        val requestedDeltaMilli: Int,
        /** 实际生效的增量；与请求值不同说明被红线策略拦截或钳制 */
        val effectiveDeltaMilli: Int,
        val events: List<EngineEvent>,
    ) : ApplyResult

    data class Rejected(val reason: String) : ApplyResult
}

/** 引擎产出的事件，交给上层决定是否弹窗/写故事集 */
sealed interface EngineEvent {
    data class StateChanged(val zoneId: ZoneId, val from: ZoneState, val to: ZoneState) : EngineEvent
    data class RedTriggered(val zoneId: ZoneId, val erosion: Int) : EngineEvent
    data class RedCleared(val zoneId: ZoneId, val erosion: Int) : EngineEvent
    /** 因红灯锁定导致增量被抑制（用于给用户解释"为什么打卡没减侵蚀"） */
    data class DeltaSuppressed(val zoneId: ZoneId, val source: DeltaSource) : EngineEvent
}

/**
 * 侵蚀引擎 —— 全 App 唯一的侵蚀写入口。
 *
 * 不变量（每一条都有对应单测）：
 * 1. 红灯（RED）状态下，`TASK_BASELINE` / `TASK_ADVANCED` 的增量恒为 0：
 *    打卡永远无法把红灯刷绿。
 * 2. 红灯状态下，事件选择的负向减免归零（正向照常生效）。
 * 3. 红灯状态下，只有 `MONTHLY_REVIEW`（≤ -8）与 `MEDICAL_FOLLOWUP`（≤ -5）能实质下调。
 * 4. 除 `RED_CLAMP` 外，单次变化不超过 -15 / +20，防止一个 bug 直接冲顶。
 * 5. 同一 `opId` 只生效一次（防连点刷分）。
 * 6. 侵蚀恒在 0..100；小数增量通过 `fractionCarry`（0..999）累积，不使用浮点。
 */
class ErosionEngine(
    private val maxAppliedOps: Int = Balance.MAX_APPLIED_OPS,
    private val maxAuditEntries: Int = Balance.MAX_AUDIT_ENTRIES,
    private val stepDownLimit: Int = 15,
    private val stepUpLimit: Int = 20,
) {

    fun apply(
        save: GameSave,
        zoneId: ZoneId,
        deltaMilli: Int,
        source: DeltaSource,
        opId: String,
        nowMillis: Long,
    ): ApplyResult {
        if (opId.isBlank()) return ApplyResult.Rejected(REASON_EMPTY_OP_ID)
        if (opId in save.appliedOps) return ApplyResult.Rejected(REASON_DUPLICATE_OP)

        val zone = save.zones.firstOrNull { it.zoneId == zoneId }
            ?: return ApplyResult.Rejected(REASON_ZONE_NOT_FOUND)

        // 以 erosion 重算状态，不信任落库的 stateSnapshot
        val prevState = ZoneStateMachine.computeWithPrev(zone.erosion, zone.stateSnapshot)

        val effectiveDelta = policyDelta(prevState, source, deltaMilli)

        // ---------- 侵蚀运算（整数 + 进位，禁止浮点）----------
        val carryTotal = zone.fractionCarry + effectiveDelta
        val rawErosion = zone.erosion + Math.floorDiv(carryTotal, 1000)

        val boundedErosion = if (source == DeltaSource.RED_CLAMP) {
            // 红灯解除的定点复位，允许一次跨到 79
            rawErosion.coerceIn(0, 100)
        } else {
            rawErosion
                .coerceIn(zone.erosion - stepDownLimit, zone.erosion + stepUpLimit)
                .coerceIn(0, 100)
        }

        /**
         * 红灯地板：只要还处于 RED，除"定点复位"和"医嘱执行"外，
         * 任何来源都不能把侵蚀压到 80 以下。
         *
         * 目的：堵死"用月度问卷把红灯刷黄"的路径——红灯只能由
         * 「已就医 + 时间 + tryClear」或「已就医 + 医嘱执行满 7 天」两条通道解除。
         */
        val flooredErosion = if (
            prevState == ZoneState.RED &&
            source != DeltaSource.RED_CLAMP &&
            source != DeltaSource.MEDICAL_FOLLOWUP
        ) {
            maxOf(boundedErosion, Balance.RED_AT)
        } else {
            boundedErosion
        }

        // 被步长限制或红灯地板截断时，小数进位必须清零，否则下次会莫名多跳 1 点
        val nextCarry = if (flooredErosion != rawErosion) 0 else Math.floorMod(carryTotal, 1000)

        val newState = ZoneStateMachine.computeWithPrev(flooredErosion, prevState)
        val enteringRed = newState == ZoneState.RED && prevState != ZoneState.RED
        val leavingRed = newState != ZoneState.RED && prevState == ZoneState.RED

        val newZone = zone.copy(
            erosion = flooredErosion,
            fractionCarry = nextCarry,
            stateSnapshot = newState,
            lastChangedAt = nowMillis,
            // 离开红灯时把就医/确认/医嘱执行全部清空，下一次红灯必须重新走流程
            redTriggeredAt = when {
                enteringRed -> nowMillis
                leavingRed -> null
                else -> zone.redTriggeredAt
            },
            redAckAt = if (leavingRed) null else zone.redAckAt,
            medicalConfirmedAt = if (leavingRed) null else zone.medicalConfirmedAt,
            followUpDays = if (leavingRed) 0 else zone.followUpDays,
            // v2.0-P0-06：v1.0 漏了轮次重置，导致第一次红灯用满 3 轮医嘱后，
            // 第二次红灯 recordFollowUpDay 永远返回 MAX_FOLLOW_UP_ROUNDS，
            // 合法的下调通道被永久关闭。
            followUpRounds = if (leavingRed) 0 else zone.followUpRounds,
        )

        val events = mutableListOf<EngineEvent>()
        if (effectiveDelta != deltaMilli) {
            events += EngineEvent.DeltaSuppressed(zoneId, source)
        }
        if (prevState != newState) {
            events += EngineEvent.StateChanged(zoneId, prevState, newState)
            if (newState == ZoneState.RED) events += EngineEvent.RedTriggered(zoneId, flooredErosion)
            if (prevState == ZoneState.RED) events += EngineEvent.RedCleared(zoneId, flooredErosion)
        }

        val newSave = save.copy(
            zones = save.zones.map { if (it.zoneId == zoneId) newZone else it },
            appliedOps = (save.appliedOps + opId).takeLast(maxAppliedOps),
            audit = if (enteringRed) {
                (save.audit + AuditEntry(
                    at = nowMillis,
                    type = "RED_TRIGGER",
                    detail = "$zoneId erosion=$flooredErosion"
                )).takeLast(maxAuditEntries)
            } else {
                save.audit
            }
        )

        return ApplyResult.Applied(
            save = newSave,
            zone = newZone,
            requestedDeltaMilli = deltaMilli,
            effectiveDeltaMilli = effectiveDelta,
            events = events,
        )
    }

    /**
     * 红线策略：红灯期的唯一"打折表"。
     * 新增 [DeltaSource] 时编译器会提示这里需要处理（when 无 else 分支）。
     */
    private fun policyDelta(
        state: ZoneState,
        source: DeltaSource,
        deltaMilli: Int,
    ): Int {
        if (state != ZoneState.RED) return deltaMilli

        return when (source) {
            // 红线第 6 条：打卡不能解除红灯，连 1 点都不行
            DeltaSource.TASK_BASELINE -> 0
            DeltaSource.TASK_ADVANCED -> 0
            // v3.0 自建任务同理：用户可以给自己加任务，但不能给自己开红灯逃生门
            DeltaSource.TASK_CUSTOM -> 0

            // 事件：只允许变差，不允许变好
            DeltaSource.EVENT_CHOICE -> if (deltaMilli < 0) 0 else deltaMilli

            // 红灯期唯一的两条实质下调通道
            DeltaSource.MONTHLY_REVIEW -> deltaMilli.coerceIn(-8_000, 0)
            DeltaSource.MEDICAL_FOLLOWUP -> deltaMilli.coerceIn(-5_000, 0)

            // 记录事实（训练/结算）与状态复位不拦
            DeltaSource.TRAINING_PAIN,
            DeltaSource.TRAINING_REGRESS,
            DeltaSource.DAILY_SETTLEMENT,
            DeltaSource.RED_CLAMP,
            DeltaSource.MIGRATION -> deltaMilli
        }
    }

    companion object {
        const val REASON_EMPTY_OP_ID = "OP_ID_EMPTY"
        const val REASON_DUPLICATE_OP = "OP_DUPLICATE"
        const val REASON_ZONE_NOT_FOUND = "ZONE_NOT_FOUND"
    }
}
