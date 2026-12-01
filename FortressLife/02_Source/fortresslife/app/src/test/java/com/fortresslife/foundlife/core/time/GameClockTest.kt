package com.fortresslife.foundlife.core.time

import com.fortresslife.foundlife.data.model.ClockState
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * GameClock 的冷启动播种回归（v2.0-P0-02）。
 *
 * v1.0 用 `time.wallMillis()` 直接播种，且 refresh 只增不减：守卫判为前跳并冻结后，
 * `now()` 仍返回被改到未来的系统时间，导出文件名、PDF 时间戳、清档全部用错的时间口径。
 */
class GameClockTest {

    private companion object {
        const val BASE = 1_760_000_000_000L
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
        const val OFFSET_CN = 8 * 3600
    }

    @Test
    fun `冷启动系统时间在未来时now与守卫结论一致`() {
        val time = MutableTimeSource(wall = BASE + 30 * DAY, elapsed = 5_000_001L, offsetSec = OFFSET_CN)
        val clock = GameClock(time)
        val persisted = ClockState(
            maxWallSeen = BASE,
            lastWall = BASE,
            lastElapsedRealtime = 5_000_000L,
            lastZoneOffsetSec = OFFSET_CN,
        )

        val verdict = clock.refresh(persisted)

        assertThat(clock.now()).isEqualTo(verdict.effectiveNowMillis)
        assertThat(clock.now()).isEqualTo(BASE)
        assertThat(clock.today()).isEqualTo(verdict.let {
            com.fortresslife.foundlife.data.model.LogicalDay.of(verdict.effectiveNowMillis)
        })
    }

    @Test
    fun `正常推进后now跟随游戏时间`() {
        val time = MutableTimeSource(wall = BASE, elapsed = 5_000_000L, offsetSec = OFFSET_CN)
        val clock = GameClock(time)
        val base = ClockState(
            maxWallSeen = BASE,
            lastWall = BASE,
            lastElapsedRealtime = 5_000_000L,
            lastZoneOffsetSec = OFFSET_CN,
        )
        clock.refresh(base)

        time.wall = BASE + HOUR
        time.elapsed += HOUR
        val verdict = clock.refresh(base.copy(
            lastWall = BASE,
            lastElapsedRealtime = 5_000_000L,
            maxWallSeen = BASE,
        ))

        assertThat(clock.now()).isEqualTo(verdict.effectiveNowMillis)
        assertThat(clock.now()).isEqualTo(BASE + HOUR)
    }

    @Test
    fun `freshClockState带上完整的单调锚点`() {
        val time = MutableTimeSource(wall = BASE, elapsed = 42_000L, offsetSec = OFFSET_CN)
        val clock = GameClock(time)

        val s = clock.freshClockState(BASE)

        assertThat(s.maxWallSeen).isEqualTo(BASE)
        assertThat(s.lastWall).isEqualTo(BASE)
        assertThat(s.lastElapsedRealtime).isEqualTo(42_000L)
        assertThat(s.lastZoneOffsetSec).isEqualTo(OFFSET_CN)
    }
}
