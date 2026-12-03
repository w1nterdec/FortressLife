package com.fortresslife.foundlife

import com.fortresslife.foundlife.data.content.ContentCodec
import com.fortresslife.foundlife.data.content.SuggestionRole
import com.fortresslife.foundlife.domain.engine.AchievementConditions
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.data.model.ZoneId
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/**
 * 内容包完整性校验。
 *
 * 这个测试的价值：assets 里的 JSON 一旦写错（少逗号、枚举名拼错、锚点重复），
 * App 启动后内容会全部为空，但不会崩溃——那是最难发现的一类线上问题。
 */
class ContentIntegrityTest {

    private val json: String by lazy {
        val candidates = listOf(
            File("src/main/assets/content/content.json"),
            File("app/src/main/assets/content/content.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("找不到 content.json，工作目录=${File(".").absolutePath}")
        file.readText()
    }

    private val bundle by lazy { ContentCodec.decode(json) }

    @Test
    fun `内容包可以解析且版本号有效`() {
        assertThat(bundle.version).isAtLeast(1)
    }

    @Test
    fun `六大分区都有基础防守任务`() {
        ZoneId.entries.forEach { zone ->
            val tasks = bundle.baselineTasks(zone)
            assertThat(tasks).isNotEmpty()
        }
    }

    @Test
    fun `基础防守任务数量与每日应完成数一致`() {
        // 正常日 required = 6，若内容增删必须同步调整 Balance，否则达成率会永远不到 80%
        assertThat(bundle.tasks.count { it.tier == TaskTier.BASELINE })
            .isEqualTo(com.fortresslife.foundlife.data.model.Balance.BASELINE_REQUIRED_NORMAL)
    }

    @Test
    fun `内置任务必须带锚点且能在知识库中找到`() {
        val anchors = bundle.knowledge.map { it.anchor }.toSet()
        // v3.0：TaskDef.manualAnchor 变为可空，是为了用户自建任务不需要锚点。
        // 内置任务仍然一个都不能少——这里先把「缺失」与「命中不了」分开断言。
        val missingAnchor = bundle.tasks.filter { it.manualAnchor.isNullOrBlank() }.map { it.id }
        assertThat(missingAnchor).isEmpty()

        val missing = bundle.tasks.mapNotNull { it.manualAnchor }.filterNot { it in anchors }
        assertThat(missing).isEmpty()
    }

    @Test
    fun `事件选项的侵蚀键都能解析为合法分区`() {
        bundle.events.forEach { event ->
            assertThat(event.options.size).isAtLeast(2)
            event.options.forEach { option ->
                assertThat(option.deltaMap().size).isEqualTo(option.deltas.size)
            }
        }
    }

    @Test
    fun `事件锚点必须能在知识库中找到`() {
        val anchors = bundle.knowledge.map { it.anchor }.toSet()
        val missing = bundle.events.flatMap { e -> e.options.map { it.manualAnchor } }
            .filterNot { it in anchors }
            .distinct()
        assertThat(missing).isEmpty()
    }

    @Test
    fun `关卡恰好六关且指向六个不同分区`() {
        assertThat(bundle.levels.size).isEqualTo(6)
        assertThat(bundle.levels.map { it.zone }.distinct().size).isEqualTo(6)
        assertThat(bundle.levels.map { it.id }).containsExactly(1, 2, 3, 4, 5, 6).inOrder()
    }

    @Test
    fun `成就条件与引擎常量集合完全一致`() {
        // v2.0：不再拿一份手抄的 setOf 当「已实现枚举」，直接比对引擎用的同一个真相。
        // 引擎新增/删除条件而 content.json 没跟上，这里立刻失败。
        assertThat(bundle.achievements.map { it.condition }.toSet())
            .containsExactlyElementsIn(AchievementConditions.ALL)
    }

    @Test
    fun `成就里不含完美主义条件`() {
        val banned = listOf("STREAK", "PERFECT", "ZERO_EROSION", "ALL_DAYS", "NO_LATE_NIGHT")
        // 同时扫内容包与引擎常量：v1.0 只扫 JSON，改 evaluate() 加 streak 发现不了
        val all = bundle.achievements.map { it.condition } + AchievementConditions.ALL
        val hits = all.filter { cond -> banned.any { cond.contains(it) } }
        assertThat(hits).isEmpty()
    }

    // ---------------- v2.0：检修建议必须锚定手册 ----------------

    @Test
    fun `检修规则齐全且角色齐备`() {
        assertThat(bundle.suggestionRules).isNotEmpty()
        val roles = bundle.suggestionRules.map { it.role }.toSet()
        assertThat(roles).containsExactlyElementsIn(SuggestionRole.entries.toSet())
        val ids = bundle.suggestionRules.map { it.id }
        assertThat(ids.distinct().size).isEqualTo(ids.size)
    }

    @Test
    fun `每条检修建议的锚点都能命中知识库`() {
        // 这是红线「不编造手册以外的养生说法」的核心断言。
        // v1.0 的 12 条规则硬编码在 ReviewEngine 里，完全没有这条防线。
        val anchors = bundle.knowledge.map { it.anchor }.toSet()
        val missing = bundle.suggestionRules
            .filterNot { it.anchor in anchors }
            .map { "${it.id} -> ${it.anchor}" }
        assertThat(missing).isEmpty()
    }

    @Test
    fun `普通检修规则都有可评分字段且文案不为空`() {
        bundle.suggestionRules.filter { it.role == SuggestionRole.STANDARD }.forEach { rule ->
            assertThat(rule.metric).isNotNull()
            assertThat(rule.baseScore).isGreaterThan(0)
            assertThat(rule.headline).isNotEmpty()
            assertThat(rule.doThisWeek).isNotEmpty()
            assertThat(rule.skipThisWeek).isNotEmpty()
            assertThat(rule.headline.length).isAtMost(24)
        }
    }

    @Test
    fun `检修规则文案不含医疗承诺类词汇`() {
        val banned = listOf("治愈", "根治", "壮阳", "补肾", "提升睾酮", "包治")
        val texts = bundle.suggestionRules.flatMap {
            listOf(it.headline, it.doThisWeek, it.skipThisWeek)
        }
        val hits = texts.filter { t -> banned.any { t.contains(it) } }
        assertThat(hits).isEmpty()
    }

    @Test
    fun `知识库四个分栏都不为空且锚点唯一`() {
        com.fortresslife.foundlife.data.content.KnowledgeTab.entries.forEach { tab ->
            assertThat(bundle.knowledgeTab(tab)).isNotEmpty()
        }
        val anchors = bundle.knowledge.map { it.anchor }
        assertThat(anchors.distinct().size).isEqualTo(anchors.size)
    }

    @Test
    fun `训练动作覆盖A与B两组`() {
        val sessions = bundle.exercises.map { it.session }.distinct()
        assertThat(sessions).containsAtLeast(
            com.fortresslife.foundlife.data.model.TrainingSession.A,
            com.fortresslife.foundlife.data.model.TrainingSession.B,
        )
    }
}
