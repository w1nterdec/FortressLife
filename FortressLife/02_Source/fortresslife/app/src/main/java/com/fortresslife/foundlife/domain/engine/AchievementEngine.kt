package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.AchievementRecord
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.LevelEra
import com.fortresslife.foundlife.data.model.StoryEntry
import com.fortresslife.foundlife.data.model.StoryKind
import java.time.LocalDate
import java.time.temporal.WeekFields

/**
 * 成就判定。
 *
 * 红线：这里**不存在** streak（连续天数）类型的条件。
 * 所有成就都奖励"坚持过、回来过、如实记录过"，不奖励"从未失误"。
 */
class AchievementEngine(private val content: ContentBundle) {

    data class Evaluation(
        val save: GameSave,
        val newlyUnlocked: List<AchievementRecord> = emptyList(),
    )

    fun evaluate(save: GameSave, now: Long): Evaluation {
        val unlocked = mutableListOf<AchievementRecord>()
        val stories = mutableListOf<StoryEntry>()

        val existing = save.achievements.associateBy { it.achievementId }
        val allIds = content.achievements.map { it.id }
        val records = allIds.map { id ->
            existing[id] ?: AchievementRecord(id, null, false)
        }.toMutableList()

        // v2.0：入参改为「条件枚举」，由 AchievementConditions 统一映射。
        // 静态红线测试直接校验该常量集，杜绝「改了引擎判定但 JSON 没跟上」的脱钩。
        fun unlock(condition: String) {
            val id = AchievementConditions.achievementId(condition) ?: return
            val index = records.indexOfFirst { it.achievementId == id }
            if (index < 0) return
            val rec = records[index]
            if (rec.unlockedAt != null) return
            val def = content.achievement(id) ?: return
            val updated = rec.copy(unlockedAt = now, seen = false)
            records[index] = updated
            unlocked += updated
            stories += StoryEntry(
                id = "story.ach.$id",
                kind = StoryKind.ACHIEVEMENT,
                refId = id,
                title = def.name,
                body = def.narrative,
                createdAt = now,
            )
        }

        val c = AchievementConditions
        if (save.dailyRecords.any { it.items.isNotEmpty() }) unlock(c.FIRST_TASK)
        if (hasComeback(save)) unlock(c.COMEBACK_7D)
        if (save.emergency.manualOn || save.emergency.periods.isNotEmpty()) unlock(c.USE_EMERGENCY)
        if (save.audit.any { it.type == "RED_CLEARED" }) unlock(c.RED_CLEARED)
        if (save.training.any { it.sharpPain }) unlock(c.RECORD_SHARP_PAIN)
        if (save.reports.isNotEmpty()) unlock(c.FIRST_REVIEW)
        if (save.audit.any { it.type == "ADOPT_ONE" }) unlock(c.ONE_SUGGESTION_ONLY)
        if (weeksRecorded(save) >= 10) unlock(c.TEN_WEEKS_RECORDED)
        if (strengthImproved(save)) unlock(c.STRENGTH_PR_UP)
        if (save.stories.size >= 5) unlock(c.STORY_5)
        if (save.levels.era == LevelEra.MAINTENANCE) unlock(c.ENTER_MAINTENANCE)
        if (save.skins.unlocked.size > 1) unlock(c.UNLOCK_SKIN)

        if (unlocked.isEmpty() && records.size == save.achievements.size) {
            return Evaluation(save)
        }

        val mergedStories = (save.stories + stories.filterNot { s -> save.stories.any { it.id == s.id } })
            .takeLast(Balance.MAX_STORIES)
        val withNarratives = mergedStories

        return Evaluation(
            save = save.copy(achievements = records, stories = withNarratives),
            newlyUnlocked = unlocked,
        )
    }

    fun markSeen(save: GameSave, achievementId: String): GameSave =
        save.copy(
            achievements = save.achievements.map {
                if (it.achievementId == achievementId) it.copy(seen = true) else it
            }
        )

    private fun hasComeback(save: GameSave): Boolean {
        val dates = save.dailyRecords
            .filter { it.items.isNotEmpty() }
            .mapNotNull { runCatching { LocalDate.parse(it.logicalDate) }.getOrNull() }
            .distinct()
            .sorted()
        if (dates.size < 2) return false
        return dates.zipWithNext().any { (a, b) -> java.time.temporal.ChronoUnit.DAYS.between(a, b) >= 7 }
    }

    private fun weeksRecorded(save: GameSave): Int {
        val wf = WeekFields.ISO
        return save.dailyRecords
            .mapNotNull { runCatching { LocalDate.parse(it.logicalDate) }.getOrNull() }
            .map { it.get(wf.weekBasedYear()) to it.get(wf.weekOfWeekBasedYear()) }
            .distinct()
            .size
    }

    private fun strengthImproved(save: GameSave): Boolean {
        if (save.training.size < 2) return false
        val byExercise = save.training
            .sortedBy { it.date }
            .flatMap { rec -> rec.exercises.map { rec.date to it } }
            .groupBy { it.second.exerciseId }
        return byExercise.values.any { list ->
            if (list.size < 2) return@any false
            // v2.0-P0-09：volume 已含 sets，不再重复相乘
            val first = list.first().second.volume
            val last = list.last().second.volume
            last > first * 1.05f && last > 0f
        }
    }
}
