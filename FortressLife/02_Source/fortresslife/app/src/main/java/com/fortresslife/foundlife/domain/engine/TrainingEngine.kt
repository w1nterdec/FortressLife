package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.ExerciseCatalog
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.StoryEntry
import com.fortresslife.foundlife.data.model.StoryKind
import com.fortresslife.foundlife.data.model.TrainingRecord
import com.fortresslife.foundlife.data.model.TrainingSession
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 肌力训练副本。
 *
 * 三条业务规则：
 * 1. 关节锐痛 → 立即显著抬升肌力库房侵蚀（+9），高概率直接触发红灯；
 *    同时解锁"如实记录"成就。绝不因为"用户勾了痛"而降低难度。
 * 2. 同一动作连续两周表现下滑（最近两次容量 < 前两次 90%）→ 黄灯提示，+3。
 * 3. 训练容量只用于纵向对比，不对外展示绝对值，避免攀比。
 */
class TrainingEngine(
    private val content: ContentBundle,
    private val erosion: ErosionEngine,
) {

    data class SubmitResult(
        val save: GameSave,
        val message: String,
        val redRisk: Boolean,
        val regressionZones: List<String> = emptyList(),
    )

    fun submit(
        save: GameSave,
        date: LocalDate,
        session: TrainingSession,
        exercises: List<com.fortresslife.foundlife.data.model.ExerciseSet>,
        sharpPain: Boolean,
        painLocation: String?,
        painScale: Int?,
        durationMin: Int?,
        note: String?,
        now: Long,
    ): SubmitResult {
        val record = TrainingRecord(
            id = "training-" + now,
            date = date.toString(),
            session = session,
            exercises = exercises,
            sharpPain = sharpPain,
            painLocation = painLocation,
            painScale = painScale,
            durationMin = durationMin,
            note = note,
            createdAt = now,
        )
        var working = save.copy(training = (save.training + record).takeLast(400))
        val messages = mutableListOf<String>()
        var redRisk = false

        if (sharpPain) {
            val applied = erosion.apply(
                save = working,
                zoneId = com.fortresslife.foundlife.data.model.ZoneId.STRENGTH,
                deltaMilli = 9_000,
                source = DeltaSource.TRAINING_PAIN,
                // v2.0-P0-08：按逻辑日去重。v1.0 用基于 now 的随机 record.id 做键，
                // 反复勾「关节锐痛」可以无限 +9 侵蚀把分区刷到红灯。
                opId = "pain:$date",
                nowMillis = now,
            )
            if (applied is ApplyResult.Applied) {
                working = applied.save
                redRisk = working.zone(com.fortresslife.foundlife.data.model.ZoneId.STRENGTH).erosion >= 80
            }
            messages += "已记录关节锐痛。这不是「练到位」，请停止该动作并评估。"
        }

        val regressions = detectRegression(working)
        for (exerciseId in regressions) {
            val weekKey = "${date}:${exerciseId}"
            val applied = erosion.apply(
                save = working,
                zoneId = com.fortresslife.foundlife.data.model.ZoneId.STRENGTH,
                deltaMilli = 3_000,
                source = DeltaSource.TRAINING_REGRESS,
                opId = "regress:$weekKey",
                nowMillis = now,
            )
            if (applied is ApplyResult.Applied) working = applied.save
        }
        if (regressions.isNotEmpty()) {
            messages += "检测到 ${regressions.size} 个动作连续两周下滑，肌力库房已转黄灯提示：先减量，优先睡眠与进食。"
        }
        if (messages.isEmpty()) messages += "训练已记录。"

        val story = StoryEntry(
            id = "story.training.${record.id}",
            kind = StoryKind.EVENT_SUMMARY,
            refId = record.id,
            title = if (sharpPain) "一次诚实的记录" else "训练记录 · ${date}",
            body = if (sharpPain) {
                "你在 ${painLocation ?: "关节"} 记录了锐痛，程度 ${painScale ?: "-"}/10。\n\n记录疼痛不是软弱，是让问题被看见。"
            } else {
                "完成了 ${exercises.size} 个动作，共 ${exercises.sumOf { it.sets }} 组。"
            },
            createdAt = now,
        )
        working = working.copy(
            stories = (if (working.stories.any { it.id == story.id }) working.stories else working.stories + story)
                .takeLast(Balance.MAX_STORIES)
        )

        return SubmitResult(working, messages.joinToString(" "), redRisk, regressions)
    }

    /**
     * 连续两周下滑：把同一动作的记录按时间分组，比较"最近两次"与"之前两次"的平均容量。
     * 只有在最近一次记录距今 ≤ 14 天时才判定，避免拿几个月前的数据报警。
     */
    fun detectRegression(save: GameSave): List<String> {
        val byExercise = mutableMapOf<String, MutableList<Pair<LocalDate, Float>>>()
        save.training.sortedBy { it.date }.forEach { rec ->
            val date = runCatching { LocalDate.parse(rec.date) }.getOrNull() ?: return@forEach
            rec.exercises.groupBy { it.exerciseId }.forEach { (exId, sets) ->
                // v2.0-P0-09：ExerciseSet.volume 已含 sets，v1.0 又乘一次导致组数被平方，
                // 用户把 3 组改成 4 组时容量被放大成 1.78 倍，趋势判定失真。
                val volume = sets.sumOf { it.volume.toDouble() }.toFloat()
                if (volume > 0f) {
                    byExercise.getOrPut(exId) { mutableListOf() } += date to volume
                }
            }
        }
        val newest = save.training.maxOfOrNull { it.date }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return emptyList()

        return byExercise.mapNotNull { (exId, points) ->
            if (points.size < 4) return@mapNotNull null
            val sorted = points.sortedBy { it.first }
            val lastDate = sorted.last().first
            if (ChronoUnit.DAYS.between(lastDate, newest) > 14) return@mapNotNull null
            val recent = sorted.takeLast(2).map { it.second }.average()
            val previous = sorted.dropLast(2).takeLast(2).map { it.second }.average()
            if (previous > 0 && recent < previous * 0.9) exId else null
        }
    }

    /** 供 UI 展示 A/B 课表 */
    fun catalog(): List<ExerciseCatalog> = content.exercises

    fun sessionPlan(session: TrainingSession): List<ExerciseCatalog> =
        content.exercises.filter { it.session == session }
}
