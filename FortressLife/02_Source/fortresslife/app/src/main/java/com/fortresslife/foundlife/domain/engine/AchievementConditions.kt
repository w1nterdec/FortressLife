package com.fortresslife.foundlife.domain.engine

/**
 * 成就条件的**唯一真相**（v2.0 新增）。
 *
 * v1.0 的问题（审计 M13）：content.json 里 12 个 `condition` 字符串只被静态测试当文本扫，
 * 引擎实际判定是 12 个硬编码 if。若在 evaluate 里悄悄加一个 STREAK 条件而 JSON 不变，
 * 「无完美主义成就」的 CI 断言根本发现不了——红线保障与实现脱钩。
 *
 * 现在引擎与内容包都引用这里的常量：
 * - [AchievementEngine] 用 [byCondition] 驱动解锁；
 * - ContentIntegrityTest 断言 content.json 的 condition 集合与 [ALL] 完全一致；
 * - RedLineStaticTest 断言 [ALL] 中不含任何完美主义词。
 *
 * 新增成就必须同时改这里、引擎判定与 content.json，三者缺一 CI 即失败。
 */
object AchievementConditions {

    const val FIRST_TASK = "FIRST_TASK"
    const val COMEBACK_7D = "COMEBACK_7D"
    const val USE_EMERGENCY = "USE_EMERGENCY"
    const val RED_CLEARED = "RED_CLEARED"
    const val RECORD_SHARP_PAIN = "RECORD_SHARP_PAIN"
    const val FIRST_REVIEW = "FIRST_REVIEW"
    const val ONE_SUGGESTION_ONLY = "ONE_SUGGESTION_ONLY"
    const val TEN_WEEKS_RECORDED = "TEN_WEEKS_RECORDED"
    const val STRENGTH_PR_UP = "STRENGTH_PR_UP"
    const val STORY_5 = "STORY_5"
    const val ENTER_MAINTENANCE = "ENTER_MAINTENANCE"
    const val UNLOCK_SKIN = "UNLOCK_SKIN"

    /** condition → 引擎内部成就 id */
    val byCondition: Map<String, String> = mapOf(
        FIRST_TASK to "ach.first_step",
        COMEBACK_7D to "ach.comeback",
        USE_EMERGENCY to "ach.emergency",
        RED_CLEARED to "ach.red_survived",
        RECORD_SHARP_PAIN to "ach.pain_honest",
        FIRST_REVIEW to "ach.first_review",
        ONE_SUGGESTION_ONLY to "ach.one_change",
        TEN_WEEKS_RECORDED to "ach.ten_weeks",
        STRENGTH_PR_UP to "ach.strength_up",
        STORY_5 to "ach.story_5",
        ENTER_MAINTENANCE to "ach.era_2",
        UNLOCK_SKIN to "ach.skin_first",
    )

    val ALL: Set<String> get() = byCondition.keys

    fun achievementId(condition: String): String? = byCondition[condition]
}
