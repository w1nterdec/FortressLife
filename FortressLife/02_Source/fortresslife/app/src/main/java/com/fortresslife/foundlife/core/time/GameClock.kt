package com.fortresslife.foundlife.core.time

import com.fortresslife.foundlife.data.model.ClockState
import com.fortresslife.foundlife.data.model.LogicalDay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * 全局游戏时钟。
 *
 * 业务代码只能通过 [now] 取时间，禁止直接调用系统时钟 API——
 * 这是时间防篡改能生效的前提（构建期由 verifyOffline + 静态红线测试双重约束）。
 *
 * v2.0-P0-02 修复：v1.0 在构造时直接用 `time.wallMillis()` 播种，且 [refresh] 只增不减。
 * 当系统时间被改到未来、守卫正确判为 FORWARD 并冻结时，`now()` 仍返回被篡改的未来时间，
 * 形成「守卫说冻结、UI 说未来」两个时间口径，污染导出文件名、PDF 时间戳与清档。
 * 现在改为：**未 refresh 前不提供有效时间**，第一次 refresh 直接采用守卫给出的
 * `effectiveNowMillis`（该值本身由 ClockGuard 保证单调），不再叠加任何本地过滤。
 */
class GameClock(
    private val time: TimeSource,
    private val guard: ClockGuard = ClockGuard(time),
) {

    /** 0 表示尚未用落库状态建立基准 */
    private val _nowMillis = MutableStateFlow(0L)
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    @Volatile
    private var lastVerdict: ClockVerdict? = null

    /** 最近一次校验结果，UI 用它决定是否弹「时间校验提醒」 */
    val verdict: ClockVerdict? get() = lastVerdict

    fun now(): Long = _nowMillis.value.let { if (it > 0L) it else time.wallMillis() }

    fun today(cutHour: Int = 4): LocalDate = LogicalDay.of(now(), cutHour)

    /** 为新存档构造一份带完整单调锚点的时钟状态（避免下一次评估把正常流逝误判成前跳） */
    fun freshClockState(now: Long): ClockState = ClockState(
        maxWallSeen = now,
        lastWall = now,
        lastElapsedRealtime = time.elapsedRealtimeMillis(),
        lastZoneOffsetSec = time.zoneOffsetSeconds(),
    )

    /**
     * 刷新并返回新的时钟状态（调用方负责把 [ClockVerdict.state] 写回存档）。
     * 冷启动、onResume、每次写档前各调用一次。
     */
    @Synchronized
    fun refresh(previous: ClockState): ClockVerdict {
        val verdict = guard.evaluate(previous)
        // 守卫已保证 effectiveNowMillis 单调不减；直接采用，不再做「只增不减」过滤，
        // 否则冷启动播种的未来墙钟会永久污染游戏时间。
        _nowMillis.value = verdict.effectiveNowMillis
        lastVerdict = verdict
        return verdict
    }

    /** 距离某个历史时间点过去了多久（游戏时间口径，负数归零） */
    fun elapsedSince(timestampMillis: Long): Long =
        (now() - timestampMillis).coerceAtLeast(0L)

    /** 距下一个逻辑日（04:00）还有多少毫秒 */
    fun millisUntilNextLogicalDay(cutHour: Int = 4): Long {
        val today = LogicalDay.of(now(), cutHour)
        val nextStart = LogicalDay.startMillisOf(today.plusDays(1), cutHour)
        return (nextStart - now()).coerceAtLeast(0L)
    }
}
