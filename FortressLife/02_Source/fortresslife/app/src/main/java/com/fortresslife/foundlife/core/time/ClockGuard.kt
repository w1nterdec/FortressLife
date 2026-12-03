package com.fortresslife.foundlife.core.time

import com.fortresslife.foundlife.data.model.ClockState
import com.fortresslife.foundlife.data.model.TamperInfo
import com.fortresslife.foundlife.data.model.TamperKind
import kotlin.math.abs

/**
 * 时间防篡改守卫（v2.0 加固版）。
 *
 * 设计原则（与产品需求一致）：
 * 1. **不封禁 App**：检测到跳变只提示，用户仍可正常使用（看知识库、写训练记录、导备份）。
 * 2. **进度不跟随**：关卡周期、冷却、逻辑日、每日结算全部只认 [ClockVerdict.effectiveNowMillis]。
 * 3. **时区变更不算作弊**：系统墙钟 API 返回的是 UTC epoch millis，改时区不会改变它。
 *    因此只有「时区变了、而墙钟几乎没动」才是真实跨时区，予以一次性豁免。
 * 4. **重启不误判，但也不放行**：`elapsedRealtime` 归零后 drift 失效，v1.0 在这里无条件放过前跳，
 *    导致「改系统时间到未来 + 重启设备」可一次跳完所有关卡（v2.0-P0-01）。
 *
 * v2.0 的三处加固：
 * - A. 重启分支改为「相对历史最大值的跨度」判定，单次重启最多允许游戏时间追赶
 *      [maxRebootAdvanceMillis]，超出部分**永不跟随**，并记为 FORWARD 提示用户。
 * - B. 正常分支增加**推进速率上限**：即使墙钟没动，游戏时间每次最多按真实流逝的
 *      `elapsedRealtime` 推进，杜绝「先靠重启推进一点、下一次 onResume 直接跟随未来墙钟」。
 * - C. 时区豁免条件从「墙钟变化 ≈ 时区偏移变化」改成「墙钟几乎不变且时区变化」，
 *      堵住「改时区 + 等量改墙钟」的配平伪造（v2.0-P0-03）。
 *
 * 能力边界（如实说明）：本作不联网，没有可信的外部校时源。设备关机期间真实流逝了多久，
 * 与「用户把时间改到未来」在信息论上不可区分。因此重启后的追赶设有上界，正常长期不打开
 * App 的用户可能需要几次打开才把游戏时间追平。这是保守取舍，不是完美防护。
 *
 * 调用时机：冷启动、onResume、每次写存档前。
 */
