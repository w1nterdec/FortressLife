package com.fortresslife.foundlife.data.model

/*
 * 筑基人生 FortressLife — 核心数据模型（可直接落库编译）
 *
 * 约束：
 * 1. 本文件不允许 import 任何 Android SDK 类型，保证 100% 纯 JVM 单测。
 * 2. 日期一律 String(ISO-8601)，时间戳一律 Long(epochMillis)，便于人工阅读导出 JSON。
 * 3. 侵蚀内部以千分之一为单位累加（deltaMilli），对外只暴露 0..100 的整数。
 * 4. 任何"降低侵蚀"的路径都必须经过 ErosionEngine，本文件只描述数据结构。
 */

import com.fortresslife.foundlife.data.content.TaskDef
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId as JavaZoneId

// ============================================================
// 枚举
// ============================================================

/** 堡垒六大功能分区 */
@Serializable
enum class ZoneId(val cn: String) {
    @SerialName("sleep") SLEEP("睡眠中枢"),
    @SerialName("strength") STRENGTH("肌力库房"),
    @SerialName("nutrition") NUTRITION("营养食堂"),
    @SerialName("surface") SURFACE("体表防线"),
    @SerialName("mind") MIND("精神中枢"),
    @SerialName("posture") POSTURE("体态骨架");
}

@Serializable
enum class ZoneState { GREEN, YELLOW, RED }

/**
 * 任务组别。
 *
 * v3.0 新增 [CUSTOM]：用户自建任务。它**不进入** `baselineRequired`，
 * 也不参与关卡达成率——六个内置分区的核心节奏不能被自定义任务稀释。
 */
@Serializable
enum class TaskTier { BASELINE, ADVANCED, CUSTOM }

/** 任务类型：勾选 / 计数 / 时长。COUNT 与 DURATION 共享 [TaskDef.target] + [TaskDef.unit]。 */
@Serializable
enum class TaskKind { BOOLEAN, COUNT, DURATION }

/**
 * 任务频次。
 * - [DAILY]：每天出现，按当日记录判定。
 * - [WEEKLY_N]：一周内完成 [TaskDef.weeklyTarget] 次即可，任意一天都能记。
 * - [WEEKDAYS]：只在 [TaskDef.weekdays] 列出的星期出现（ISO 1=周一 … 7=周日）。
 */
@Serializable
enum class TaskSchedule { DAILY, WEEKLY_N, WEEKDAYS }

/** 任务来源。内置任务来自 content.json，用户任务来自存档。 */
@Serializable
enum class TaskSource { BUILTIN, USER }

@Serializable
enum class DayMode { NORMAL, EMERGENCY }

@Serializable
enum class LevelEra { FOUNDATION, MAINTENANCE }

@Serializable
enum class LevelStatus { LOCKED, ACTIVE, PASSED, GRACE, FAILED_RETRYABLE }

@Serializable
enum class ReportKind { MONTHLY, QUARTERLY }

@Serializable
enum class StoryKind { LEVEL_PASS, ACHIEVEMENT, EVENT_SUMMARY, REVIEW }

@Serializable
enum class TrainingSession { A, B, CUSTOM }

/**
 * 侵蚀变更来源。这是"红灯期是否允许下调"的唯一切口，
 * 新增来源必须同步更新 ErosionEngine 的白名单与单测。
 */
@Serializable
enum class DeltaSource {
    TASK_BASELINE,      // 基础防守打卡：红灯期恒为 0
    TASK_ADVANCED,      // 进阶演练：红灯期恒为 0
    TASK_CUSTOM,        // 用户自建任务：红灯期恒为 0，且每日效果有上限
    EVENT_CHOICE,       // 抉择事件：红灯期负值归零
    TRAINING_PAIN,      // 关节锐痛
    TRAINING_REGRESS,   // 力量表现下滑
    DAILY_SETTLEMENT,   // 每日结算（漏做、应急漂移）
    MONTHLY_REVIEW,     // 月度检修（红灯期唯一大幅下调入口）
    MEDICAL_FOLLOWUP,   // 就医回执 + 医嘱执行
    RED_CLAMP,          // 红灯解除的定点复位（非玩家可触发）
    MIGRATION
}

// ============================================================
// 数值常量（集中管理，禁止散落在业务代码里）
// ============================================================

