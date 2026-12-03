package com.fortresslife.foundlife.core.time

import com.fortresslife.foundlife.data.model.ClockState
import com.fortresslife.foundlife.data.model.TamperKind
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test

/**
 * 时间防篡改的完整用例集。
 * 全部基于 [FakeTimeSource]，不依赖真实系统时间，可在 CI 里稳定复现。
 */
class ClockGuardTest {

    private class FakeTimeSource(
        var wall: Long,
        var elapsed: Long,
        var offsetSec: Int,
    ) : TimeSource {
        override fun wallMillis(): Long = wall
        override fun elapsedRealtimeMillis(): Long = elapsed
        override fun zoneOffsetSeconds(): Int = offsetSec
    }

    private companion object {
        const val BASE = 1_760_000_000_000L     // 固定基准时刻
        const val HOUR = 3_600_000L
        const val MINUTE = 60_000L
        const val OFFSET_CN = 8 * 3600          // UTC+8
    }

    private lateinit var time: FakeTimeSource
    private lateinit var guard: ClockGuard
    private lateinit var state: ClockState

    @Before
    fun setUp() {
        time = FakeTimeSource(wall = BASE, elapsed = 5_000_000L, offsetSec = OFFSET_CN)
        guard = ClockGuard(time)
        state = guard.evaluate(ClockState()).state   // 首次运行：建立基准
    }

    @Test
    fun `首次运行建立基准且不报警`() {
        assertThat(state.maxWallSeen).isEqualTo(BASE)
        assertThat(state.tamperCount).isEqualTo(0)
        assertThat(state.frozen).isFalse()
    }

    @Test
    fun `正常推进一小时不算篡改`() {
        time.wall = BASE + HOUR
        time.elapsed += HOUR

        val v = guard.evaluate(state)

        assertThat(v.tamper).isNull()
        assertThat(v.effectiveNowMillis).isEqualTo(BASE + HOUR)
        assertThat(v.isFrozen).isFalse()
    }

    @Test
    fun `回拨一小时判定为篡改且进度冻结`() {
        time.wall = BASE - HOUR
        time.elapsed += 1_000L

        val v = guard.evaluate(state)

        assertThat(v.tamper?.kind).isEqualTo(TamperKind.BACKWARD)
        assertThat(v.effectiveNowMillis).isEqualTo(BASE)   // 冻结在历史最大值
        assertThat(v.isFrozen).isTrue()
        assertThat(v.shouldWarn).isTrue()
    }

    @Test
    fun `前跳两小时判定为篡改`() {
        time.wall = BASE + 2 * HOUR
        time.elapsed += 1_000L

        val v = guard.evaluate(state)

        assertThat(v.tamper?.kind).isEqualTo(TamperKind.FORWARD)
        assertThat(v.effectiveNowMillis).isEqualTo(BASE)
        assertThat(v.isFrozen).isTrue()
    }

    @Test
    fun `跨时区东移一小时被豁免且不冻结`() {
        // v2.0 修正用例假设：System.currentTimeMillis() 是 UTC epoch millis，
        // 改时区**不会**让它跳 1 小时。v1.0 的测试同时把 wall 加了 1 小时，
        // 与真实系统行为不符，反而掩盖了豁免条件写错（见 ClockGuardV2Test 的配平攻击用例）。
        time.offsetSec = OFFSET_CN + 3600
        time.wall = BASE + 1_000L
        time.elapsed += 1_000L

        val v = guard.evaluate(state)

        assertThat(v.tamper?.kind).isEqualTo(TamperKind.OFFSET_JUMP)
        assertThat(v.tamper?.exempted).isTrue()
        assertThat(v.shouldWarn).isFalse()
        assertThat(v.isFrozen).isFalse()
        assertThat(v.effectiveNowMillis).isEqualTo(BASE + 1_000L)
    }

    @Test
    fun `设备重启不会误判为前跳`() {
        time.elapsed = 500L                 // 重启后 elapsedRealtime 归零
        time.wall = BASE + MINUTE

        val v = guard.evaluate(state)

        assertThat(v.tamper).isNull()
        assertThat(v.isFrozen).isFalse()
    }

    @Test
    fun `重启后又把时间改早仍能识别`() {
        time.elapsed = 500L
        time.wall = BASE - HOUR

        val v = guard.evaluate(state)

        assertThat(v.tamper?.kind).isEqualTo(TamperKind.BACKWARD)
        assertThat(v.effectiveNowMillis).isEqualTo(BASE)
    }

    @Test
    fun `容忍范围内的小幅回拨不报警`() {
        time.wall = BASE - 3 * MINUTE
        time.elapsed += 1_000L

        val v = guard.evaluate(state)

        assertThat(v.tamper).isNull()
    }

    @Test
    fun `容忍范围内的小幅前跳不报警`() {
        time.wall = BASE + 9 * MINUTE
        time.elapsed += 1_000L

        val v = guard.evaluate(state)

        assertThat(v.tamper).isNull()
    }

    @Test
    fun `把时间改回历史基准后自动解冻`() {
        time.wall = BASE - HOUR
        time.elapsed += 1_000L
        val backward = guard.evaluate(state)
        assertThat(backward.isFrozen).isTrue()

        // 用户意识到问题，把时间调回正确值
        time.wall = BASE + 1_000L
        time.elapsed += 1_000L
        val corrected = guard.evaluate(backward.state)

        assertThat(corrected.tamper).isNull()
        assertThat(corrected.isFrozen).isFalse()
        assertThat(corrected.effectiveNowMillis).isEqualTo(BASE + 1_000L)
    }

    @Test
    fun `同一次回拨不会被重复计数`() {
        time.wall = BASE - HOUR
        time.elapsed += 1_000L
        val first = guard.evaluate(state)
        assertThat(first.state.tamperCount).isEqualTo(1)

        // 用户什么都没做，只是又切回前台（1 秒后）
        time.elapsed += 1_000L
        val second = guard.evaluate(first.state)

        assertThat(second.tamper).isNull()
        assertThat(second.state.tamperCount).isEqualTo(1)
    }

    @Test
    fun `游戏时间永不倒退`() {
        var s = state
        var lastEffective = BASE

        repeat(12) { i ->
            // 交替前进 / 回拨，模拟用户反复折腾系统时间
            val delta = if (i % 2 == 0) HOUR else -2 * HOUR
            time.wall += delta
            time.elapsed += 1_000L
            val v = guard.evaluate(s)
            s = v.state
            assertThat(v.effectiveNowMillis).isAtLeast(lastEffective)
            lastEffective = v.effectiveNowMillis
        }
    }
}
