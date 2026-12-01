package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DayMode
import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 每日结算：只处理"已经过去的、没有达标的"日子。
 *
 * 反内卷设计：
 * 1. 单日每分区最多 +0.3，一次最多补算 14 天（上限 +4.2），不会因为一个月没打开直接红。
 * 2. 应急模式期间不惩罚——降低标准是正当策略，不是偷懒。
 * 3. 只结算今天之前，今天还没打卡不会被提前扣。
 * 4. 所有结算写入 opId，重复调用不会重复扣。
 */
class SettlementEngine(private val erosion: ErosionEngine) {

    data class Result(
        val save: GameSave,
        val settledDays: Int,
        val message: String? = null,
    )

    fun settle(save: GameSave, today: LocalDate, now: Long): Result {
        // 从未结算过：把"昨天"视为已结算，今天不结算今天（当天还没过完）
        val last = save.clock.lastSettledDate?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        } ?: today.minusDays(1)

        val from = last.plusDays(1)
        val to = today.minusDays(1)
        if (from.isAfter(to)) {
            val marker = if (last.isAfter(to)) last else to
            return Result(save.copy(clock = save.clock.copy(lastSettledDate = marker.toString())), 0)
        }

        val span = ChronoUnit.DAYS.between(from, to).toInt()
        val start = if (span > 14) to.minusDays(13) else from

        var working = save
        var settled = 0
        var cursor = start
        while (!cursor.isAfter(to)) {
            val date = cursor
            val record = working.dailyRecords.firstOrNull { it.logicalDate == date.toString() }
            // v2.0-P0-07：历史日以当天落库的 mode / baselineRequired 为准，
            // 不追溯套用「当前」应急开关，否则事后开启应急即可抹掉历史漏做惩罚。
            val emergency = record?.let { it.mode == DayMode.EMERGENCY }
                ?: working.emergency.isOn(date)
            val required = record?.baselineRequired?.takeIf { it > 0 }
                ?: if (emergency) Balance.BASELINE_REQUIRED_EMERGENCY else Balance.BASELINE_REQUIRED_NORMAL
            val done = record?.baselineDone ?: 0
            val passed = emergency || done.toFloat() / required >= Balance.SETTLEMENT_PASS_RATE

            if (!passed) {
                ZoneId.entries.forEach { zone ->
                    val applied = erosion.apply(
                        save = working,
                        zoneId = zone,
                        deltaMilli = 300,
                        source = DeltaSource.DAILY_SETTLEMENT,
                        opId = "settle:$date:$zone",
                        nowMillis = now,
                    )
                    if (applied is ApplyResult.Applied) working = applied.save
                }
            }
            if (record != null && !record.settled) {
                working = working.copy(
                    dailyRecords = working.dailyRecords.map {
                        if (it.logicalDate == date.toString()) it.copy(settled = true) else it
                    }
                )
            }
            settled++
            cursor = cursor.plusDays(1)
        }

        working = working.copy(
            clock = working.clock.copy(lastSettledDate = to.toString())
        )
        val message = if (settled > 0) {
            "已结算 $settled 天。没有记录的日子会让侵蚀缓慢上涨，但不会让堡垒直接崩塌。"
        } else null
        return Result(working, settled, message)
    }
}
