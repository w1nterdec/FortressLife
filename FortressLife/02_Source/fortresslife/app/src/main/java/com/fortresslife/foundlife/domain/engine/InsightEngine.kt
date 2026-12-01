package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 周报 / 趋势引擎（纯函数，可单测）。
 *
 * 只读现有数据：`dailyRecords`、`zones`、`training`、`events`。
 * 不生成「连续天数」「全勤」「完美一周」这类完美主义指标，也不编造缺失的历史：
 * - 没有记录的日子就是空白，不做插值；
 * - 只把**实际记录过**的完成率纳入平均；
 * - 侵蚀变化只汇总任务与事件里真实发生的 `erosionDelta`（结算惩罚没有逐条留痕，
 *   因此不假装它是历史曲线）。
 */
class InsightEngine {

    data class DayPoint(
        val date: String,
        val done: Int,
        val required: Int,
        val recorded: Boolean,
        val backfilled: Boolean,
        /** 还没到的日子：图里留空槽，但不写成「无记录」，也不参与任何统计 */
        val future: Boolean = false,
    ) {
        val rate: Float get() = if (required == 0) 0f else (done.toFloat() / required).coerceIn(0f, 1f)
    }

    data class WeeklyDigest(
        val weekStart: String,
        val weekEnd: String,
        /** 本周有记录的天数（含补记） */
        val recordedDays: Int,
        /** 本周已经过去的天数（含今天），用于「N / M 天」而不是「N / 7」 */
        val elapsedDays: Int,
        /** 只对「有记录的天」求平均；一天都没记时返回 null，不显示 0% */
        val averageRate: Float?,
        /** 本周完成任务项里，当天记录的项数 */
        val sameDayItems: Int,
        /** 本周完成任务项里，事后补记的项数 */
        val backfilledItems: Int,
        val trainingCount: Int,
        val baselineDone: Int,
        val baselineRequired: Int,
        val customDone: Int,
        /** 任务与事件实际造成的侵蚀变化（负数为下降） */
        val impactByZone: Map<ZoneId, Int>,
        /** 本周唯一关注点：当前侵蚀最高的分区 */
        val focusZone: ZoneId?,
        val focusErosion: Int,
        /** 本周周一到周日的条形图数据；未来几天标为 future */
        val days: List<DayPoint>,
        /** 最近 7 天（含今天）的条形图数据 */
        val last7: List<DayPoint>,
    ) {
        val hasAnyRecord: Boolean get() = recordedDays > 0
        val completionPercent: Int? get() = averageRate?.let { Math.round(it * 100) }
    }

    fun weekly(save: GameSave, today: LocalDate): WeeklyDigest {
        val start = weekStart(today)
        val end = start.plusDays(6)
        val elapsed = (ChronoUnit.DAYS.between(start, today).toInt() + 1).coerceIn(1, 7)
        val inWeek = save.dailyRecords.filter {
            it.logicalDate >= start.toString() && it.logicalDate <= end.toString()
        }
        val recorded = inWeek.filter { it.items.isNotEmpty() || it.baselineDone > 0 }
        val rates = recorded.map { it.completionRate }.filter { it > 0f }
        val doneItems = inWeek.flatMap { rec -> rec.items.filter { it.done }.map { rec to it } }
        val backfilled = doneItems.count { (_, item) -> item.backfilled }

        val impact = buildMap {
            doneItems.forEach { (_, item) ->
                put(item.zone, (get(item.zone) ?: 0) + item.erosionDelta)
            }
            save.events
                .filter { it.logicalDate >= start.toString() && it.logicalDate <= end.toString() }
                .forEach { event ->
                    event.deltas.forEach { (zone, delta) ->
                        put(zone, (get(zone) ?: 0) + delta)
                    }
                }
        }

        val focus = save.zones.maxByOrNull { it.erosion }
        val byDate = save.dailyRecords.associateBy { it.logicalDate }

        return WeeklyDigest(
            weekStart = start.toString(),
            weekEnd = end.toString(),
            recordedDays = recorded.size,
            elapsedDays = elapsed,
            averageRate = if (rates.isEmpty()) null else rates.average().toFloat(),
            sameDayItems = doneItems.size - backfilled,
            backfilledItems = backfilled,
            trainingCount = save.training.count {
                it.date >= start.toString() && it.date <= end.toString()
            },
            baselineDone = inWeek.sumOf { it.baselineDone },
            baselineRequired = inWeek.sumOf { it.baselineRequired },
            customDone = inWeek.sumOf { it.customDone },
            impactByZone = impact,
            focusZone = focus?.zoneId,
            focusErosion = focus?.erosion ?: 0,
            days = (0..6).map { offset ->
                val date = start.plusDays(offset.toLong())
                pointOf(date, byDate[date.toString()], today)
            },
            last7 = last7(save, today),
        )
    }

    fun weekStart(today: LocalDate): LocalDate =
        today.minusDays((today.dayOfWeek.value - 1).toLong())

    fun last7(save: GameSave, today: LocalDate): List<DayPoint> {
        val byDate = save.dailyRecords.associateBy { it.logicalDate }
        return (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            pointOf(date, byDate[date.toString()], today)
        }
    }

    private fun pointOf(
        date: LocalDate,
        record: DailyTaskRecord?,
        today: LocalDate,
    ): DayPoint =
        DayPoint(
            date = date.toString(),
            done = record?.baselineDone ?: 0,
            required = record?.baselineRequired ?: 0,
            recorded = record?.items?.isNotEmpty() == true,
            backfilled = (record?.backfilledCount ?: 0) > 0,
            future = date > today,
        )
}