object Balance {
    /**
     * v2.0：新增 stoneGrants 幂等账本，老档由 SaveMigration 回填。
     * v3.0：新增 customTasks 与任务类型/频次字段；老档由 v2→v3 迁移补齐。
     */
    const val SCHEMA_VERSION = 3

    const val YELLOW_AT = 40          // ≥40 黄灯
    const val RED_AT = 80             // ≥80 红灯
    const val GREEN_BACK = 35         // 回滞：<35 才回绿
    const val RED_EXIT_AT = 79        // 红灯解除后钳制值
    const val RED_MIN_HOLD_MS = 72L * 60 * 60 * 1000   // 红灯最短观察 72h

    const val DAILY_GAIN_CAP = 3      // 单日单分区漏做惩罚上限
    const val EMERGENCY_DRIFT_MILLI = 30               // 应急日 +0.3
    const val EMERGENCY_DRIFT_CAP = 6000               // 单周期 +6

    /** 六大分区各一项基础防守；应急模式降到 2 项（睡眠 + 活动） */
    const val BASELINE_REQUIRED_NORMAL = 6
    const val BASELINE_REQUIRED_EMERGENCY = 2

    const val STONE_PER_BASELINE = 3
    const val STONE_PER_ADVANCED = 5
    const val STONE_DAILY_CAP = 40

    const val LEVEL_PASS_RATE = 0.80f
    /** 每日结算的「不算漏做」达成线，刻意低于关卡通过线，避免双重惩罚 */
    const val SETTLEMENT_PASS_RATE = 0.60f
    const val GRACE_DAYS = 7
    const val LEVEL_DAYS = 14
    const val TOTAL_LEVELS = 6

    const val EVENT_MIN_GAP_MS = 8L * 60 * 60 * 1000
    const val EVENT_MAX_PER_DAY = 2

    const val LOGICAL_DAY_CUT_HOUR = 4
    const val MAX_BACKUP_BYTES = 8L * 1024 * 1024
    const val MAX_DAILY_RECORDS = 1200
    const val MAX_AUDIT_ENTRIES = 200
    const val MAX_APPLIED_OPS = 300
    /** v2.0：故事集不再无限增长，否则长期用户会撞上 8MB 备份上限 */
    const val MAX_STORIES = 400
    /** v2.0：基石发放幂等账本容量，与 appliedOps 同量级 */
    const val MAX_STONE_GRANTS = 600

    // ---------------- v3.0 自定义任务 / 历史补记 ----------------

    /** 自建任务数量上限：避免把 8MB 存档撑爆，也避免任务列表失去可读性 */
    const val MAX_CUSTOM_TASKS = 60
    /** 自建任务的固定效果；不开放用户自定义，避免自建任务变成刷侵蚀工具 */
    const val CUSTOM_TASK_EROSION_MILLI = 1_000
    const val CUSTOM_TASK_STONES = 1
    /** 每天最多几项自建任务实际影响侵蚀/基石，其余只记事实 */
    const val CUSTOM_TASK_EFFECT_CAP_PER_DAY = 3
    /** 历史补记窗口：只允许补最近 7 天，避免把整月历史改写成漂亮曲线 */
    const val BACKFILL_MAX_DAYS = 7
    /** 周频次任务的统计窗口（ISO 周一起） */
    const val WEEKLY_TARGET_MAX = 7
}

// ============================================================
// 总存档
// ============================================================

