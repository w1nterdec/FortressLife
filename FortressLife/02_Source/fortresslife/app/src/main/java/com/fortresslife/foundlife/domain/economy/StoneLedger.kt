package com.fortresslife.foundlife.domain.economy

import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.GameSave

/**
 * 基石发放账本（v2.0 新增）。
 *
 * 解决的问题（v1.0 审计 M6 / M7）：
 * - 打卡「取消勾选 → 再勾选」时，侵蚀被 opId 挡住了，基石却照发第二次；
 * - 月度检修每次提交都用随机 reportId，重复填问卷可以无限 +20/+30 基石；
 * - 钱包写入分散在 TaskEngine（算）、ReviewEngine（写）、GameViewModel（写）三处，
 *   没有任何统一账本，新增发放点极易漏掉幂等。
 *
 * 现在**所有**基石发放都必须经过 [grant]，以稳定 opId 为唯一键：
 * 同一个 opId 永远只发一次，与调用次数、进程是否重启无关。
 *
 * 红线保持：本文件只碰 wallet 与 stoneGrants，**不 import 任何侵蚀相关类型**；
 * 基石仍然只能购买外观，没有任何改变侵蚀的路径。
 */
object StoneLedger {

    data class GrantResult(
        val save: GameSave,
        /** 本次实际发放的基石数；重复请求为 0 */
        val granted: Int,
        val duplicate: Boolean = false,
    )

    /**
     * 发放基石。
     *
     * @param opId 稳定且可复现的业务键，例如 `task:2026-11-13:baseline.sleep.lights_out`
     *             或 `report:MONTHLY:2026-11-13`。禁止使用随机 UUID。
     */
    fun grant(save: GameSave, opId: String, amount: Int): GrantResult {
        if (opId.isBlank() || amount <= 0) return GrantResult(save, 0)
        if (opId in save.stoneGrants) return GrantResult(save, 0, duplicate = true)

        val updated = save.copy(
            wallet = save.wallet.copy(
                stones = save.wallet.stones + amount,
                lifetimeEarned = save.wallet.lifetimeEarned + amount,
            ),
            stoneGrants = (save.stoneGrants + opId).takeLast(Balance.MAX_STONE_GRANTS),
        )
        return GrantResult(updated, amount)
    }

    fun hasGranted(save: GameSave, opId: String): Boolean = opId in save.stoneGrants

    /** 打卡发放键：按逻辑日 + 任务，取消再勾仍是同一个键 */
    fun taskOpId(date: String, taskId: String): String = "task:$date:$taskId"

    /** 报告发放键：按类型 + 周期结束日，同一天重复提交不再重复发放 */
    fun reportOpId(kind: String, periodEnd: String): String = "report:$kind:$periodEnd"

    /**
     * 为 v1 老存档推导「已经发过」的键，供 schema v1→v2 迁移回填。
     *
     * 依据：v1 的每日记录里有 items（每个任务发过一次基石），
     * 报告列表里每份报告发过一次基石。不重算金额，只重建幂等基线，
     * 保证迁移后用户既不会凭空多拿、也不会重复拿。
     */
    fun legacyGrantIds(save: GameSave): List<String> = buildList {
        save.dailyRecords.forEach { record ->
            record.items.forEach { item ->
                add(taskOpId(record.logicalDate, item.taskId))
            }
        }
        save.reports.forEach { report ->
            add(reportOpId(report.kind.name, report.periodEnd))
        }
    }.distinct()
}