class ClockGuard(
    private val time: TimeSource,
    private val backwardToleranceMillis: Long = 5 * 60_000L,
    private val forwardToleranceMillis: Long = 10 * 60_000L,
    private val offsetToleranceMillis: Long = 2 * 60_000L,
    /** 单次设备重启允许的最大可信追赶跨度，默认 24 小时 */
    private val maxRebootAdvanceMillis: Long = 24L * 60 * 60 * 1000,
) {

    /**
     * 评估当前时间状态。
     *
     * 纯函数语义：除了读取 [time] 之外不产生任何副作用，返回值里的 [ClockVerdict.state]
     * 需要由调用方落库（下一次评估以它为 prev）。
     */
    fun evaluate(prev: ClockState): ClockVerdict {
        val wall = time.wallMillis()
        val elapsed = time.elapsedRealtimeMillis()
        val offsetSec = time.zoneOffsetSeconds()

        // ---------- 0. 首次运行 / 存档缺失基准 ----------
        if (prev.maxWallSeen <= 0L) {
            val initialized = prev.copy(
                maxWallSeen = wall,
                lastWall = wall,
                lastElapsedRealtime = elapsed,
                lastZoneOffsetSec = offsetSec,
                frozen = false,
            )
            return ClockVerdict(effectiveNowMillis = wall, tamper = null, state = initialized)
        }

        val wallDelta = wall - prev.lastWall
        val elapsedDelta = elapsed - prev.lastElapsedRealtime

        // elapsedRealtime 变小 => 设备重启过，drift 在两个开机纪元之间无意义
        val rebooted = elapsedDelta < 0L
        val zoneChanged = offsetSec != prev.lastZoneOffsetSec

        // ---------- 1. 设备重启：drift 失效，改用「相对历史最大值的跨度」 ----------
        if (rebooted) {
            val gap = wall - prev.maxWallSeen

            // 重启 + 回拨：仍然要识别，不能因为「重启」就一律放过
            if (gap < -backwardToleranceMillis) {
                val effective = prev.maxWallSeen
                val next = prev.copy(
                    maxWallSeen = effective,
                    lastWall = wall,
                    lastElapsedRealtime = elapsed,
                    lastZoneOffsetSec = offsetSec,
                    frozen = true,
                    tamperCount = prev.tamperCount + 1,
                    lastTamperAt = wall,
                    lastTamperKind = TamperKind.BACKWARD.name,
                )
                return ClockVerdict(
                    effectiveNowMillis = effective,
                    tamper = TamperInfo(TamperKind.BACKWARD, wall, effective, false),
                    state = next,
                )
            }

            // 重启 + 前跳：没有网络校时，关机时长与人为前跳不可区分，
            // 因此单次最多允许追赶 maxRebootAdvanceMillis，超出部分永不跟随。
            val forwardGap = gap.coerceAtLeast(0L)
            val advance = minOf(forwardGap, maxRebootAdvanceMillis)
            val effective = prev.maxWallSeen + advance
            // 只有跨度超过可信上界才算「人为前跳」；几小时的关机时长视作正常流逝
            val kind = if (forwardGap > maxRebootAdvanceMillis) TamperKind.FORWARD else null
            val next = prev.copy(
                maxWallSeen = effective,
                lastWall = wall,
                lastElapsedRealtime = elapsed,
                lastZoneOffsetSec = offsetSec,
                // 已按可信上界推进，不进入冻结（不封锁 App）
                frozen = false,
                tamperCount = prev.tamperCount + if (kind != null) 1 else 0,
                lastTamperAt = if (kind != null) wall else prev.lastTamperAt,
                lastTamperKind = if (kind != null) kind.name else prev.lastTamperKind,
            )
            val tamper = kind?.let {
                TamperInfo(kind = it, systemNow = wall, effectiveNow = effective, exempted = false)
            }
            return ClockVerdict(effectiveNowMillis = effective, tamper = tamper, state = next)
        }

        // ---------- 2. 分类（同一开机纪元） ----------
        // 真实改时区不改变 epoch millis，所以「墙钟几乎没动」才是跨时区；
        // v1.0 用 wallDelta ≈ offsetDelta 判断，既误判真实跨时区，又可被配平伪造。
        val explainedByZone = zoneChanged && abs(wallDelta) <= offsetToleranceMillis

        val kind: TamperKind? = when {
            explainedByZone -> TamperKind.OFFSET_JUMP

            // 回退：一次跳变倒退超过容差
            wallDelta < -backwardToleranceMillis -> TamperKind.BACKWARD

            // 墙钟基本没动（两次评估之间正常流逝）：不重复判定，避免每次 onResume 都弹窗
            abs(wallDelta) <= backwardToleranceMillis -> null

            // 回退的兜底：当前时间离历史最大值太远（覆盖"重启 + 改时间"组合）
            wall < prev.maxWallSeen - backwardToleranceMillis -> TamperKind.BACKWARD

            // 系统时间被改回接近历史基准：视为用户校正时间，直接解冻
            abs(wall - prev.maxWallSeen) <= backwardToleranceMillis -> null

            // 前跳：墙钟跑得比开机时长快太多
            wallDelta - elapsedDelta > forwardToleranceMillis -> TamperKind.FORWARD

            else -> null
        }

        val exempted = kind == TamperKind.OFFSET_JUMP

        // ---------- 3. 计算游戏时间（单调不减，且受真实流逝速率约束） ----------
        // maxAdvance 是本次评估允许到达的上界：历史最大值 + 真实流逝 + 容差。
        // 没有这道闸，v1.0 的 `maxOf(maxWallSeen, wall)` 会在下一次 onResume
        // 直接跟随被改到未来的墙钟，使重启分支的追赶限制形同虚设。
        val maxAdvance = prev.maxWallSeen +
            elapsedDelta.coerceAtLeast(0L) + forwardToleranceMillis

        val effectiveNow = if (kind != null && !exempted) {
            // 篡改：进度冻结在历史最大值，绝不跟随修改后的时间
            prev.maxWallSeen
        } else {
            minOf(maxOf(prev.maxWallSeen, wall), maxAdvance)
        }

        val tamper = kind?.let {
            TamperInfo(
                kind = it,
                systemNow = wall,
                effectiveNow = effectiveNow,
                exempted = exempted,
            )
        }

        // 冻结态：仍落后于历史基准，或本次判定为前跳；时区变更豁免不算冻结
        val stillBehind = wall < prev.maxWallSeen - backwardToleranceMillis
        val frozen = !exempted && (stillBehind || kind == TamperKind.FORWARD)

        val nextState = prev.copy(
            maxWallSeen = maxOf(prev.maxWallSeen, effectiveNow),
            lastWall = wall,
            lastElapsedRealtime = elapsed,
            lastZoneOffsetSec = offsetSec,
            frozen = frozen,
            tamperCount = prev.tamperCount + if (kind != null && !exempted) 1 else 0,
            lastTamperAt = if (kind != null && !exempted) wall else prev.lastTamperAt,
            lastTamperKind = if (kind != null && !exempted) kind.name else prev.lastTamperKind,
        )

        return ClockVerdict(effectiveNowMillis = effectiveNow, tamper = tamper, state = nextState)
    }
}

/**
 * 一次评估的结果。
 *
 * @property effectiveNowMillis 游戏时间（唯一可信时间），单调不减
 * @property tamper 本次检测到的跳变；`null` 表示正常
 * @property state 需要落库的新时钟状态
 */
data class ClockVerdict(
    val effectiveNowMillis: Long,
    val tamper: TamperInfo?,
    val state: ClockState,
) {
    /** 是否应展示"时间校验提醒"（时区变更不弹） */
    val shouldWarn: Boolean
        get() = tamper != null && !tamper.exempted

    /** 是否应冻结关卡/任务推进 */
    val isFrozen: Boolean
        get() = state.frozen
}
