package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.content.ContentCodec
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ReportKind
import com.fortresslife.foundlife.data.model.ReviewAnswers
import com.fortresslife.foundlife.data.model.SaveFactory
import com.fortresslife.foundlife.data.model.ZoneId
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/**
 * 检修报告引擎回归（v2.0）。
 *
 * 重点验证「建议必须锚定手册」这条红线现在真的由数据驱动 + CI 兜住，
 * 以及重复提交不再刷基石 / 刷侵蚀。
 */
class ReviewEngineTest {

    private val bundle by lazy {
        val f = listOf(
            File("src/main/assets/content/content.json"),
            File("app/src/main/assets/content/content.json"),
        ).firstOrNull { it.exists() } ?: error("找不到 content.json")
        ContentCodec.decode(f.readText())
    }

    private val engine by lazy { ReviewEngine(bundle, ErosionEngine()) }
    private val now = 1_760_000_000_000L
    private val periodEnd = "2026-11-13"

    private fun save(): GameSave = SaveFactory.newSave("review-test", now)

    private fun answers(
        sleep: Float = 8f,
        onset: Int = 2,
        energy: Int = 4,
        mood: Int = 4,
        strength: Int = 4,
        caffeine: Int = 1,
        alcohol: Int = 1,
        waist: Int = 80,
        skin: Int = 4,
        hair: Int = 4,
    ) = ReviewAnswers(
        sleepHours = sleep,
        sleepOnsetDifficulty = onset,
        daytimeEnergy = energy,
        moodStability = mood,
        strengthSelfRating = strength,
        waistCm = waist,
        skinCondition = skin,
        hairCondition = hair,
        caffeineCupsPerDay = caffeine,
        alcoholTimesPerWeek = alcohol,
    )

    private fun generate(save: GameSave, a: ReviewAnswers) = engine.generate(
        save = save,
        answers = a,
        kind = ReportKind.MONTHLY,
        periodStart = "2026-10-15",
        periodEnd = periodEnd,
        now = now,
    )

    @Test
    fun `每条建议的锚点都能命中知识库`() {
        val result = generate(save(), answers(sleep = 5.5f, mood = 2))
        val anchors = bundle.knowledge.map { it.anchor }.toSet()

        assertThat(result.report.suggestions).isNotEmpty()
        result.report.suggestions.forEach {
            assertThat(it.manualAnchor).isIn(anchors)
        }
    }

    @Test
    fun `建议最多两条且落在不同分区`() {
        val result = generate(
            save(),
            answers(sleep = 5.5f, onset = 4, caffeine = 3, mood = 2, strength = 2, skin = 2),
        )

        assertThat(result.report.suggestions.size).isAtMost(2)
        assertThat(result.report.suggestions.map { it.zone }.distinct().size)
            .isEqualTo(result.report.suggestions.size)
    }

    @Test
    fun `命中红旗时只保留一条就医引导`() {
        val result = generate(save(), answers(sleep = 5.5f, mood = 1))

        assertThat(result.medicalRedirect).isTrue()
        assertThat(result.report.redFlagHit).isTrue()
        assertThat(result.report.suggestions).hasSize(1)
        assertThat(result.report.suggestions.first().manualAnchor)
            .isEqualTo("medical.red_alert.intro")
    }

    @Test
    fun `没有问题命中时给一条维持节奏的兜底建议`() {
        val result = generate(save(), answers())

        assertThat(result.report.suggestions).hasSize(1)
        assertThat(result.report.suggestions.first().ruleId).isEqualTo("rule.keep.rhythm")
    }

    @Test
    fun `同一周期重复提交不再重复发放基石`() {
        val first = generate(save(), answers())
        val second = generate(first.save, answers())

        assertThat(first.report.stonesAwarded).isEqualTo(20)
        assertThat(second.report.stonesAwarded).isEqualTo(0)
        assertThat(second.save.wallet.stones).isEqualTo(first.save.wallet.stones)
        assertThat(second.save.stoneGrants.distinct().size)
            .isEqualTo(second.save.stoneGrants.size)
    }

    @Test
    fun `同一周期重复提交不再重复下调侵蚀`() {
        val first = generate(save(), answers(sleep = 5.5f, mood = 2))
        val second = generate(first.save, answers(sleep = 5.5f, mood = 2))

        assertThat(first.save.zone(ZoneId.SLEEP).erosion)
            .isLessThan(save().zone(ZoneId.SLEEP).erosion)
        assertThat(second.save.zone(ZoneId.SLEEP).erosion)
            .isEqualTo(first.save.zone(ZoneId.SLEEP).erosion)
    }

    @Test
    fun `报告数量增长但故事集受上限保护`() {
        var s = save()
        repeat(12) {
            s = engine.generate(
                save = s,
                answers = answers(),
                kind = ReportKind.MONTHLY,
                periodStart = "2026-10-15",
                periodEnd = "2026-11-${13 + it}",
                now = now + it,
            ).save
        }
        assertThat(s.stories.size).isAtMost(
            com.fortresslife.foundlife.data.model.Balance.MAX_STORIES
        )
    }
}
