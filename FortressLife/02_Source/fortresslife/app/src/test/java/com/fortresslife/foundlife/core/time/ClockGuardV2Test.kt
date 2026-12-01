package com.fortresslife.foundlife.core.time

import com.fortresslife.foundlife.data.model.ClockState
import com.fortresslife.foundlife.data.model.TamperKind
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** 可手动驱动的时间源，供时间相关测试共用（纯 JVM，无需 Robolectric） */
class MutableTimeSource(
    var wall: Long,
    var elapsed: Long,
    var offsetSec: Int,
) : TimeSource {
    override fun wallMillis(): Long = wall
    override fun elapsedRealtimeMillis(): Long = elapsed
    override fun zoneOffsetSeconds(): Int = offsetSec
}

/**
 * v2.0 时间防篡改加固的回归用例。
 *
 * 这些用例在 v1.0 上会失败，正是它们驱动了 ClockGuard 的重写：
 * - 「改时间到未来 + 重启设备」原本 `rebooted -> null` 无条件放过；
 * - 「改时区 + 等量改墙钟」原本能被 `wallDelta ≈ offsetDelta` 配平豁免；
 * - 前跳冻结后，下一次 onResume 原本会靠 `maxOf(maxWallSeen, wall)` 偷偷追上未来时间。
 */
class ClockGuardV2Test {

    private companion object {
        const val BASE = 1_760_000_000_000L
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
        const val OFFSET_CN = 8 * 3600
    }

    private fun state(): ClockState = ClockState(
        maxWallSeen = BASE,
        lastWall = BASE,
        lastElapsedRealtime = 5_000_000L,
        lastZoneOffsetSec = OFFSET_CN,
    )

    @Test
    fun `改时间到未来三十天并重启设备不再跳关`() {
        val time = MutableTimeSource(wall = BASE + 30 * DAY, elapsed = 500L, offsetSec = OFFSET_CN)
        val guard = ClockGuard(time)

        val v = guard.evaluate(state())

        assertThat(v.tamper?.kind).isEqualTo(TamperKind.FORWARD)
        assertThat(v.effectiveNowMillis).isLessThan(time.wall)
        // 单次重启最多追赶 24 小时，绝不一次跳过 6 个 14 天关卡
        assertThat(v.effectiveNowMillis).isEqualTo(BASE + DAY)
        assertThat(v.state.maxWallSeen).isEqualTo(BASE + DAY)
    }

    @Test
    fun `重启追赶后下一次刷新不会偷偷跟随未来墙钟`() {
        val time = MutableTimeSource(wall = BASE + 30 * DAY, elapsed = 500L, offsetSec = OFFSET_CN)
        val guard = ClockGuard(time)
        val first = guard.evaluate(state())

        // 用户什么都没做，只是切了一次前台
        time.elapsed += 1_000L
        val second = guard.evaluate(first.state)

        // 这是 v1.0 的真正致命处：第二次评估会 maxOf(maxWallSeen, wall) 直接跳到 30 天后
        assertThat(second.effectiveNowMillis).isLessThan(time.wall)
        assertThat(second.effectiveNowMillis).isAtMost(first.effectiveNowMillis + HOUR)
    }

    @Test
    fun `改时区加等量改墙钟不能配平豁免`() {
        val time = MutableTimeSource(
            wall = BASE + HOUR,
            elapsed = 5_000_000L + 1_000L,
            offsetSec = OFFSET_CN + 3600,
        )
        val guard = ClockGuard(time)

        val v = guard.evaluate(state())

        // 真实改时区不改变 epoch millis；墙钟同时 +1h 只能说明时间被改了
        assertThat(v.tamper?.kind).isEqualTo(TamperKind.FORWARD)
        assertThat(v.shouldWarn).isTrue()
        assertThat(v.effectiveNowMillis).isEqualTo(BASE)
    }

    @Test
    fun `真实跨时区不改墙钟仍然豁免且不弹窗`() {
        val time = MutableTimeSource(
            wall = BASE + 1_000L,
            elapsed = 5_000_000L + 1_000L,
            offsetSec = OFFSET_CN + 3600,
        )
        val guard = ClockGuard(time)

        val v = guard.evaluate(state())

        assertThat(v.tamper?.kind).isEqualTo(TamperKind.OFFSET_JUMP)
        assertThat(v.shouldWarn).isFalse()
        assertThat(v.isFrozen).isFalse()
        assertThat(v.effectiveNowMillis).isEqualTo(BASE + 1_000L)
    }

    @Test
    fun `重启后几小时的正常流逝不误报为作弊`() {
        val time = MutableTimeSource(wall = BASE + 3 * HOUR, elapsed = 500L, offsetSec = OFFSET_CN)
        val guard = ClockGuard(time)

        val v = guard.evaluate(state())

        assertThat(v.tamper).isNull()
        assertThat(v.effectiveNowMillis).isEqualTo(BASE + 3 * HOUR)
    }

    @Test
    fun `前跳冻结后墙钟保持不动不会让游戏时间追上`() {
        val time = MutableTimeSource(wall = BASE + 2 * HOUR, elapsed = 5_000_001L, offsetSec = OFFSET_CN)
        val guard = ClockGuard(time)
        val first = guard.evaluate(state())
        assertThat(first.effectiveNowMillis).isEqualTo(BASE)

        time.elapsed += 1_000L
        val second = guard.evaluate(first.state)

        assertThat(second.effectiveNowMillis).isLessThan(time.wall)
        assertThat(second.effectiveNowMillis).isAtMost(BASE + 11 * MINUTE)
    }

    @Test
    fun `游戏时间在任何组合下都不倒退`() {
        val time = MutableTimeSource(wall = BASE, elapsed = 5_000_000L, offsetSec = OFFSET_CN)
        val guard = ClockGuard(time)
        var s = state()
        var last = BASE

        repeat(20) { i ->
            time.wall += if (i % 3 == 0) -2 * HOUR else 4 * MINUTE
            time.elapsed += 1_000L
            val v = guard.evaluate(s)
            s = v.state
            assertThat(v.effectiveNowMillis).isAtLeast(last)
            last = v.effectiveNowMillis
        }
    }
}
