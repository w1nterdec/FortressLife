package com.fortresslife.foundlife.data.content

import com.fortresslife.foundlife.data.model.ReviewAnswers
import com.fortresslife.foundlife.data.model.TaskKind
import com.fortresslife.foundlife.data.model.TaskSchedule
import com.fortresslife.foundlife.data.model.TaskSource
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.data.model.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 内容包：全部文本来自本地 assets，不联网、不热更新。 */
@Serializable
data class ContentBundle(
    val version: Int = 1,
    val tasks: List<TaskDef> = emptyList(),
    val events: List<EventDef> = emptyList(),
    val levels: List<LevelDef> = emptyList(),
    val achievements: List<AchievementDef> = emptyList(),
    val knowledge: List<KnowledgeEntry> = emptyList(),
    val exercises: List<ExerciseCatalog> = emptyList(),
    /**
     * v2.0：检修建议规则改为数据驱动。此前 12 条规则（含文案、锚点、阈值）
     * 硬编码在 ReviewEngine 里，ContentIntegrityTest 只校验 tasks / events 的锚点，
     * 「建议必须锚定手册」这条红线没有任何 CI 保障。
     */
    val suggestionRules: List<SuggestionRuleDef> = emptyList(),
) {
    fun task(id: String): TaskDef? = tasks.firstOrNull { it.id == id }
    fun event(id: String): EventDef? = events.firstOrNull { it.id == id }
    fun level(id: Int): LevelDef? = levels.firstOrNull { it.id == id }
    fun achievement(id: String): AchievementDef? = achievements.firstOrNull { it.id == id }

    fun baselineTasks(zone: ZoneId? = null): List<TaskDef> =
        tasks.filter { it.tier == TaskTier.BASELINE && !it.archived && (zone == null || it.zone == zone) }

    fun advancedTasks(): List<TaskDef> = tasks.filter { it.tier == TaskTier.ADVANCED && !it.archived }

    fun knowledgeByAnchor(anchor: String?): KnowledgeEntry? =
        if (anchor == null) null else knowledge.firstOrNull { it.anchor == anchor }

    fun knowledgeTab(tab: KnowledgeTab): List<KnowledgeEntry> = knowledge.filter { it.tab == tab }
}

/**
 * 任务定义。v3.0 起同一个结构既描述内置任务（来自 content.json），
 * 也描述用户自建任务（存在 [com.fortresslife.foundlife.data.model.GameSave.customTasks]）。
 *
 * 内置任务必须带 [manualAnchor]（防线：任何说法都要能在手册里找到出处）；
 * 用户任务的 [manualAnchor] 为 null——个人安排不是手册声明，也不参与检修建议。
 */
@Serializable
data class TaskDef(
    val id: String,
    val tier: TaskTier,
    val zone: ZoneId,
    val title: String,
    val hint: String = "",
    val manualAnchor: String? = null,
    /** 千分之一单位，负数表示降低侵蚀 */
    val erosionMilli: Int = 0,
    val stones: Int = 0,
    /** BOOLEAN 行为与 v2.0 完全一致；COUNT / DURATION 用 [target] + [unit] 表达 */
    val kind: TaskKind = TaskKind.BOOLEAN,
    /** 计数型的目标次数 / 时长型的目标分钟；BOOLEAN 恒为 1 */
    val target: Int = 1,
    /** 计量单位，如「次」「分钟」；BOOLEAN 为空串 */
    val unit: String = "",
    val schedule: TaskSchedule = TaskSchedule.DAILY,
    /** WEEKLY_N 的一周目标次数 */
    val weeklyTarget: Int = 1,
    /** WEEKDAYS 的星期集合，ISO 1=周一 … 7=周日 */
    val weekdays: List<Int> = emptyList(),
    val source: TaskSource = TaskSource.BUILTIN,
    /** 归档后不再出现在今日列表，历史记录保留 */
    val archived: Boolean = false,
    val createdAt: Long = 0L,
) {
    val isBoolean: Boolean get() = kind == TaskKind.BOOLEAN

    /** 数量型任务的计量后缀，如「次」「分钟」 */
    val unitLabel: String get() = unit.ifBlank { if (kind == TaskKind.DURATION) "分钟" else "次" }

    /** 某一天是否应该出现在今日列表里 */
    fun scheduledOn(date: java.time.LocalDate): Boolean = when (schedule) {
        TaskSchedule.DAILY, TaskSchedule.WEEKLY_N -> true
        TaskSchedule.WEEKDAYS -> date.dayOfWeek.value in weekdays
    }
}

@Serializable
data class EventOptionDef(
    val id: String,
    val label: String,
    val resultText: String,
    /** key 为 ZoneId 的序列化名（sleep/strength/...），值为侵蚀点数 */
    val deltas: Map<String, Int> = emptyMap(),
    val manualAnchor: String,
) {
    fun deltaMap(): Map<ZoneId, Int> = buildMap {
        deltas.forEach { (k, v) ->
            ZoneId.entries.firstOrNull { it.name.equals(k, true) || it.serialName == k }
                ?.let { put(it, v) }
        }
    }
}

