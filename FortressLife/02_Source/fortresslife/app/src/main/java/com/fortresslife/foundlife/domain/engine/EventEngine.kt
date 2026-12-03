package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.EventDef
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.EventRecord
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.LogicalDay
import com.fortresslife.foundlife.data.model.PendingEvent
import com.fortresslife.foundlife.data.model.StoryEntry
import com.fortresslife.foundlife.data.model.StoryKind
import com.fortresslife.foundlife.data.model.ZoneState
import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random

/**
 * 抉择事件引擎（纯本地）。
 *
 * 触发算法：
 *   1. 已有未处理事件 → 不生成（避免堆积）
 *   2. 当日已触发 ≥2 次 → 不生成
 *   3. 距上次事件 < 8 小时 → 不生成
 *   4. 概率 = 0.35 + 0.10 × 黄灯数 + 0.20 × 红灯数，上限 0.85
 *   5. 模板权重 = 基础权重 × 分区状态系数（红灯 ×2，黄灯 ×1.5）
 *   6. 最近 minGapDays 内出现过的模板排除
 *
 * 种子 = saveId:logicalDate，同一天杀进程重进不会重抽（但概率判定本身是幂等的：
 * 已生成的事件会落库在 pendingEvents 里，重启后直接复用）。
 */
class EventEngine(
    private val content: ContentBundle,
    private val erosion: ErosionEngine,
) {

    data class SpawnResult(val save: GameSave, val spawned: PendingEvent?)

    data class ChoiceResult(
        val save: GameSave,
        val optionLabel: String,
        val resultText: String,
        val manualAnchor: String,
    )

    fun maybeSpawn(save: GameSave, now: Long, random: Random? = null): SpawnResult {
        if (save.pendingEvents.isNotEmpty()) return SpawnResult(save, null)

        val today = LogicalDay.of(now)
        // v2.0-P0-10：默认改用「saveId + 逻辑日」派生的确定性随机源。
        // v1.0 用 Random.Default，且 seedKey 只写不读：概率未命中时不落库，
        // 用户重进 App 就能反复重掷骰子，直到刷出想要的事件。
        // 传入 random 仅供单元测试注入，生产路径始终可复现。
        val rng = random ?: Random("${save.saveId}:$today".hashCode())
        val todayEvents = save.events.count { it.logicalDate == today.toString() }
        if (todayEvents >= Balance.EVENT_MAX_PER_DAY) return SpawnResult(save, null)

        val lastAt = maxOfOrNull(
            save.events.maxOfOrNull { it.occurredAt } ?: 0L,
            save.pendingEvents.maxOfOrNull { it.rolledAt } ?: 0L,
        )
        if (lastAt > 0 && now - lastAt < Balance.EVENT_MIN_GAP_MS) return SpawnResult(save, null)

        val yellow = save.zones.count { it.state == ZoneState.YELLOW }
        val red = save.zones.count { it.state == ZoneState.RED }
        val probability = (0.35 + 0.10 * yellow + 0.20 * red).coerceAtMost(0.85)
        if (rng.nextDouble() > probability) return SpawnResult(save, null)

        val candidates = eligibleTemplates(save, today)
        if (candidates.isEmpty()) return SpawnResult(save, null)

        val weighted = candidates.map { def ->
            val zone = save.zones.firstOrNull { it.zoneId == def.zone }
            val factor = when (zone?.state) {
                ZoneState.RED -> 2.0
                ZoneState.YELLOW -> 1.5
                else -> 1.0
            }
            def to factor
        }
        val total = weighted.sumOf { it.second }
        var roll = rng.nextDouble() * total
        val picked = weighted.firstOrNull { (_, w) ->
            roll -= w
            roll <= 0
        }?.first ?: weighted.last().first

        val pending = PendingEvent(
            pendingId = UUID.randomUUID().toString(),
            templateId = picked.id,
            rolledAt = now,
            seedKey = "${save.saveId}:$today:${picked.id}",
            expiresAt = now + 24L * 60 * 60 * 1000,
        )
        return SpawnResult(
            save = save.copy(pendingEvents = save.pendingEvents + pending),
            spawned = pending,
        )
    }

    /** 当前可选的模板（public 便于单测逐条验证 minGapDays 冷却） */
    fun eligibleTemplates(save: GameSave, today: LocalDate): List<EventDef> {
        // v2.0-P0-11：v1.0 把所有模板统一按 21 天冷却，content.json 里
        // 逐条配置的 minGapDays（3/4/5/6/7/10/12/14）是死字段。现在按各自配置生效。
        val byTemplate = save.events.groupBy { it.templateId }
        val hadTraining = save.training.isNotEmpty()
        val lastRecordGap = save.dailyRecords
            .mapNotNull { runCatching { LocalDate.parse(it.logicalDate) }.getOrNull() }
            .maxOrNull()
            ?.let { java.time.temporal.ChronoUnit.DAYS.between(it, today) } ?: 0L

        return content.events.filter { def ->
            val gap = def.minGapDays.coerceAtLeast(1)
            val from = today.minusDays(gap.toLong()).toString()
            if (byTemplate[def.id].orEmpty().any { it.logicalDate >= from }) return@filter false
            if (def.tags.contains("training") && !hadTraining) return@filter false
            if (def.tags.contains("comeback") && lastRecordGap < 5) return@filter false
            if (def.tags.contains("comeback") && save.dailyRecords.isEmpty()) return@filter false
            true
        }
    }

    fun choose(
        save: GameSave,
        pendingId: String,
        optionId: String,
        now: Long,
    ): ChoiceResult? {
        val pending = save.pendingEvents.firstOrNull { it.pendingId == pendingId } ?: return null
        val def = content.event(pending.templateId) ?: return null
        val option = def.options.firstOrNull { it.id == optionId } ?: return null

        var working = save
        option.deltaMap().forEach { (zoneId, points) ->
            val result = erosion.apply(
                save = working,
                zoneId = zoneId,
                deltaMilli = points * 1000,
                source = DeltaSource.EVENT_CHOICE,
                opId = "event:$pendingId:$zoneId",
                nowMillis = now,
            )
            if (result is ApplyResult.Applied) working = result.save
        }

        val record = EventRecord(
            eventId = UUID.randomUUID().toString(),
            templateId = def.id,
            occurredAt = now,
            logicalDate = LogicalDay.of(now).toString(),
            chosenOptionId = option.id,
            deltas = option.deltaMap(),
            contextTags = def.tags,
        )

        val story = StoryEntry(
            id = "story.event.${record.eventId}",
            kind = StoryKind.EVENT_SUMMARY,
            refId = def.id,
            title = def.title,
            body = "${option.label}\n\n${option.resultText}",
            createdAt = now,
        )

        return ChoiceResult(
            save = working.copy(
                events = (working.events + record).takeLast(400),
                pendingEvents = working.pendingEvents.filterNot { it.pendingId == pendingId },
                stories = (if (working.stories.any { it.id == story.id }) working.stories else working.stories + story)
                    .takeLast(Balance.MAX_STORIES),
            ),
            optionLabel = option.label,
            resultText = option.resultText,
            manualAnchor = option.manualAnchor,
        )
    }

    fun dismiss(save: GameSave, pendingId: String): GameSave =
        save.copy(pendingEvents = save.pendingEvents.filterNot { it.pendingId == pendingId })

    fun activeEvent(save: GameSave): Pair<PendingEvent, EventDef>? {
        val pending = save.pendingEvents.firstOrNull() ?: return null
        val def = content.event(pending.templateId) ?: return null
        return pending to def
    }
}

private fun maxOfOrNull(a: Long, b: Long): Long = maxOf(a, b)