@Serializable
data class GameSave(
    val schemaVersion: Int = Balance.SCHEMA_VERSION,
    val saveId: String,
    val createdAt: Long,
    val lastSavedAt: Long,
    val profile: PlayerProfile = PlayerProfile(),
    val clock: ClockState = ClockState(),
    val zones: List<FortressZone>,
    val wallet: Wallet = Wallet(),
    val dailyRecords: List<DailyTaskRecord> = emptyList(),
    val events: List<EventRecord> = emptyList(),
    val pendingEvents: List<PendingEvent> = emptyList(),
    val levels: LevelState,
    val achievements: List<AchievementRecord> = emptyList(),
    val training: List<TrainingRecord> = emptyList(),
    val reports: List<MonthlyReport> = emptyList(),
    val emergency: EmergencyState = EmergencyState(),
    val skins: SkinState = SkinState(),
    val stories: List<StoryEntry> = emptyList(),
    val photos: List<PhotoRef> = emptyList(),
    val settings: GameSettings = GameSettings(),
    val audit: List<AuditEntry> = emptyList(),
    val appliedOps: List<String> = emptyList(),
    /**
     * v2.0 基石发放幂等账本。每条发放对应一个稳定 opId，重复请求直接拒绝。
     * 与 appliedOps 分开存放：appliedOps 管侵蚀、本账本管经济，互不干扰红线隔离。
     */
    val stoneGrants: List<String> = emptyList(),
    /**
     * v3.0 用户自建任务。刻意不写进 content.json：内容包是只读内置知识，
     * 用户任务属于个人数据，导出备份时随存档一起走。
     */
    val customTasks: List<TaskDef> = emptyList()
) {
    fun zone(id: ZoneId): FortressZone =
        zones.firstOrNull { it.zoneId == id } ?: error("存档缺少分区 $id")

    val redZones: List<FortressZone>
        get() = zones.filter { it.erosion >= Balance.RED_AT }

    val pendingRedAlerts: List<FortressZone>
        get() = redZones.filter { it.redAckAt == null }

    /**
     * 是否应锁定全部任务打卡。
     *
     * 只由"未确认阅读就医指引的红灯"触发。
     * 时间篡改**不锁定打卡**（产品要求：不封锁 App，只冻结关卡与周期推进），
     * 打卡仍会以历史最大有效时间为准落库。
     */
    val isTaskLocked: Boolean
        get() = pendingRedAlerts.isNotEmpty()

    fun recentTemplateIds(days: Int, today: LocalDate? = null): Set<String> {
        val base = today ?: LogicalDay.of(createdAt)
        val from = base.minusDays(days.toLong()).toString()
        return events.filter { it.logicalDate >= from }.map { it.templateId }.toSet()
    }
}

@Serializable
data class PlayerProfile(
    val nickname: String = "",
    val startedAt: Long = 0L,
    val onboardingDone: Boolean = false
)

// ============================================================
// 时间守卫
// ============================================================

@Serializable
data class ClockState(
    /** 历史见过的最大系统时间；所有进度计算的唯一基准 */
    val maxWallSeen: Long = 0L,
    val lastWall: Long = 0L,
    /** SystemClock.elapsedRealtime()，设备重启后归零 */
    val lastElapsedRealtime: Long = 0L,
    val lastZoneOffsetSec: Int = 0,
    val tamperCount: Int = 0,
    val lastTamperAt: Long? = null,
    val lastTamperKind: String? = null,
    /** 判定为篡改后冻结进度，直到系统时间追上 maxWallSeen */
    val frozen: Boolean = false,
    val lastSettledDate: String? = null
)

enum class TamperKind { BACKWARD, FORWARD, OFFSET_JUMP }

data class TamperInfo(
    val kind: TamperKind,
    val systemNow: Long,
    val effectiveNow: Long,
    val exempted: Boolean
)

@Serializable
data class AuditEntry(
    val at: Long,
    val type: String,    // CLOCK_TAMPER / IMPORT / CLEAR_DATA / RED_TRIGGER / MIGRATION
    val detail: String
)

// ============================================================
// 堡垒分区
// ============================================================

@Serializable
data class FortressZone(
    val zoneId: ZoneId,
    val erosion: Int = 0,               // 0..100
    val fractionCarry: Int = 0,         // 0..999，小数增量的累积器
    /** 仅作 UI 快照；加载时必须以 erosion 重算，禁止当作唯一真相 */
    val stateSnapshot: ZoneState = ZoneState.GREEN,
    val redTriggeredAt: Long? = null,
    val redAckAt: Long? = null,
    val medicalConfirmedAt: Long? = null,
    /** 医嘱执行天数计数，满 7 触发一次 -5，最多 3 轮 */
    val followUpDays: Int = 0,
    val followUpRounds: Int = 0,
    val lastChangedAt: Long = 0L
) {
    val state: ZoneState
        get() = ZoneStateMachine.computeWithPrev(erosion, stateSnapshot)

    val isRed: Boolean get() = state == ZoneState.RED

    /** 红灯是否已确认阅读就医指引（确认 ≠ 解除） */
    val redAcknowledged: Boolean get() = redAckAt != null

    val erosionPercent: Float get() = erosion / 100f
}

object ZoneStateMachine {

    /** 无历史状态时的保守判定 */
    fun compute(erosion: Int): ZoneState = when {
        erosion >= Balance.RED_AT -> ZoneState.RED
        erosion >= Balance.YELLOW_AT -> ZoneState.YELLOW
        else -> ZoneState.GREEN
    }

