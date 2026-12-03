package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.CycleTally
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.LevelEra
import com.fortresslife.foundlife.data.model.LevelProgress
import com.fortresslife.foundlife.data.model.LevelStatus
import com.fortresslife.foundlife.data.model.MaintenanceState
import com.fortresslife.foundlife.data.model.QuarterRecord
import com.fortresslife.foundlife.data.model.StoryEntry
import com.fortresslife.foundlife.data.model.StoryKind
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 主线关卡引擎。
 *
 * 规则（与产品硬性要求一致）：
 * 1. 每关 14 个真实日历日，跟随设备日期自动推进，**不提供任何快进接口**。
 * 2. 达成率 = Σmin(当日基础防守完成数, 当日应完成数) / Σ当日应完成数。
 *    应急日的应完成数是 2，正常日是 6，所以分母天然适配应急模式。
 * 3. 进阶演练**从不进入分子或分母**。
 * 4. 阈值 80%。未达标进入 7 天补时，补时结束仍未达标则重开一个 14 天周期，
 *    不扣基石、不清零侵蚀、不显示"失败"——避免焦虑叙事。
 */
class LevelEngine(
    private val content: ContentBundle,
    private val taskEngine: TaskEngine,
) {

    sealed interface LevelEvent {
        data class Passed(val levelId: Int, val name: String) : LevelEvent
        data class EnteredGrace(val levelId: Int, val until: String) : LevelEvent
        data class Restarted(val levelId: Int) : LevelEvent
        data object EraChanged : LevelEvent
    }

    data class RefreshResult(
        val save: GameSave,
        val events: List<LevelEvent> = emptyList(),
    )

    fun currentLevel(save: GameSave): LevelProgress? {
        val active = save.levels.levels.firstOrNull {
            it.status == LevelStatus.ACTIVE || it.status == LevelStatus.GRACE
        }
        return active ?: save.levels.levels.firstOrNull { it.levelId == save.levels.currentLevelId }
    }

    fun refresh(save: GameSave, today: LocalDate, now: Long): RefreshResult {
        if (save.levels.era == LevelEra.MAINTENANCE) return RefreshResult(save)

        val index = save.levels.levels.indexOfFirst {
            it.status == LevelStatus.ACTIVE || it.status == LevelStatus.GRACE
        }
        if (index < 0) return RefreshResult(save)

        val level = save.levels.levels[index]
        val end = runCatching { LocalDate.parse(level.endDate) }.getOrNull()
            ?: return RefreshResult(save)

        // v2.0-P0-07：startDate 同样要做解析保护，坏存档不能让 App 启动即崩
        val start = runCatching { LocalDate.parse(level.startDate) }.getOrNull()
            ?: return RefreshResult(save)
        val cycles = buildCycles(save, start, minOf(today, end))
        var updated = level.copy(cycles = cycles)
        val events = mutableListOf<LevelEvent>()
        val stories = mutableListOf<StoryEntry>()
        var era = save.levels.era
        var maintenance = save.levels.maintenance
        var nextLevelId = save.levels.currentLevelId
        var levels = save.levels.levels.toMutableList()

        if (today.isAfter(end)) {
            when {
                updated.attainment >= Balance.LEVEL_PASS_RATE -> {
                    updated = updated.copy(
                        status = LevelStatus.PASSED,
                        passedAt = now,
                        narrativeSeen = true,
                    )
                    levels[index] = updated
                    events += LevelEvent.Passed(updated.levelId, content.level(updated.levelId)?.name ?: "第${updated.levelId}关")

                    content.level(updated.levelId)?.let { def ->
                        stories += StoryEntry(
                            id = "story.level.${def.id}",
                            kind = StoryKind.LEVEL_PASS,
                            refId = def.id.toString(),
                            title = def.name,
                            body = def.passNarrative,
                            createdAt = now,
                        )
                    }

                    if (updated.levelId >= Balance.TOTAL_LEVELS) {
                        era = LevelEra.MAINTENANCE
                        maintenance = MaintenanceState(
                            startedAt = today.toString(),
                            quarters = listOf(
                                QuarterRecord(
                                    index = 1,
                                    startDate = today.toString(),
                                    endDate = today.plusDays(89).toString(),
                                    required = 0,
                                    done = 0,
                                )
                            )
                        )
                        events += LevelEvent.EraChanged
                    } else {
                        val next = levels.firstOrNull { it.levelId == updated.levelId + 1 }
                        if (next != null) {
                            val i = levels.indexOf(next)
                            levels[i] = next.copy(
                                status = LevelStatus.ACTIVE,
                                startDate = today.toString(),
                                endDate = today.plusDays((Balance.LEVEL_DAYS - 1).toLong()).toString(),
                                cycles = emptyList(),
                                graceDaysUsed = 0,
                            )
                            nextLevelId = next.levelId
                        }
                    }
                }

                level.status == LevelStatus.ACTIVE -> {
                    updated = updated.copy(
                        status = LevelStatus.GRACE,
                        endDate = end.plusDays(Balance.GRACE_DAYS.toLong()).toString(),
                        graceDaysUsed = Balance.GRACE_DAYS,
                    )
                    levels[index] = updated
                    events += LevelEvent.EnteredGrace(updated.levelId, updated.endDate)
                }

                else -> {
                    // 补时结束仍未达标：重开周期，不惩罚
                    updated = updated.copy(
                        status = LevelStatus.ACTIVE,
                        startDate = today.toString(),
                        endDate = today.plusDays((Balance.LEVEL_DAYS - 1).toLong()).toString(),
                        cycles = emptyList(),
                        graceDaysUsed = 0,
                        passedAt = null,
                    )
                    levels[index] = updated
                    events += LevelEvent.Restarted(updated.levelId)
                }
            }
        } else {
            levels[index] = updated
        }

        val nextSave = save.copy(
            levels = save.levels.copy(
                era = era,
                currentLevelId = nextLevelId,
                levels = levels,
                maintenance = maintenance,
            ),
            stories = mergeStories(save.stories, stories),
        )
        return RefreshResult(nextSave, events)
    }

    /** 从打卡记录重建周期数据（幂等，随便算多少次结果一致） */
    fun buildCycles(save: GameSave, start: LocalDate, until: LocalDate): List<CycleTally> {
        val days = ChronoUnit.DAYS.between(start, until)
        if (days < 0) return emptyList()
        // 单周期最多 21 天，避免损坏存档里出现过大的区间
        val capped = minOf(days, 20L).toInt()
        return (0..capped).map { offset ->
            val date = start.plusDays(offset.toLong())
            val record = save.dailyRecords.firstOrNull { it.logicalDate == date.toString() }
            // v2.0-P0-07：历史日的分母必须取当天落库的快照，而不是「当前」的应急模式。
            // v1.0 用 taskEngine.requiredOf(save, date) 追溯重算，事后打开应急模式
            // 就能把 2/6 改成 2/2 = 100%，无需改系统时间即可刷通关。
            val required = record?.baselineRequired?.takeIf { it > 0 }
                ?: taskEngine.requiredOf(save, date)
            val mode = record?.mode ?: taskEngine.modeOf(save, date)
            val done = (record?.baselineDone ?: 0).coerceIn(0, required)
            CycleTally(
                date = date.toString(),
                mode = mode,
                required = required,
                done = done,
            )
        }
    }

    private fun mergeStories(existing: List<StoryEntry>, added: List<StoryEntry>): List<StoryEntry> {
        if (added.isEmpty()) return existing
        val ids = existing.map { it.id }.toSet()
        return (existing + added.filterNot { it.id in ids }).takeLast(Balance.MAX_STORIES)
    }
}
