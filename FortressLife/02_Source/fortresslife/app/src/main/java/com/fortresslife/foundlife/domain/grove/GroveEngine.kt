package com.fortresslife.foundlife.domain.grove

import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.data.model.ZoneId
import java.time.LocalDate

/**
 * Grove（森林）推导 —— 纯 Kotlin，无 Android 依赖，可单测。
 *
 * 与后端 `server/api/app/grove.py` 使用同一套映射，保证「网页看到的树」和
 * 「App 里看到的树」一致：
 * - health = 100 - erosion（侵蚀 0..100）
 * - streakDays = 以最近一次完成该分区 BASELINE 任务的那天为准，向前连续的自然日数
 * - stage 五档：withered(≥80) / flourishing(≤20 且连续≥7) / growing(≤40 且连续≥3)
 *               / sapling(≤60 且连续≥1) / seedling(其余)
 *
 * 红线：树不会「死」。withered 只表示需要照顾，下一次被照顾就开始回绿；
 * 这里不产生任何 PERFECT / STREAK 类成就，也不惩罚用户。
 */
enum class GroveStage(val cn: String, val hint: String) {
    SEEDLING("幼苗", "刚种下，慢慢来"),
    SAPLING("小树", "正在扎根"),
    GROWING("生长中", "长势不错"),
    FLOURISHING("繁茂", "枝繁叶茂"),
    WITHERED("需照顾", "有点干了，浇点水"),
}

data class GroveTree(
    val zone: ZoneId,
    val stage: GroveStage,
    val health: Int,
    val erosion: Int,
    val streakDays: Int,
    val lastTended: String?,
)

data class GroveSummary(
    val averageHealth: Int,
    val flourishing: Int,
    val withered: Int,
)

object GroveEngine {

    fun derive(save: GameSave, bundle: ContentBundle?): List<GroveTree> {
        val baselineIds = baselineTaskIds(bundle)
        return ZoneId.entries.map { zone -> treeFor(save, zone, baselineIds[zone]) }
    }

    fun summary(trees: List<GroveTree>): GroveSummary {
        if (trees.isEmpty()) return GroveSummary(0, 0, 0)
        val avg = (trees.sumOf { it.health }.toDouble() / trees.size).toInt()
        return GroveSummary(
            averageHealth = avg,
            flourishing = trees.count { it.stage == GroveStage.FLOURISHING },
            withered = trees.count { it.stage == GroveStage.WITHERED },
        )
    }

    /** zone -> 该分区 BASELINE 任务的 id（内容包里取第一个未归档的）。 */
    private fun baselineTaskIds(bundle: ContentBundle?): Map<ZoneId, String?> {
        val tasks = bundle?.tasks.orEmpty()
        return ZoneId.entries.associateWith { zone ->
            tasks.firstOrNull {
                it.tier == TaskTier.BASELINE && it.zone == zone && !it.archived
            }?.id
        }
    }

    private fun treeFor(save: GameSave, zone: ZoneId, baselineTaskId: String?): GroveTree {
        val zoneRow = save.zones.firstOrNull { it.zoneId == zone }
        val erosion = (zoneRow?.erosion ?: 0).coerceIn(0, 100)
        val health = 100 - erosion

        val doneDates: Set<LocalDate> = buildSet {
            for (record in save.dailyRecords) {
                val date = runCatching { LocalDate.parse(record.logicalDate) }.getOrNull() ?: continue
                val hit = record.items.any { item ->
                    item.zone == zone &&
                        item.tier == TaskTier.BASELINE &&
                        item.done &&
                        (baselineTaskId == null || item.taskId == baselineTaskId)
                }
                if (hit) add(date)
            }
        }

        val lastTended = doneDates.maxOrNull()
        var streak = 0
        if (lastTended != null) {
            var cursor: LocalDate = lastTended
            while (doneDates.contains(cursor)) {
                streak += 1
                cursor = cursor.minusDays(1)
            }
        }

        val stage = when {
            erosion >= Balance.RED_AT -> GroveStage.WITHERED
            erosion <= 20 && streak >= 7 -> GroveStage.FLOURISHING
            erosion <= 40 && streak >= 3 -> GroveStage.GROWING
            erosion <= 60 && streak >= 1 -> GroveStage.SAPLING
            else -> GroveStage.SEEDLING
        }

        return GroveTree(
            zone = zone,
            stage = stage,
            health = health,
            erosion = erosion,
            streakDays = streak,
            lastTended = lastTended?.toString(),
        )
    }
}