    /** 带 35..39 回滞带的判定，防止阈值附近抖动 */
    fun computeWithPrev(erosion: Int, prev: ZoneState): ZoneState = when {
        erosion >= Balance.RED_AT -> ZoneState.RED
        erosion >= Balance.YELLOW_AT -> ZoneState.YELLOW
        erosion < Balance.GREEN_BACK -> ZoneState.GREEN
        else -> if (prev == ZoneState.YELLOW) ZoneState.YELLOW else ZoneState.GREEN
    }

    /**
     * 红灯解除的前置判断（纯函数，便于单测）。
     * 三个条件缺一不可，且"打卡"不在其中。
     */
    fun canClearRed(
        zone: FortressZone,
        now: Long
    ): ClearRedCheck {
        if (zone.state != ZoneState.RED) return ClearRedCheck.NotRed
        val triggered = zone.redTriggeredAt ?: return ClearRedCheck.NoTriggerTimestamp
        if (now - triggered < Balance.RED_MIN_HOLD_MS) return ClearRedCheck.Cooldown
        if (zone.medicalConfirmedAt == null) return ClearRedCheck.NeedMedicalConfirm
        return ClearRedCheck.Allowed
    }

    sealed interface ClearRedCheck {
        data object Allowed : ClearRedCheck
        data object NotRed : ClearRedCheck
        data object NoTriggerTimestamp : ClearRedCheck
        data object Cooldown : ClearRedCheck
        data object NeedMedicalConfirm : ClearRedCheck
    }
}

// ============================================================
// 任务与打卡
// ============================================================

@Serializable
data class TaskItemRecord(
    val taskId: String,            // baseline.sleep.lights_out
    val tier: TaskTier,
    val zone: ZoneId,
    val doneAt: Long,
    /** 实际生效的侵蚀变化（红灯期为 0，可用于向用户解释"为什么没减") */
    val erosionDelta: Int,
    val note: String? = null,
    /**
     * v3.0 数量型任务的当日累计值（次数 / 分钟）。
     * BOOLEAN 任务恒为 1；老档缺省按 1 读入，因此 v2 存档无需逐条改写。
     */
    val actual: Int = 1,
    /**
     * v3.0：数量型任务未到目标时仍会留下记录（actual < target, done = false），
     * 统计时必须只数 done = true 的项，否则「做了一半」会被算成完成。
     */
    val done: Boolean = true,
    /** v3.0：这是事后补记，而不是当天记的 */
    val backfilled: Boolean = false,
)

@Serializable
data class DailyTaskRecord(
    /** 逻辑日：04:00 为分界，ISO 字符串 */
    val logicalDate: String,
    val mode: DayMode,
    val items: List<TaskItemRecord> = emptyList(),
    val energyScore: Int? = null,      // 1..5
    val stressScore: Int? = null,      // 1..5
    val baselineRequired: Int,
    val baselineDone: Int,
    val advancedDone: Int = 0,
    /** v3.0：自建任务完成数。不计入 [baselineRequired]，只用于周报与展示 */
    val customDone: Int = 0,
    /** 其中有多少项是事后补记（只用于周报区分，不改变侵蚀规则） */
    val backfilledCount: Int = 0,
    val stonesEarned: Int = 0,
    val firstSubmitAt: Long,
    val updatedAt: Long,
    val settled: Boolean = false
) {
    val completionRate: Float
        get() = if (baselineRequired == 0) 0f else baselineDone.toFloat() / baselineRequired
}

// ============================================================
// 事件
// ============================================================

@Serializable
data class EventRecord(
    val eventId: String,
    val templateId: String,
    val occurredAt: Long,
    val logicalDate: String,
    val chosenOptionId: String,
    val deltas: Map<ZoneId, Int> = emptyMap(),
    val contextTags: List<String> = emptyList()
)

@Serializable
data class PendingEvent(
    val pendingId: String,
    val templateId: String,
    val rolledAt: Long,
    /** saveId:logicalDate 派生种子，保证同一天杀进程重进不重抽 */
    val seedKey: String,
    val expiresAt: Long,
    val handled: Boolean = false
) {
    fun isExpired(now: Long): Boolean = now > expiresAt
}

// ============================================================
// 主线关卡
// ============================================================

@Serializable
data class CycleTally(
    val date: String,
    val mode: DayMode,
    val required: Int,
    val done: Int
)

