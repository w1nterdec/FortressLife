package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.SuggestionRole
import com.fortresslife.foundlife.data.content.SuggestionRuleDef
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DeltaSource
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.MonthlyReport
import com.fortresslife.foundlife.data.model.ReportKind
import com.fortresslife.foundlife.data.model.ReviewAnswers
import com.fortresslife.foundlife.data.model.StoryEntry
import com.fortresslife.foundlife.data.model.StoryKind
import com.fortresslife.foundlife.data.model.Suggestion
import com.fortresslife.foundlife.domain.economy.StoneLedger
import java.util.UUID

/**
 * 月度 / 季度检修报告引擎（v2.0 数据驱动版）。
 *
 * 硬约束：**最多 2 条建议**，且必须落在不同分区（避免"同时改一堆事"）。
 * 命中红旗时只保留 1 条就医引导，其余交给报告页的 `redFlagHit` 提示，
 * 与工程方案 6.x / test_checklist H-03 的「1 条 + 就医提示」一致。
 *
 * v2.0 的三处加固：
 * - 12 条规则（文案 / 锚点 / 阈值 / 权重）全部来自 assets 的 `suggestionRules`，
 *   由 ContentIntegrityTest 强制校验每条 anchor 都能命中 `knowledge`——
 *   「不编造手册以外的说法」这条红线从此有 CI 保障，不再靠人工核对。
 * - 基石发放改走 StoneLedger，用 `report:类型:周期结束日` 做稳定键，
 *   重复提交同一周期不再重复发基石（审计 M6）。
 * - 检修下调侵蚀的 opId 同样改为稳定键，避免重复提交反复 -3 把侵蚀刷到 0。
 */
class ReviewEngine(
    private val content: ContentBundle,
    private val erosion: ErosionEngine = ErosionEngine(),
) {

    data class Result(
        val report: MonthlyReport,
        val save: GameSave,
        val medicalRedirect: Boolean,
    )

    private fun rules(): List<SuggestionRuleDef> = content.suggestionRules

    private fun roleRule(role: SuggestionRole): SuggestionRuleDef =
        rules().firstOrNull { it.role == role }
            ?: error("content.json 缺少 $role 检修规则；请检查 assets/content/content.json")

    fun isRedFlag(a: ReviewAnswers): Boolean =
        a.moodStability <= 1 ||
            (a.sleepHours < 5f && a.daytimeEnergy <= 1) ||
            a.sleepHours < 4.5f

    fun generate(
        save: GameSave,
        answers: ReviewAnswers,
        kind: ReportKind,
        periodStart: String,
        periodEnd: String,
        now: Long,
    ): Result {
        // 内容包缺失时宁可明确失败，也不能静默生成一条没有手册锚点的建议
        require(rules().isNotEmpty()) {
            "检修规则缺失：assets/content/content.json 未加载或缺少 suggestionRules"
        }

        val redFlag = isRedFlag(answers)
        val ranked = rules()
            .filter { it.role == SuggestionRole.STANDARD }
            .map { it to it.score(answers) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }

        val picked = mutableListOf<SuggestionRuleDef>()
        if (redFlag) {
            // 红旗：只给就医引导这一条，不再叠加生活建议，也不占用分区名额
            picked += roleRule(SuggestionRole.MEDICAL)
        } else {
            for ((rule, _) in ranked) {
                if (picked.size >= 2) break
                if (picked.any { it.zone == rule.zone }) continue
                picked += rule
            }
            if (picked.isEmpty()) picked += roleRule(SuggestionRole.KEEP)
        }

        val suggestions = picked.take(2).mapIndexed { index, rule ->
            Suggestion(
                ruleId = rule.id,
                zone = rule.zone,
                manualAnchor = rule.anchor,
                headline = rule.headline,
                doThisWeek = rule.doThisWeek,
                skipThisWeek = rule.skipThisWeek,
                severity = 100 - index,
            )
        }

        val reportId = "report-" + UUID.randomUUID().toString().take(8)
        val baseAward = if (kind == ReportKind.MONTHLY) 20 else 30

        // v2.0：统一经济账本，同一类型 + 同一周期只发一次
        val grant = StoneLedger.grant(
            save = save,
            opId = StoneLedger.reportOpId(kind.name, periodEnd),
            amount = baseAward,
        )
        var working = grant.save

        val report = MonthlyReport(
            id = reportId,
            kind = kind,
            periodStart = periodStart,
            periodEnd = periodEnd,
            answers = answers,
            suggestions = suggestions,
            redFlagHit = redFlag,
            generatedAt = now,
            stonesAwarded = grant.granted,
        )

        // 检修完成对首要建议对应分区做一次有限下调（红灯分区有 80 地板，不会被"刷绿"）
        val primary = suggestions.firstOrNull()
        if (primary != null && !redFlag) {
            val applied = erosion.apply(
                save = working,
                zoneId = primary.zone,
                deltaMilli = -3_000,
                source = DeltaSource.MONTHLY_REVIEW,
                // 稳定 opId：重复提交同一周期不再重复下调侵蚀
                opId = "review:${kind.name}:$periodEnd:${primary.zone}",
                nowMillis = now,
            )
            if (applied is ApplyResult.Applied) working = applied.save
        }

        val story = StoryEntry(
            id = "story.review.$reportId",
            kind = StoryKind.REVIEW,
            refId = reportId,
            title = if (kind == ReportKind.MONTHLY) "月度检修 · $periodEnd" else "季度评估 · $periodEnd",
            body = buildString {
                append("这次检修只给了你 ")
                append(suggestions.size)
                append(" 条建议。\n\n")
                suggestions.forEachIndexed { i, s ->
                    append("${i + 1}. ${s.headline}\n")
                    append("   做：${s.doThisWeek}\n")
                    append("   先不做：${s.skipThisWeek}\n\n")
                }
                if (redFlag) append("\n报告中出现了需要就医评估的信号。游戏不会替你处理它。")
            },
            createdAt = now,
        )

        working = working.copy(
            reports = (working.reports + report).takeLast(36),
            stories = (if (working.stories.any { it.id == story.id }) working.stories else working.stories + story)
                .takeLast(Balance.MAX_STORIES),
        )
        return Result(report, working, redFlag)
    }

    fun markExported(save: GameSave, reportId: String, now: Long): GameSave =
        save.copy(
            reports = save.reports.map {
                if (it.id == reportId) it.copy(pdfExportedAt = now) else it
            }
        )
}