@Serializable
data class EventDef(
    val id: String,
    val title: String,
    val zone: ZoneId,
    val illustration: String,
    val searchKeyword: String = "",
    val tags: List<String> = emptyList(),
    val description: String,
    val manualHint: String,
    val minGapDays: Int = 3,
    val options: List<EventOptionDef>,
)

@Serializable
data class LevelDef(
    val id: Int,
    val name: String,
    val zone: ZoneId,
    val subtitle: String,
    val narrative: String,
    val passNarrative: String,
    val searchKeyword: String = "",
)

@Serializable
data class AchievementDef(
    val id: String,
    val name: String,
    val condition: String,
    val narrative: String,
)

@Serializable
data class ExerciseCatalog(
    val id: String,
    val name: String,
    val session: com.fortresslife.foundlife.data.model.TrainingSession,
    val sets: Int = 3,
    val reps: Int = 8,
    val hint: String = "",
)

@Serializable
enum class KnowledgeTab(val cn: String) {
    @SerialName("MYTH") MYTH("误区档案馆"),
    @SerialName("REDLINE") REDLINE("红线黑名单"),
    @SerialName("MEDICAL") MEDICAL("就医导航"),
    @SerialName("SUPPLEMENT") SUPPLEMENT("补剂参考库"),

    /** 分区操作条目：不出现在四个 Tab 里，仅用于任务/分区页的问号跳转 */
    @SerialName("MANUAL") MANUAL("手册条目"),
}

@Serializable
data class KnowledgeEntry(
    val tab: KnowledgeTab,
    val id: String,
    val title: String,
    val anchor: String,
    val body: String,
)

private val ZoneId.serialName: String
    get() = name.lowercase()

// ============================================================
// v2.0 检修建议规则（数据驱动 + CI 锚点校验）
// ============================================================

/** 规则角色：普通建议 / 红旗就医引导 / 无命中时的兜底 */
@Serializable
enum class SuggestionRole { STANDARD, MEDICAL, KEEP }

/** 可评分的问卷字段。刻意做成封闭枚举，新增字段必须同步改这里与 CI 校验。 */
@Serializable
enum class ReviewMetric {
    SLEEP_HOURS,
    SLEEP_ONSET,
    CAFFEINE_CUPS,
    ALCOHOL_TIMES,
    WAIST_CM,
    STRENGTH_RATING,
    MOOD_STABILITY,
    DAYTIME_ENERGY,
    SKIN_CONDITION,
    HAIR_CONDITION,
}

/** 从答卷中取值；可选项的 null 用「不构成问题」的默认值补齐 */
fun ReviewMetric.value(answers: ReviewAnswers): Float = when (this) {
    ReviewMetric.SLEEP_HOURS -> answers.sleepHours
    ReviewMetric.SLEEP_ONSET -> answers.sleepOnsetDifficulty.toFloat()
    ReviewMetric.CAFFEINE_CUPS -> (answers.caffeineCupsPerDay ?: 0).toFloat()
    ReviewMetric.ALCOHOL_TIMES -> (answers.alcoholTimesPerWeek ?: 0).toFloat()
    ReviewMetric.WAIST_CM -> (answers.waistCm ?: 0).toFloat()
    ReviewMetric.STRENGTH_RATING -> answers.strengthSelfRating.toFloat()
    ReviewMetric.MOOD_STABILITY -> answers.moodStability.toFloat()
    ReviewMetric.DAYTIME_ENERGY -> answers.daytimeEnergy.toFloat()
    ReviewMetric.SKIN_CONDITION -> (answers.skinCondition ?: 5).toFloat()
    ReviewMetric.HAIR_CONDITION -> (answers.hairCondition ?: 5).toFloat()
}

/**
 * 一条检修建议规则。
 *
 * 命中条件：`below=true` 时 `value < threshold`，否则 `value >= threshold`。
 * 得分 = [baseScore] + 距离阈值 × [perUnitScore]（距离取正值，四舍五入截断到 Int）。
 * 得分为 0 的规则不参与排序。
 *
 * [anchor] 必须能命中 `knowledge[].anchor`，由 ContentIntegrityTest 在 CI 强制校验。
 */
@Serializable
data class SuggestionRuleDef(
    val id: String,
    val role: SuggestionRole = SuggestionRole.STANDARD,
    val zone: ZoneId,
    val anchor: String,
    val headline: String,
    val doThisWeek: String,
    val skipThisWeek: String,
    val metric: ReviewMetric? = null,
    val below: Boolean = true,
    val threshold: Float = 0f,
    val baseScore: Int = 0,
    val perUnitScore: Int = 0,
) {
    fun score(answers: ReviewAnswers): Int {
        val m = metric ?: return 0
        val value = m.value(answers)
        // below 含等号，对应问卷里的「≤2 分」这类阈值；>= 方向天然含等号
        val hit = if (below) value <= threshold else value >= threshold
        if (!hit) return 0
        val distance = if (below) threshold - value else value - threshold
        return baseScore + (distance * perUnitScore).toInt()
    }
}

object ContentCodec {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun decode(raw: String): ContentBundle = json.decodeFromString(ContentBundle.serializer(), raw)
}