@Serializable
data class LevelProgress(
    val levelId: Int,
    val startDate: String,
    val endDate: String,
    val status: LevelStatus = LevelStatus.LOCKED,
    val cycles: List<CycleTally> = emptyList(),
    val passedAt: Long? = null,
    val narrativeSeen: Boolean = false,
    val graceDaysUsed: Int = 0
) {
    /** 分母按"当日模式应有项数"动态累加：应急日 required=2，天然适配 */
    val attainment: Float
        get() {
            val required = cycles.sumOf { it.required }
            if (required == 0) return 0f
            val done = cycles.sumOf { it.done.coerceAtMost(it.required) }
            return done.toFloat() / required
        }

    val passed: Boolean get() = attainment >= Balance.LEVEL_PASS_RATE
}

@Serializable
data class LevelState(
    val era: LevelEra = LevelEra.FOUNDATION,
    val currentLevelId: Int = 1,
    val levels: List<LevelProgress> = emptyList(),
    val maintenance: MaintenanceState? = null
)

@Serializable
data class MaintenanceState(
    val startedAt: String,
    val quarters: List<QuarterRecord> = emptyList()
)

@Serializable
data class QuarterRecord(
    val index: Int,
    val startDate: String,
    val endDate: String,
    val required: Int,
    val done: Int,
    val closedAt: Long? = null,
    val reportId: String? = null
) {
    val attainment: Float get() = if (required == 0) 0f else done.toFloat() / required
}

// ============================================================
// 成就与故事
// ============================================================

@Serializable
data class AchievementRecord(
    val achievementId: String,
    val unlockedAt: Long? = null,
    val seen: Boolean = false
) {
    val unlocked: Boolean get() = unlockedAt != null
}

@Serializable
data class StoryEntry(
    val id: String,
    val kind: StoryKind,
    val refId: String,
    val title: String,
    val body: String,
    val createdAt: Long
)

// ============================================================
// 训练
// ============================================================

@Serializable
data class ExerciseSet(
    val exerciseId: String,
    val sets: Int,
    val reps: Int,
    val loadKg: Float? = null,
    val rpe: Int? = null,             // 1..10
    val sharpPain: Boolean = false
) {
    /** 训练容量：负重 × 次数；自重按 0.6 体重系数折算 —— 仅用于纵向对比，不对外展示绝对值 */
    val volume: Float get() = (loadKg ?: 0f) * sets * reps
}

@Serializable
data class TrainingRecord(
    val id: String,
    val date: String,
    val session: TrainingSession,
    val exercises: List<ExerciseSet> = emptyList(),
    val sharpPain: Boolean = false,
    val painLocation: String? = null,
    val painScale: Int? = null,
    val durationMin: Int? = null,
    val note: String? = null,
    val createdAt: Long
) {
    fun volumeOf(exerciseId: String): Float =
        exercises.filter { it.exerciseId == exerciseId }.sumOf { it.volume.toDouble() }.toFloat()
}

// ============================================================
// 月度 / 季度报告
// ============================================================

@Serializable
data class ReviewAnswers(
    val sleepHours: Float,             // 4.0..10.0
    val sleepOnsetDifficulty: Int,     // 1..5
    val daytimeEnergy: Int,            // 1..5
    val moodStability: Int,            // 1..5
    val strengthSelfRating: Int,       // 1..5
    val waistCm: Int? = null,
    val skinCondition: Int? = null,
    val hairCondition: Int? = null,
    val caffeineCupsPerDay: Int? = null,
    val alcoholTimesPerWeek: Int? = null,
    val note: String? = null,
    val photoUris: List<String> = emptyList()   // 只存 Uri 索引，不复制图片
)

@Serializable
data class Suggestion(
    val ruleId: String,
    val zone: ZoneId,
    /** 形如 [[MANUAL:review.sleep.anchor]]，CI 必须校验可命中 */
    val manualAnchor: String,
    val headline: String,       // ≤24 字
    val doThisWeek: String,     // 只给一个动作
    val skipThisWeek: String,   // 只给一个"先不做"
    val severity: Int = 0
)

@Serializable
data class MonthlyReport(
    val id: String,
    val kind: ReportKind,
    val periodStart: String,
    val periodEnd: String,
    val answers: ReviewAnswers,
    /** 硬约束：size ∈ 0..2，任何情况下不得为 3 */
    val suggestions: List<Suggestion> = emptyList(),
    val redFlagHit: Boolean = false,
    val generatedAt: Long,
    val stonesAwarded: Int = 0,
    val pdfExportedAt: Long? = null
) {
    init {
        require(suggestions.size <= 2) { "报告建议最多 2 条，当前 ${suggestions.size}" }
    }
}

