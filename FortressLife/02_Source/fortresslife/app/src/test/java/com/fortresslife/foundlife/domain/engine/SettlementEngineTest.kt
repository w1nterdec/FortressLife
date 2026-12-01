package com.fortresslife.foundlife.domain.engine

import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.SaveFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * 每日结算的日期推进。
 *
 * 这里曾经有一个真实 bug：lastSettledDate 初始化为"今天"，
 * 导致 from 永远大于 to，结算永远不执行、侵蚀永远不涨。
 * 这个测试就是防止它复发。
 */
class SettlementEngineTest {

    private val engine = SettlementEngine(ErosionEngine())

    private fun saveAt(date: LocalDate): Pair<GameSave, Long> {
        val now = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return SaveFactory.newSave("save-test", now) to now
    }

    @Test
    fun `新档当天不结算`() {
        val today = LocalDate.of(2026, 1, 15)
        val (save, now) = saveAt(today)

        val result = engine.settle(save, today, now)

        assertThat(result.settledDays).isEqualTo(0)
        assertThat(result.save.clock.lastSettledDate).isEqualTo(today.minusDays(1).toString())
        assertThat(result.save.zone(com.fortresslife.foundlife.data.model.ZoneId.SLEEP).erosion).isEqualTo(10)
    }

    @Test
    fun `第二天会结算前一天的空记录`() {
        val today = LocalDate.of(2026, 1, 15)
        val (save, now) = saveAt(today)
        val afterFirst = engine.settle(save, today, now).save

        val tomorrow = today.plusDays(1)
        val result = engine.settle(afterFirst, tomorrow, now + 86_400_000L)

        assertThat(result.settledDays).isEqualTo(1)
        val sleep = result.save.zone(com.fortresslife.foundlife.data.model.ZoneId.SLEEP)
        assertThat(sleep.fractionCarry).isEqualTo(300)
        assertThat(sleep.erosion).isEqualTo(10)
    }

    @Test
    fun `重复结算同一天是幂等的`() {
        val today = LocalDate.of(2026, 1, 15)
        val (save, now) = saveAt(today)
        val a = engine.settle(save, today, now).save
        val tomorrow = today.plusDays(1)

        val once = engine.settle(a, tomorrow, now).save
        val twice = engine.settle(once, tomorrow, now).save

        assertThat(twice.zone(com.fortresslife.foundlife.data.model.ZoneId.SLEEP).fractionCarry)
            .isEqualTo(once.zone(com.fortresslife.foundlife.data.model.ZoneId.SLEEP).fractionCarry)
    }

    @Test
    fun `应急日不惩罚`() {
        val today = LocalDate.of(2026, 1, 15)
        val (base, now) = saveAt(today)
        val withEmergency = base.copy(
            emergency = base.emergency.copy(manualOn = true)
        )
        val a = engine.settle(withEmergency, today, now).save
        val tomorrow = today.plusDays(1)

        val result = engine.settle(a, tomorrow, now).save

        assertThat(result.zone(com.fortresslife.foundlife.data.model.ZoneId.SLEEP).fractionCarry)
            .isEqualTo(0)
    }
}