// ============================================================
// 经济 / 皮肤 / 应急 / 设置 / 照片
// ============================================================

@Serializable
data class Wallet(
    val stones: Int = 0,
    val lifetimeEarned: Int = 0,
    val spent: Int = 0,
    val lastGrantDate: String? = null
) {
    fun canAfford(price: Int): Boolean = price > 0 && price <= stones
}

@Serializable
data class SkinState(
    val unlocked: List<String> = listOf("skin_default"),
    val equipped: String = "skin_default"
)

@Serializable
data class EmergencyPeriod(
    val id: String,
    val startDate: String,
    val endDate: String,
    val label: String = "考试周"
) {
    fun contains(date: LocalDate): Boolean =
        date.toString() >= startDate && date.toString() <= endDate
}

@Serializable
data class EmergencyState(
    val manualOn: Boolean = false,
    val manualSince: Long? = null,
    val periods: List<EmergencyPeriod> = emptyList(),
    val consecutiveDays: Int = 0,
    val periodDriftMilli: Int = 0
) {
    fun isOn(date: LocalDate): Boolean = manualOn || periods.any { it.contains(date) }
}

@Serializable
data class GameSettings(
    val trainingDaysA: List<Int> = listOf(1, 4),   // 周一 / 周四
    val trainingDaysB: List<Int> = listOf(2, 5),   // 周二 / 周五
    val theme: String = "system",
    val fontScale: Float = 1.0f,
    val soundEnabled: Boolean = true,
    val logicalDayCutHour: Int = Balance.LOGICAL_DAY_CUT_HOUR,
    /** v3.0：本地每日提醒（仅系统通知，不联网）。默认关闭，必须用户显式打开。 */
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20
)

@Serializable
data class PhotoRef(
    val uri: String,        // content:// 仅索引
    val takenAt: Long? = null,
    val tag: String,        // skin / hair / review
    val addedAt: Long
)

// ============================================================
// 逻辑日工具
// ============================================================

object LogicalDay {

    /** 04:00 之前算前一天，保护熬夜用户的打卡归属 */
    fun of(epochMillis: Long, cutHour: Int = Balance.LOGICAL_DAY_CUT_HOUR): LocalDate {
        val dt = java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(JavaZoneId.systemDefault())
        val hour = dt.hour
        return if (hour < cutHour) dt.toLocalDate().minusDays(1) else dt.toLocalDate()
    }

    fun startMillisOf(date: LocalDate, cutHour: Int = Balance.LOGICAL_DAY_CUT_HOUR): Long =
        date.atTime(LocalTime.of(cutHour, 0))
            .atZone(JavaZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    fun today(nowMillis: Long): LocalDate = of(nowMillis)
}

// ============================================================
// 加载期校正：stateSnapshot 只是缓存，必须以 erosion 重算
// ============================================================

fun FortressZone.reconciled(): FortressZone =
    copy(stateSnapshot = ZoneStateMachine.computeWithPrev(erosion, stateSnapshot))

fun GameSave.reconciled(): GameSave = copy(zones = zones.map { it.reconciled() })

// ============================================================
// 默认存档工厂
// ============================================================

object SaveFactory {

    fun newSave(saveId: String, now: Long, clock: ClockState? = null): GameSave {
        val zones = ZoneId.entries.map { id ->
            FortressZone(
                zoneId = id,
                erosion = 10,                      // 初始给 10 点，避免"完美开局"暗示
                stateSnapshot = ZoneState.GREEN,
                lastChangedAt = now
            )
        }
        val start = LogicalDay.today(now)
        val levels = (1..Balance.TOTAL_LEVELS).map { i ->
            val s = start.plusDays(((i - 1) * Balance.LEVEL_DAYS).toLong())
            LevelProgress(
                levelId = i,
                startDate = s.toString(),
                endDate = s.plusDays((Balance.LEVEL_DAYS - 1).toLong()).toString(),
                status = if (i == 1) LevelStatus.ACTIVE else LevelStatus.LOCKED
            )
        }
        return GameSave(
            saveId = saveId,
            createdAt = now,
            lastSavedAt = now,
            clock = clock ?: ClockState(maxWallSeen = now, lastWall = now),
            zones = zones,
            levels = LevelState(currentLevelId = 1, levels = levels)
        )
    }
}
